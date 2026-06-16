package com.neulbom.nook.api.global.jwt

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "jwt")
data class JwtProperties(
    val secret: String,
    val accessTokenExpiry: Long = 3_600_000L,
    val refreshTokenExpiry: Long = 604_800_000L,
)
