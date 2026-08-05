package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 기기 설정 저장/수정 요청 DTO.
 *
 * @property cropType          작물 종류 (필수, 최대 50자)
 * @property waterIntervalMin  급수 간격 (분, 60~1440 — 근거는 WateringLimits)
 * @property waterDurationSec  급수 지속 시간 (초, 1~30 — 근거는 WateringLimits)
 * @property isActive          스케줄러 활성화 여부 (기본값: true)
 * @property temperatureMax    온도 상한 알림 임계값 (°C, null=비활성)
 * @property temperatureMin    온도 하한 알림 임계값 (°C, null=비활성)
 * @property soilMoistureMin   토양수분 하한 알림 임계값 (%, null=비활성)
 * @property humidityMin       습도 하한 알림 임계값 (%, null=비활성)
 */
data class DeviceSettingRequest(
    @field:NotBlank(message = "작물 종류는 필수입니다.")
    @field:Size(max = 50, message = "작물 종류는 최대 50자입니다.")
    val cropType: String,

    // 하한 60분은 펌웨어 쿨다운(30분)보다 커야 한다는 제약에서 나온다 — 자세한 근거는 WateringLimits.
    @field:Min(value = 60, message = "급수 간격은 최소 60분이어야 합니다.")
    @field:Max(value = 1440, message = "급수 간격은 최대 1440분(24시간)입니다.")
    val waterIntervalMin: Int,

    @field:Min(value = 1, message = "급수 지속 시간은 최소 1초이어야 합니다.")
    @field:Max(value = 30, message = "급수 지속 시간은 최대 30초입니다.")
    val waterDurationSec: Int,

    val isActive: Boolean = true,

    // 알림 임계값 — null 전송 시 해당 항목 알림 비활성화
    val temperatureMax: Double? = null,
    val temperatureMin: Double? = null,
    val soilMoistureMin: Double? = null,
    val humidityMin: Double? = null,
)
