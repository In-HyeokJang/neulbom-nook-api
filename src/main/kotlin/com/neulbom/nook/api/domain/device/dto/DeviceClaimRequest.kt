package com.neulbom.nook.api.domain.device.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 기기 claim(소유 연결) 요청 DTO.
 *
 * @property code 포장/QR의 claim code (하이픈·대소문자 무관 — 서버에서 정규화)
 * @property name 기기 이름 (선택, 미입력 시 기본값). 별도 이름 변경 API가 없어 claim 시 함께 받는다.
 */
data class DeviceClaimRequest(
    @field:NotBlank(message = "등록 코드는 필수입니다.")
    val code: String,

    @field:Size(max = 100, message = "기기명은 100자 이하여야 합니다.")
    val name: String? = null,
)
