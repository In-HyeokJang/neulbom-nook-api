package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.Device
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 응답 DTO.
 *
 * @property id         기기 고유 식별자
 * @property name       기기명
 * @property deviceKey  ESP32 인증키 (X-Device-Key)
 * @property status     연결 상태 (ONLINE / OFFLINE)
 * @property lastSeenAt 마지막 MQTT 통신 일시
 * @property createdAt  등록 일시
 */
data class DeviceResponse(
    val id: UUID,
    val name: String,
    val deviceKey: String,
    val status: String,
    val lastSeenAt: OffsetDateTime?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        /**
         * Device 엔티티를 DeviceResponse DTO로 변환합니다.
         *
         * @param device 변환할 Device 엔티티
         * @return DeviceResponse DTO
         */
        fun from(device: Device) = DeviceResponse(
            id = device.id!!,
            name = device.name,
            deviceKey = device.deviceKey,
            status = device.status,
            lastSeenAt = device.lastSeenAt,
            createdAt = device.createdAt,
        )
    }
}
