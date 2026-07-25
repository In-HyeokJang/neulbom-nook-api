package com.neulbom.nook.api.global.jwt

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

class JwtTokenProviderTest {

    private val props = JwtProperties(
        secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
        accessTokenExpiry = 3_600_000L,
        refreshTokenExpiry = 604_800_000L,
    )
    private val provider = JwtTokenProvider(props)

    @Test
    fun `access token should be valid and contain userId`() {
        val userId = UUID.randomUUID()
        val token = provider.createAccessToken(userId)
        assertTrue(provider.validate(token))
        assertEquals(userId, provider.getUserId(token))
    }

    @Test
    fun `refresh token should be valid and contain userId`() {
        val userId = UUID.randomUUID()
        val token = provider.createRefreshToken(userId)
        assertTrue(provider.validate(token))
        assertEquals(userId, provider.getUserId(token))
    }

    @Test
    fun `access token should carry the given role claim`() {
        val token = provider.createAccessToken(UUID.randomUUID(), "ADMIN")
        assertEquals("ADMIN", provider.getRole(token))
    }

    @Test
    fun `access token defaults to USER role when role is omitted`() {
        val token = provider.createAccessToken(UUID.randomUUID())
        assertEquals("USER", provider.getRole(token))
    }

    @Test
    fun `getRole falls back to USER when the claim is absent`() {
        // Refresh 토큰은 role claim을 담지 않는다 → 폴백 확인
        val token = provider.createRefreshToken(UUID.randomUUID())
        assertEquals("USER", provider.getRole(token))
    }

    @Test
    fun `token signed with different key should fail validation`() {
        val other = JwtTokenProvider(
            JwtProperties(
                secret = "other-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256",
                accessTokenExpiry = 3_600_000L,
            )
        )
        val token = other.createAccessToken(UUID.randomUUID())
        assertFalse(provider.validate(token))
    }

    @Test
    fun `malformed token should fail validation`() {
        assertFalse(provider.validate("not.a.valid.jwt"))
    }

    @Test
    fun `expired token should fail validation`() {
        val expiredProps = JwtProperties(
            secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
            accessTokenExpiry = 1L,
        )
        val expiredProvider = JwtTokenProvider(expiredProps)
        val token = expiredProvider.createAccessToken(UUID.randomUUID())
        Thread.sleep(50)
        assertFalse(provider.validate(token))
    }
}
