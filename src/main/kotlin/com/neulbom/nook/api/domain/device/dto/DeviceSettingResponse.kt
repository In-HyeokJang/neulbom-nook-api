package com.neulbom.nook.api.domain.device.dto

import com.neulbom.nook.api.domain.device.DeviceSetting
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 기기 설정 응답 DTO.
 *
 * @property id                설정 고유 식별자
 * @property deviceId          기기 UUID
 * @property cropType          작물 종류
 * @property waterIntervalMin  급수 간격 (분)
 * @property waterDurationSec  급수 지속 시간 (초)
 * @property isActive          스케줄러 활성화 여부
 * @property temperatureMax    온도 상한 알림 임계값 (null=비활성)
 * @property temperatureMin    온도 하한 알림 임계값 (null=비활성)
 * @property soilMoistureMin   토양수분 하한 알림 임계값 (null=비활성)
 * @property humidityMin       습도 하한 알림 임계값 (null=비활성)
 * @property updatedAt         마지막 수정 일시
 */
data class DeviceSettingResponse(
    val id: UUID,
    val deviceId: UUID,
    val cropType: String,
    val waterIntervalMin: Int,
    val waterDurationSec: Int,
    val isActive: Boolean,
    val temperatureMax: Double?,
    val temperatureMin: Double?,
    val soilMoistureMin: Double?,
    val humidityMin: Double?,
    val updatedAt: OffsetDateTime,
) {
    companion object {
        /**
         * DeviceSetting 엔티티를 응답 DTO로 변환합니다.
         *
         * @param setting 변환할 DeviceSetting 엔티티
         * @return DeviceSettingResponse DTO
         */
        fun from(setting: DeviceSetting) = DeviceSettingResponse(
            id = setting.id!!,
            deviceId = setting.device.id!!,
            cropType = setting.cropType,
            waterIntervalMin = setting.waterIntervalMin,
            waterDurationSec = setting.waterDurationSec,
            isActive = setting.isActive,
            temperatureMax = setting.temperatureMax,
            temperatureMin = setting.temperatureMin,
            soilMoistureMin = setting.soilMoistureMin,
            humidityMin = setting.humidityMin,
            updatedAt = setting.updatedAt,
        )
    }
}
