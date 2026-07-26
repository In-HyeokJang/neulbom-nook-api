package com.neulbom.nook.api.domain.admin.dto

import jakarta.validation.constraints.Pattern

data class RoleChangeRequest(
    @field:Pattern(regexp = "USER|ADMIN", message = "role은 USER 또는 ADMIN") val role: String,
)
