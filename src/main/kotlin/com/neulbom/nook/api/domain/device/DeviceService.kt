package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceCommandRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.device.dto.DeviceRegisterResponse
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.mqtt.MqttPublisher
import com.neulbom.nook.api.global.scheduler.DynamicSchedulerService
import com.neulbom.nook.api.global.transaction.AfterCommit
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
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
    private val manualWateringEventRepository: ManualWateringEventRepository,
) {

    /** MQTT 비활성화 환경에서는 null — sendCommand 호출 시 503 반환 */
    @Suppress("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired(required = false)
    private var mqttPublisher: MqttPublisher? = null

    /**
     * 현재 사용자의 활성화된 기기 목록을 반환합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 기기 응답 목록 (device_key 미포함)
     */
    fun findAllByUserId(userId: UUID): List<DeviceResponse> =
        deviceRepository.findAllByUserIdAndIsActiveTrue(userId).map { DeviceResponse.from(it) }

    /**
     * 현재 사용자 소유의 기기 단건을 조회합니다.
     *
     * @param id     기기 UUID
     * @param userId 요청 사용자 ID
     * @return DeviceResponse (device_key 미포함)
     * @throws BusinessException 기기를 찾을 수 없는 경우
     */
    fun findByIdAndUserId(id: UUID, userId: UUID): DeviceResponse =
        (deviceRepository.findByIdAndUserId(id, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND))
            .let { DeviceResponse.from(it) }

    /**
     * 새 기기를 등록합니다. device_key는 UUID 기반으로 자동 생성됩니다.
     * 등록 응답에만 device_key 전체 값을 반환합니다.
     *
     * @param userId  등록 사용자 ID
     * @param request 기기명 등 등록 정보
     * @return 등록된 기기 응답 (device_key 전체 노출 — 이 경로에서만)
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    fun register(userId: UUID, request: DeviceRegisterRequest): DeviceRegisterResponse {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        }
        val device = deviceRepository.save(
            Device(user = user, name = request.name, deviceKey = generateUniqueDeviceKey(), zone = request.zone),
        )
        // 등록 시에만 device_key 전체 반환 — 그래서 반환 타입 자체가 다르다
        return DeviceRegisterResponse.from(device)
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
        // 삭제가 롤백되면 기기는 살아 있는데 스케줄만 사라진 상태가 된다. 커밋 후에 취소한다.
        val deviceId = device.id!!
        AfterCommit.execute { dynamicSchedulerService.cancel(deviceId) }
    }

    /**
     * ESP32 기기로 MQTT 제어 명령을 발행합니다.
     * MQTT가 비활성화 상태이면 503을 반환합니다.
     *
     * 급수 명령(`water`)은 발행 전에 서버측 쿨다운·24시간 누적 상한 검사를 통과해야 하며,
     * 통과한 명령은 [ManualWateringEvent]로 기록됩니다. 상한 근거는 [WateringLimits] 참고.
     *
     * @param id      대상 기기 UUID
     * @param userId  요청 사용자 ID
     * @param request 명령 요청 (action, duration)
     * 발행에 실패하면 `MqttPublishException`이 그대로 올라가 503이 된다. 이때 트랜잭션이
     * 롤백되므로 위에서 남긴 급수 이력도 함께 사라진다 — 물이 안 나갔으면 계상도 안 한다.
     *
     * @throws BusinessException 기기 없음(404), 급수 상한 초과(429), MQTT 비활성화(503)
     */
    // 급수 이력을 남기므로 쓰기 트랜잭션이 필요하다(클래스 레벨 readOnly=true 를 덮어씀).
    @Transactional
    fun sendCommand(id: UUID, userId: UUID, request: DeviceCommandRequest) {
        // 펌웨어는 strcmp(action, "water") 로 정확히 비교한다. 대소문자가 다른 값은 기기가
        // "알 수 없는 명령"으로 무시하므로 급수가 일어나지 않는다 — 여기서도 정확히 일치할 때만
        // 급수로 본다. 상한 우회 경로가 되지 않는다.
        val isWatering = request.action == WATER_ACTION

        // 급수일 때만 기기 행을 잠근다. 조명 on/off 까지 직렬화할 이유는 없다.
        val device = (
            if (isWatering) deviceRepository.findByIdAndUserIdForUpdate(id, userId)
            else deviceRepository.findByIdAndUserId(id, userId)
            ) ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)

        val publisher = mqttPublisher
            ?: throw BusinessException("MQTT_DISABLED", "MQTT 서비스가 비활성화 상태입니다.", HttpStatus.SERVICE_UNAVAILABLE)

        // 기록을 먼저 남기고 발행한다. 순서를 뒤집으면 발행 직후 예외가 났을 때 물은 나갔는데
        // 계상은 안 된 명령이 생긴다. 발행이 실패하면 트랜잭션이 롤백되어 기록도 사라진다.
        if (isWatering) recordManualWatering(device.id!!, userId, request.duration)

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
     * 수동 급수 상한을 검사하고, 통과하면 이력을 남깁니다.
     *
     * 여기까지 오는 명령은 기기의 어떤 게이트도 받지 않는다(`src="manual"`은 펌웨어의
     * 쿨다운·토양수분 판단을 일부러 덮어쓴다). 즉 **이 함수가 유일한 상한**이다.
     *
     * @throws BusinessException 쿨다운 중이거나 24시간 상한을 넘긴 경우(429)
     */
    private fun recordManualWatering(deviceId: UUID, userId: UUID, requestedDuration: Int?) {
        val now = OffsetDateTime.now()
        // 요청에 없으면 펌웨어 기본값으로 계상한다. 상한 밖 값은 어차피 기기가 잘라내므로
        // 계상도 잘린 값으로 한다 — 실제 나가는 물과 장부가 어긋나면 안 된다.
        val chargedSec = WateringLimits.clampDurationSec(requestedDuration ?: WateringLimits.DEFAULT_DURATION_SEC)

        manualWateringEventRepository.findLastCreatedAt(deviceId)?.let { lastAt ->
            val elapsedSec = Duration.between(lastAt, now).seconds
            if (elapsedSec < WateringLimits.MANUAL_COOLDOWN_SEC) {
                val remainMin = ceilToMinutes(WateringLimits.MANUAL_COOLDOWN_SEC - elapsedSec)
                throw BusinessException(
                    "WATERING_COOLDOWN",
                    "방금 물을 줬습니다. 흙이 물을 머금는 데 시간이 걸려요. ${remainMin}분 뒤에 다시 시도해 주세요.",
                    HttpStatus.TOO_MANY_REQUESTS,
                )
            }
        }

        // 달력상의 '오늘'이 아니라 직전 24시간을 본다. 자정 리셋은 23:59와 00:01에 몰아 쓰면
        // 상한이 두 배가 되는 구멍이 된다.
        val since = now.minusHours(24)
        val usedCount = manualWateringEventRepository.countByDeviceIdAndCreatedAtGreaterThanEqual(deviceId, since)
        if (usedCount >= WateringLimits.MANUAL_DAILY_MAX_COUNT) {
            throw BusinessException(
                "WATERING_DAILY_LIMIT",
                "하루 수동 급수 횟수(${WateringLimits.MANUAL_DAILY_MAX_COUNT}회)를 모두 썼습니다. " +
                    "자동 급수는 그대로 동작하니 안심하셔도 됩니다.",
                HttpStatus.TOO_MANY_REQUESTS,
            )
        }

        val usedSec = manualWateringEventRepository.sumDurationSecSince(deviceId, since)
        if (usedSec + chargedSec > WateringLimits.MANUAL_DAILY_MAX_SEC) {
            throw BusinessException(
                "WATERING_DAILY_LIMIT",
                "하루 수동 급수 시간(${WateringLimits.MANUAL_DAILY_MAX_SEC}초)을 모두 썼습니다. " +
                    "자동 급수는 그대로 동작하니 안심하셔도 됩니다.",
                HttpStatus.TOO_MANY_REQUESTS,
            )
        }

        manualWateringEventRepository.save(
            ManualWateringEvent(deviceId = deviceId, userId = userId, durationSec = chargedSec),
        )
    }

    /** 남은 초를 올림해 분으로 바꿉니다. 30초 남았는데 "0분 뒤"라고 안내하지 않기 위한 것입니다. */
    private fun ceilToMinutes(seconds: Long): Long = (seconds + 59) / 60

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
        devices.forEach { device -> device.isActive = false }

        // 탈퇴는 뒤에 다른 검증이 더 있다(관리자는 탈퇴 불가 등). 그 검증에 걸려 롤백되면
        // 계정은 멀쩡한데 급수만 멈춘 상태가 된다. 커밋된 뒤에 취소한다.
        val deviceIds = devices.map { it.id!! }
        AfterCommit.execute { deviceIds.forEach(dynamicSchedulerService::cancel) }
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

    companion object {
        /** 펌프를 돌리는 유일한 action. 펌웨어의 `strcmp(action, "water")` 와 같은 문자열이다. */
        private const val WATER_ACTION = "water"
    }
}
