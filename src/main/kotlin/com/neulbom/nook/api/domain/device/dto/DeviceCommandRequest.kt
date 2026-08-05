package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/**
 * ESP32 기기 제어 명령 요청 DTO.
 *
 * @property action   명령 종류 (예: "water", "light_on", "light_off")
 * @property duration 명령 지속 시간 (초, nullable, 1~30)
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

    // 이 값은 검증을 통과하는 즉시 MQTT 페이로드로 조립돼 펌프 가동 시간이 된다.
    // 지금까지 유일한 상한은 펌웨어의 constrain(dur, 1, 30) 한 줄이었는데, 그건 원격 배포가
    // 안 되는 계층이다. 상한의 단일 진실은 서버에 있어야 한다(펌웨어는 마지막 방어선으로 유지).
    // 상한 근거는 WateringLimits 참고.
    @field:Min(value = 1, message = "급수 시간은 최소 1초입니다.")
    @field:Max(value = 30, message = "급수 시간은 최대 30초입니다.")
    val duration: Int? = null,
)
