package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class SignupRequest(
    @field:NotBlank @field:Email
    val email: String,

    @field:NotBlank @field:Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
    val password: String,
)
