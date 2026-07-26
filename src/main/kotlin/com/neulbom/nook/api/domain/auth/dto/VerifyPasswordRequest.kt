package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.NotBlank

data class VerifyPasswordRequest(
    @field:NotBlank val password: String,
)
