package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.Device
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 응답 DTO.
 *
 * @property id         기기 고유 식별자
 * @property name       기기명
 * @property deviceKey  ESP32 인증키 (등록 시 전체, 조회 시 마스킹)
 * @property status     연결 상태 (ONLINE / OFFLINE)
 * @property zone       설치 구역 (예: 베란다1, 거실)
 * @property lastSeenAt 마지막 MQTT 통신 일시
 * @property createdAt  등록 일시
 */
data class DeviceResponse(
    val id: UUID,
    val name: String,
    val deviceKey: String,
    val status: String,
    val zone: String?,
    val lastSeenAt: OffsetDateTime?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        /**
         * Device 엔티티를 DeviceResponse DTO로 변환합니다.
         *
         * @param device  변환할 Device 엔티티
         * @param maskKey true이면 deviceKey를 마스킹합니다 (목록/단건 조회 시 사용)
         * @return DeviceResponse DTO
         */
        fun from(device: Device, maskKey: Boolean = false) = DeviceResponse(
            id = device.id!!,
            name = device.name,
            deviceKey = if (maskKey) maskDeviceKey(device.deviceKey) else device.deviceKey,
            status = device.status,
            zone = device.zone,
            lastSeenAt = device.lastSeenAt,
            createdAt = device.createdAt,
        )

        /**
         * device_key를 부분 마스킹합니다.
         * 앞 8자리 + "..." + 뒤 4자리만 노출합니다.
         *
         * @param key 원본 device_key
         * @return 마스킹된 device_key
         */
        private fun maskDeviceKey(key: String): String {
            if (key.length <= 12) return "****"
            return "${key.take(8)}...${key.takeLast(4)}"
        }
    }
}
