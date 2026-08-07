package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.Device
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 응답 DTO.
 *
 * **device_key 는 여기 없다.** 예전에는 마스킹한 값(`abcd1234...ef56`)을 실어 보냈는데,
 * 마스킹은 노출을 줄일 뿐 없애지는 못한다. device_key 는 MQTT 인증 자격증명이고
 * (`X-Device-Key` 헤더 / EMQX 접속), 이 값을 아는 쪽은 그 기기 행세를 할 수 있다.
 * 목록 화면이 그걸 알아야 할 이유는 없다 — 화면은 기기를 `id`로 다룬다.
 *
 * raw key 가 나가는 경로는 딱 둘이고, 둘 다 "방금 만든 사람에게 한 번" 보여주는 자리다:
 * [DeviceRegisterResponse](기기 등록)과 `ReissueResponse`(관리자 재발급).
 *
 * @property id         기기 고유 식별자
 * @property name       기기명
 * @property status     연결 상태 (ONLINE / OFFLINE)
 * @property zone       설치 구역 (예: 베란다1, 거실)
 * @property lastSeenAt 마지막 MQTT 통신 일시
 * @property createdAt  등록 일시
 */
data class DeviceResponse(
    val id: UUID,
    val name: String,
    val status: String,
    val zone: String?,
    val lastSeenAt: OffsetDateTime?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        /**
         * Device 엔티티를 DeviceResponse DTO로 변환합니다.
         *
         * @param device 변환할 Device 엔티티
         * @return DeviceResponse DTO (device_key 미포함)
         */
        fun from(device: Device) = DeviceResponse(
            id = device.id!!,
            name = device.name,
            status = device.status,
            zone = device.zone,
            lastSeenAt = device.lastSeenAt,
            createdAt = device.createdAt,
        )
    }
}
