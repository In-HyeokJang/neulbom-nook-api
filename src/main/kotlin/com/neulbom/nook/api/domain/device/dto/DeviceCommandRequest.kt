package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * ESP32 기기 제어 명령 요청 DTO.
 *
 * @property action   명령 종류 (예: "water", "light_on", "light_off")
 * @property duration 명령 지속 시간 (초, nullable)
 */
data class DeviceCommandRequest(
    @field:NotBlank(message = "명령 종류는 필수입니다.")
    @field:Size(max = 50, message = "명령 종류는 최대 50자입니다.")
    // [FIX] JSON 직접 조립 시 injection 방지 — 영문자·숫자·언더스코어만 허용
    @field:Pattern(
        regexp = "^[a-zA-Z0-9_]+$",
        message = "명령 종류는 영문자, 숫자, 언더스코어만 허용합니다.",
    )
    val action: String,

    val duration: Int? = null,
)
