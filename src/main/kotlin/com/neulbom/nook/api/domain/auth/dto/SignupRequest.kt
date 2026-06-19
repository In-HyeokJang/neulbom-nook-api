package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * 회원가입 요청 DTO.
 *
 * @property email    로그인 이메일
 * @property password 비밀번호 (8자 이상)
 * @property nickname 서비스 내 표시 이름 (2~20자, 기본값: 이메일 @ 앞부분)
 */
data class SignupRequest(
    @field:NotBlank @field:Email
    val email: String,

    @field:NotBlank @field:Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
    val password: String,

    @field:Size(min = 2, max = 20, message = "닉네임은 2~20자이어야 합니다.")
    val nickname: String? = null,
)
