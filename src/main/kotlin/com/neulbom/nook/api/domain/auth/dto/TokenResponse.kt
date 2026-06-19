package com.neulbom.nook.api.domain.auth.dto

data class TokenResponse(
    val accessToken: String,
    val refreshToken: String,
)
