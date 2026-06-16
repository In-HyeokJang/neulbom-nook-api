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

    fun createAccessToken(userId: UUID): String = build(userId, props.accessTokenExpiry)

    fun createRefreshToken(userId: UUID): String = build(userId, props.refreshTokenExpiry)

    fun validate(token: String): Boolean = runCatching { claims(token) }.isSuccess

    fun getUserId(token: String): UUID = UUID.fromString(claims(token).subject)

    private fun build(userId: UUID, expiryMs: Long): String = Jwts.builder()
        .id(UUID.randomUUID().toString())
        .subject(userId.toString())
        .issuedAt(Date())
        .expiration(Date(System.currentTimeMillis() + expiryMs))
        .signWith(key)
        .compact()

    private fun claims(token: String): Claims =
        Jwts.parser().verifyWith(key).build()
            .parseSignedClaims(token).payload
}
