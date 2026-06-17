package com.neulbom.nook.api.global.jwt

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "jwt")
data class JwtProperties(
    val secret: String,
    // [FIX] CLAUDE.md 스펙: Access 30분, Refresh 7일 — 기존 1시간(3_600_000) 수정
    val accessTokenExpiry: Long = 1_800_000L,
    val refreshTokenExpiry: Long = 604_800_000L,
)
