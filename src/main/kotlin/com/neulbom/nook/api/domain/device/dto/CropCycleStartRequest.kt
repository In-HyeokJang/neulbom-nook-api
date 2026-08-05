package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 새 작물 재배 시작 요청 DTO.
 *
 * @property cropType          작물 종류 (필수)
 * @property waterIntervalMin  급수 간격 (분, 60~1440, 기본 60 — 근거는 WateringLimits)
 * @property waterDurationSec  급수 지속 시간 (초, 1~30, 기본 5 — 근거는 WateringLimits)
 * @property isActive          급수 스케줄러 활성화 여부 (기본 true)
 * @property notes             재배 메모 (선택, 최대 500자)
 */
data class CropCycleStartRequest(
    @field:NotBlank(message = "작물 종류를 입력해주세요.")
    val cropType: String,

    @field:Min(value = 60, message = "급수 간격은 60분 이상이어야 합니다.")
    @field:Max(value = 1440, message = "급수 간격은 1440분(24시간) 이하여야 합니다.")
    val waterIntervalMin: Int = 60,

    @field:Min(value = 1, message = "급수 지속 시간은 1초 이상이어야 합니다.")
    @field:Max(value = 30, message = "급수 지속 시간은 30초 이하여야 합니다.")
    val waterDurationSec: Int = 5,

    val isActive: Boolean = true,

    @field:Size(max = 500, message = "메모는 500자 이하여야 합니다.")
    val notes: String? = null,
)
