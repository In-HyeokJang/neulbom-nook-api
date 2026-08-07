package com.neulbom.nook.api.global.jwt

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import java.util.Optional
import java.util.UUID

/**
 * JWT 필터가 **토큰이 아니라 DB의 현재 상태**로 인증을 세우는지 검증한다.
 *
 * 토큰 claim 만 믿으면 정지·강등이 토큰 만료(운영 기본 30분)까지 반영되지 않는다.
 * 여기 있는 테스트들은 그 30분이 사라졌다는 것을 확인한다.
 */
class JwtAuthenticationFilterTest {

    private val props = JwtProperties(
        secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
        accessTokenExpiry = 3_600_000L,
        refreshTokenExpiry = 604_800_000L,
    )
    private val provider = JwtTokenProvider(props)
    private val userRepository = mock(UserRepository::class.java)
    private val filter = JwtAuthenticationFilter(provider, userRepository)

    private val userId: UUID = UUID.randomUUID()

    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    private fun user(
        role: String = "USER",
        isActive: Boolean = true,
        isDeleted: Boolean = false,
    ) = User(
        email = "u@test.com",
        passwordHash = "hash",
        nickname = "n",
        role = role,
        isDeleted = isDeleted,
        isActive = isActive,
    )

    private fun givenStoredUser(user: User?) {
        `when`(userRepository.findById(userId)).thenReturn(Optional.ofNullable(user))
    }

    private fun runFilterWith(token: String) {
        val req = MockHttpServletRequest().apply { addHeader("Authorization", "Bearer $token") }
        filter.doFilter(req, MockHttpServletResponse(), MockFilterChain())
    }

    @Test
    fun `DB가 ADMIN이면 ROLE_ADMIN 권한을 부여한다`() {
        givenStoredUser(user(role = "ADMIN"))
        runFilterWith(provider.createAccessToken(userId, "ADMIN"))

        val auth = requireNotNull(SecurityContextHolder.getContext().authentication)
        assertTrue(auth.authorities.any { it.authority == "ROLE_ADMIN" })
    }

    @Test
    fun `토큰이 ADMIN이어도 DB가 USER면 강등이 즉시 반영된다`() {
        // 강등 직후 상황 — 사용자가 들고 있는 토큰은 아직 role=ADMIN 으로 서명돼 있다
        givenStoredUser(user(role = "USER"))
        runFilterWith(provider.createAccessToken(userId, "ADMIN"))

        val auth = requireNotNull(SecurityContextHolder.getContext().authentication)
        assertTrue(auth.authorities.any { it.authority == "ROLE_USER" })
        assertFalse(auth.authorities.any { it.authority == "ROLE_ADMIN" })
    }

    @Test
    fun `정지된 계정은 토큰이 살아 있어도 인증을 세우지 않는다`() {
        givenStoredUser(user(isActive = false))
        runFilterWith(provider.createAccessToken(userId, "USER"))

        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `탈퇴한 계정은 인증을 세우지 않는다`() {
        givenStoredUser(user(isDeleted = true))
        runFilterWith(provider.createAccessToken(userId, "USER"))

        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `사용자가 없으면 인증을 세우지 않는다`() {
        givenStoredUser(null)
        runFilterWith(provider.createAccessToken(userId, "USER"))

        assertNull(SecurityContextHolder.getContext().authentication)
    }

    @Test
    fun `토큰이 없으면 DB를 보지도 않고 인증 컨텍스트를 세우지 않는다`() {
        filter.doFilter(MockHttpServletRequest(), MockHttpServletResponse(), MockFilterChain())

        assertNull(SecurityContextHolder.getContext().authentication)
        org.mockito.Mockito.verifyNoInteractions(userRepository)
    }
}
