package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceCommandRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.mqtt.MqttPublisher
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 등록, 조회, 삭제, MQTT 상태 관리 및 제어 명령 발행을 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class DeviceService(
    private val deviceRepository: DeviceRepository,
    private val userRepository: UserRepository,
    private val dynamicSchedulerService: DynamicSchedulerService,
) {

    /** MQTT 비활성화 환경에서는 null — sendCommand 호출 시 503 반환 */
    @Suppress("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired(required = false)
    private var mqttPublisher: MqttPublisher? = null

    /**
     * 현재 사용자의 활성화된 기기 목록을 반환합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 기기 응답 목록 (device_key 마스킹 적용)
     */
    fun findAllByUserId(userId: UUID): List<DeviceResponse> =
        deviceRepository.findAllByUserIdAndIsActiveTrue(userId).map { DeviceResponse.from(it, maskKey = true) }

    /**
     * 현재 사용자 소유의 기기 단건을 조회합니다.
     *
     * @param id     기기 UUID
     * @param userId 요청 사용자 ID
     * @return DeviceResponse (device_key 마스킹 적용)
     * @throws BusinessException 기기를 찾을 수 없는 경우
     */
    fun findByIdAndUserId(id: UUID, userId: UUID): DeviceResponse =
        (deviceRepository.findByIdAndUserId(id, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND))
            .let { DeviceResponse.from(it, maskKey = true) }

    /**
     * 새 기기를 등록합니다. device_key는 UUID 기반으로 자동 생성됩니다.
     * 등록 응답에만 device_key 전체 값을 반환합니다.
     *
     * @param userId  등록 사용자 ID
     * @param request 기기명 등 등록 정보
     * @return 등록된 기기 응답 (device_key 전체 노출)
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    fun register(userId: UUID, request: DeviceRegisterRequest): DeviceResponse {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        }
        val device = deviceRepository.save(
            Device(user = user, name = request.name, deviceKey = generateUniqueDeviceKey(), zone = request.zone),
        )
        // 등록 시에만 device_key 전체 반환
        return DeviceResponse.from(device, maskKey = false)
    }

    /**
     * 기기를 소프트 삭제합니다 (isActive = false).
     * 연결된 급수 스케줄도 자동으로 취소됩니다.
     *
     * @param id     삭제할 기기 UUID
     * @param userId 요청 사용자 ID
     * @throws BusinessException 기기를 찾을 수 없거나 권한 없는 경우
     */
    @Transactional
    fun delete(id: UUID, userId: UUID) {
        val device = deviceRepository.findByIdAndUserId(id, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        device.isActive = false
        dynamicSchedulerService.cancel(device.id!!)
    }

    /**
     * ESP32 기기로 MQTT 제어 명령을 발행합니다.
     * MQTT가 비활성화 상태이면 503을 반환합니다.
     *
     * @param id      대상 기기 UUID
     * @param userId  요청 사용자 ID
     * @param request 명령 요청 (action, duration)
     * @throws BusinessException 기기 없음(404) 또는 MQTT 비활성화(503)
     */
    // [FIX] 쓰기 작업 없음 — 클래스 레벨 readOnly=true 적용, 별도 @Transactional 불필요
    fun sendCommand(id: UUID, userId: UUID, request: DeviceCommandRequest) {
        val device = deviceRepository.findByIdAndUserId(id, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        val publisher = mqttPublisher
            ?: throw BusinessException("MQTT_DISABLED", "MQTT 서비스가 비활성화 상태입니다.", HttpStatus.SERVICE_UNAVAILABLE)
        // [FIX] 트리플쿼트 문자열로 통일 — 정규따옴표(") 이스케이프 불필요, JSON 정합성 보장
        // action 필드는 @Pattern(^[a-zA-Z0-9_]+$) 검증 통과 후 여기 도달하므로 injection 안전
        // ★ src="manual" — 이 경로는 항상 사람이 화면에서 누른 것이다(JWT 인증 + 소유권 검증을
        //   통과해야 도달한다). 기기는 이 값을 보고 센서 판단을 덮어쓰고, 자동급수 잠금도 푼다.
        //   시계가 울려서 나가는 급수는 DynamicSchedulerService 가 src="schedule" 로 보낸다.
        val durationPart = if (request.duration != null) ""","duration":${request.duration}""" else ""
        val payload = """{"action":"${request.action}"$durationPart,"src":"manual"}"""
        publisher.publishCommand(device.id!!, payload)
    }

    /**
     * MQTT status 토픽 수신 시 기기 연결 상태를 갱신합니다.
     *
     * @param deviceId 기기 UUID (MQTT 토픽에서 파싱)
     * @param status   변경할 상태 (ONLINE / OFFLINE)
     */
    @Transactional
    fun updateStatusById(deviceId: UUID, status: DeviceStatus) {
        val device = deviceRepository.findById(deviceId).orElse(null) ?: return
        device.status = status.name
        device.lastSeenAt = OffsetDateTime.now()
    }

    /**
     * MQTT sensor 토픽 수신 시 기기의 마지막 통신 일시를 갱신합니다.
     *
     * @param deviceId 기기 UUID (MQTT 토픽에서 파싱)
     */
    @Transactional
    fun updateLastSeen(deviceId: UUID) {
        val device = deviceRepository.findById(deviceId).orElse(null) ?: return
        device.lastSeenAt = OffsetDateTime.now()
        if (device.status == DeviceStatus.OFFLINE.name) {
            device.status = DeviceStatus.ONLINE.name
        }
    }

    /**
     * 회원 탈퇴 시 해당 사용자의 모든 활성 기기를 비활성화하고 급수 스케줄을 취소합니다.
     *
     * @param userId 탈퇴 사용자 ID
     */
    @Transactional
    fun deactivateAllByUserId(userId: UUID) {
        val devices = deviceRepository.findAllByUserIdAndIsActiveTrue(userId)
        devices.forEach { device ->
            device.isActive = false
            dynamicSchedulerService.cancel(device.id!!)
        }
    }

    /**
     * 중복되지 않는 device_key를 생성합니다.
     * UUID 기반 32자리 16진수 문자열입니다.
     * 활성 기기(is_active=true) 중 중복이 없을 때까지 재시도합니다.
     *
     * @return 고유한 device_key 문자열
     */
    private fun generateUniqueDeviceKey(): String {
        var key: String
        do {
            key = UUID.randomUUID().toString().replace("-", "")
        } while (deviceRepository.existsByDeviceKeyAndIsActiveTrue(key))
        return key
    }
}
