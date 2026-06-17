package com.neulbom.nook.api.domain.user.dto

import jakarta.validation.constraints.Size

/**
 * 사용자 프로필 수정 요청 DTO.
 *
 * @property nickname 변경할 닉네임 (2~20자)
 */
data class UserUpdateRequest(
    @field:Size(min = 2, max = 20, message = "닉네임은 2~20자이어야 합니다.")
    val nickname: String,
)
