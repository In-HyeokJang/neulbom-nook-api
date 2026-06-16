package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.DeviceRegisterRequest
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 등록, 조회, MQTT 상태 관리를 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class DeviceService(
    private val deviceRepository: DeviceRepository,
    private val userRepository: UserRepository,
) {

    /**
     * 현재 사용자의 모든 기기 목록을 반환합니다.
     *
     * @param userId 조회할 사용자 ID
     * @return 기기 응답 목록
     */
    fun findAllByUserId(userId: UUID): List<DeviceResponse> =
        deviceRepository.findAllByUserId(userId).map { DeviceResponse.from(it) }

    /**
     * 현재 사용자 소유의 기기 단건을 조회합니다.
     * 기기가 없거나 다른 사용자 소유이면 404를 반환합니다.
     *
     * @param id     기기 UUID
     * @param userId 요청 사용자 ID
     * @return DeviceResponse
     * @throws BusinessException 기기를 찾을 수 없는 경우
     */
    fun findByIdAndUserId(id: UUID, userId: UUID): DeviceResponse =
        (deviceRepository.findByIdAndUserId(id, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND))
            .let { DeviceResponse.from(it) }

    /**
     * 새 기기를 등록합니다. device_key는 UUID 기반으로 자동 생성됩니다.
     *
     * @param userId  등록 사용자 ID
     * @param request 기기명 등 등록 정보
     * @return 등록된 기기 응답 (device_key 포함)
     * @throws BusinessException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    fun register(userId: UUID, request: DeviceRegisterRequest): DeviceResponse {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        }
        val device = deviceRepository.save(
            Device(user = user, name = request.name, deviceKey = generateUniqueDeviceKey()),
        )
        return DeviceResponse.from(device)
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
     * 중복되지 않는 device_key를 생성합니다.
     * UUID 기반 32자리 16진수 문자열입니다.
     *
     * @return 고유한 device_key 문자열
     */
    private fun generateUniqueDeviceKey(): String {
        var key: String
        do {
            key = UUID.randomUUID().toString().replace("-", "")
        } while (deviceRepository.existsByDeviceKey(key))
        return key
    }
}
