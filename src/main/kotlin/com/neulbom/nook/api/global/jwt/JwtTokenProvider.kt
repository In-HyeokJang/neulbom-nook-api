package com.neulbom.nook.api.global.jwt

import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Component
import java.util.Date
import java.util.UUID
import javax.crypto.SecretKey

@Component
class JwtTokenProvider(private val props: JwtProperties) {

    private val key: SecretKey by lazy {
        Keys.hmacShaKeyFor(props.secret.toByteArray(Charsets.UTF_8))
    }

    // role은 Access 토큰에만 심는다 — 인가 필터가 검사하는 건 Access 토큰뿐이다.
    // 기본값 USER: 기존 호출부/테스트 호환 + role 없는 토큰의 안전한 폴백과 동일한 기준.
    fun createAccessToken(userId: UUID, role: String = "USER"): String =
        build(userId, props.accessTokenExpiry, role)

    fun createRefreshToken(userId: UUID): String = build(userId, props.refreshTokenExpiry, null)

    fun validate(token: String): Boolean = runCatching { claims(token) }.isSuccess

    fun getUserId(token: String): UUID = UUID.fromString(claims(token).subject)

    /** role claim을 반환한다. claim이 없는 구(舊) 토큰/Refresh 토큰은 USER로 폴백(권한 상승 방지). */
    fun getRole(token: String): String =
        claims(token).get("role", String::class.java) ?: "USER"

    private fun build(userId: UUID, expiryMs: Long, role: String?): String {
        val builder = Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(userId.toString())
            .issuedAt(Date())
            .expiration(Date(System.currentTimeMillis() + expiryMs))
        if (role != null) builder.claim("role", role)
        return builder.signWith(key).compact()
    }

    private fun claims(token: String): Claims =
        Jwts.parser().verifyWith(key).build()
            .parseSignedClaims(token).payload
}
