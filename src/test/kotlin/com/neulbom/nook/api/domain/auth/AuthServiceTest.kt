package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.auth.dto.LoginRequest
import com.neulbom.nook.api.domain.auth.dto.SignupRequest
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import com.neulbom.nook.api.global.jwt.JwtProperties
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder

@ExtendWith(MockitoExtension::class)
class AuthServiceTest {

    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var refreshTokenRepository: RefreshTokenRepository

    private val passwordEncoder = BCryptPasswordEncoder()
    private val jwtProps = JwtProperties(
        secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
        accessTokenExpiry = 3_600_000L,
        refreshTokenExpiry = 604_800_000L,
    )
    private val jwtTokenProvider = JwtTokenProvider(jwtProps)
    private lateinit var authService: AuthService

    @BeforeEach
    fun setUp() {
        authService = AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtTokenProvider, jwtProps)
    }

    @Test
    fun `signup throws BusinessException when email already exists`() {
        `when`(userRepository.existsByEmail("dup@test.com")).thenReturn(true)
        val ex = assertThrows(BusinessException::class.java) {
            authService.signup(SignupRequest("dup@test.com", "password1"))
        }
        assertEquals("EMAIL_DUPLICATE", ex.errorCode)
    }

    @Test
    fun `login throws BusinessException when user not found`() {
        `when`(userRepository.findByEmail("none@test.com")).thenReturn(null)
        val ex = assertThrows(BusinessException::class.java) {
            authService.login(LoginRequest("none@test.com", "password1"))
        }
        assertEquals("INVALID_CREDENTIALS", ex.errorCode)
    }

    @Test
    fun `login throws BusinessException when password is wrong`() {
        // id는 null이어도 됨 — 비밀번호 불일치로 issueTokens 도달 전에 throw
        val user = User(email = "user@test.com", passwordHash = passwordEncoder.encode("correct")!!)
        `when`(userRepository.findByEmail("user@test.com")).thenReturn(user)
        val ex = assertThrows(BusinessException::class.java) {
            authService.login(LoginRequest("user@test.com", "wrong"))
        }
        assertEquals("INVALID_CREDENTIALS", ex.errorCode)
    }

    @Test
    fun `refresh throws BusinessException when token not found`() {
        `when`(refreshTokenRepository.findByToken("bad-token")).thenReturn(null)
        val ex = assertThrows(BusinessException::class.java) {
            authService.refresh("bad-token")
        }
        assertEquals("INVALID_TOKEN", ex.errorCode)
    }
}
