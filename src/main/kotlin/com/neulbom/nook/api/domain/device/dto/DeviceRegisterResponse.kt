package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.Device
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 등록 응답 DTO. **raw device_key 가 나가는 유일한 사용자 경로**다.
 *
 * [DeviceResponse]와 따로 두는 이유: 예전에는 한 DTO에 `maskKey` 플래그를 달아
 * 등록이면 원본, 조회면 마스킹을 실었다. 그 구조에서는 플래그 하나를 잘못 넘기면
 * 목록 응답에 자격증명이 그대로 실린다 — 실수 한 번과 유출 사이에 아무것도 없다.
 * 타입을 나누면 조회 DTO에는 담을 필드 자체가 없으므로 그런 실수가 성립하지 않는다.
 *
 * @property id        기기 고유 식별자
 * @property name      기기명
 * @property deviceKey ESP32 인증키 원본. 이 응답 이후로는 서버가 다시 보여주지 않는다.
 * @property status    연결 상태 (등록 직후이므로 OFFLINE)
 * @property zone      설치 구역
 * @property createdAt 등록 일시
 */
data class DeviceRegisterResponse(
    val id: UUID,
    val name: String,
    val deviceKey: String,
    val status: String,
    val zone: String?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        fun from(device: Device) = DeviceRegisterResponse(
            id = device.id!!,
            name = device.name,
            deviceKey = device.deviceKey,
            status = device.status,
            zone = device.zone,
            createdAt = device.createdAt,
        )
    }
}
