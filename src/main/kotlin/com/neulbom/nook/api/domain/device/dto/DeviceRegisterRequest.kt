package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 기기 등록 요청 DTO.
 *
 * @property name 사용자 지정 기기명 (필수, 최대 100자)
 * @property zone 설치 구역 (선택, 예: 베란다1, 거실)
 */
data class DeviceRegisterRequest(
    @field:NotBlank(message = "기기명은 필수입니다.")
    @field:Size(max = 100, message = "기기명은 100자 이하여야 합니다.")
    val name: String,

    @field:Size(max = 50, message = "구역명은 50자 이하여야 합니다.")
    val zone: String? = null,
)
