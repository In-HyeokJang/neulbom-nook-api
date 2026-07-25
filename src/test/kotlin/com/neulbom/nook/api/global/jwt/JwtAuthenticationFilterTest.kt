package com.neulbom.nook.api.global.jwt

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import java.util.UUID

/**
 * JWT 필터가 토큰의 role claim을 Spring Security 권한(ROLE_*)으로 올바르게 변환하는지 검증한다.
 * 실제 JwtTokenProvider로 서명한 토큰을 태워 인증 컨텍스트에 심긴 authority를 확인한다.
 */
class JwtAuthenticationFilterTest {

    private val props = JwtProperties(
        secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
        accessTokenExpiry = 3_600_000L,
        refreshTokenExpiry = 604_800_000L,
    )
    private val provider = JwtTokenProvider(props)
    private val filter = JwtAuthenticationFilter(provider)

    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    private fun runFilterWith(token: String) {
        val req = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer $token") }
        filter.doFilter(req, MockHttpServletResponse(), MockFilterChain())
    }

    @Test
    fun `ADMIN 토큰은 ROLE_ADMIN 권한을 부여한다`() {
        runFilterWith(provider.createAccessToken(UUID.randomUUID(), "ADMIN"))
        val auth = requireNotNull(SecurityContextHolder.getContext().authentication)
        assertTrue(auth.authorities.any { it.authority == "ROLE_ADMIN" })
    }

    @Test
    fun `role 없는(구) 토큰은 ROLE_USER로 폴백한다`() {
        runFilterWith(provider.createAccessToken(UUID.randomUUID()))
        val auth = requireNotNull(SecurityContextHolder.getContext().authentication)
        assertTrue(auth.authorities.any { it.authority == "ROLE_USER" })
        assertFalse(auth.authorities.any { it.authority == "ROLE_ADMIN" })
    }

    @Test
    fun `토큰이 없으면 인증 컨텍스트를 세우지 않는다`() {
        filter.doFilter(MockHttpServletRequest(), MockHttpServletResponse(), MockFilterChain())
        assertNull(SecurityContextHolder.getContext().authentication)
    }
}
