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
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.OffsetDateTime
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class AuthServiceTest {

    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var refreshTokenRepository: RefreshTokenRepository
    @Mock private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository
    @Mock private lateinit var passwordResetSender: PasswordResetSender

    private val passwordEncoder = BCryptPasswordEncoder()
    private val jwtProps = JwtProperties(
        secret = "test-secret-key-must-be-at-least-256-bits-long-for-hmac-sha256-algorithm",
        accessTokenExpiry = 1_800_000L,
        refreshTokenExpiry = 604_800_000L,
    )
    private val jwtTokenProvider = JwtTokenProvider(jwtProps)
    private lateinit var authService: AuthService

    @BeforeEach
    fun setUp() {
        authService = AuthService(
            userRepository,
            refreshTokenRepository,
            passwordResetTokenRepository,
            passwordResetSender,
            passwordEncoder,
            jwtTokenProvider,
            jwtProps,
        )
    }

    /** 필수 필드가 늘어나 테스트마다 반복되므로 헬퍼로 뺀다. */
    private fun signupRequest(
        email: String = "user@test.com",
        password: String = "password1",
        nickname: String? = null,
    ) = SignupRequest(
        email = email,
        password = password,
        nickname = nickname,
        name = "홍길동",
        phone = "01012345678",
        agreeTerms = true,
        agreePrivacy = true,
    )

    @Test
    fun `signup throws BusinessException when email already exists`() {
        `when`(userRepository.existsByEmail("dup@test.com")).thenReturn(true)
        val ex = assertThrows(BusinessException::class.java) {
            authService.signup(signupRequest(email = "dup@test.com"))
        }
        assertEquals("EMAIL_DUPLICATE", ex.errorCode)
    }

    @Test
    fun `login throws BusinessException when user not found`() {
        `when`(userRepository.findByEmailAndIsDeletedFalse("none@test.com")).thenReturn(null)
        val ex = assertThrows(BusinessException::class.java) {
            authService.login(LoginRequest("none@test.com", "password1"))
        }
        assertEquals("INVALID_CREDENTIALS", ex.errorCode)
    }

    @Test
    fun `login throws BusinessException when password is wrong`() {
        val user = User(email = "user@test.com", passwordHash = passwordEncoder.encode("correct")!!, nickname = "tester")
        `when`(userRepository.findByEmailAndIsDeletedFalse("user@test.com")).thenReturn(user)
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

    // ── 아이디(이메일) 찾기 ──────────────────────────────────────────────

    @Test
    fun `findEmails masks local part leaving first two characters`() {
        `when`(userRepository.findAllByNameAndPhoneActive("홍길동", "01012345678"))
            .thenReturn(listOf(user(email = "demo@nook.com")))

        assertEquals(listOf("de**@nook.com"), authService.findEmailsByNameAndPhone("홍길동", "01012345678"))
    }

    @Test
    fun `findEmails masks short local part without leaking length`() {
        `when`(userRepository.findAllByNameAndPhoneActive("홍길동", "01012345678"))
            .thenReturn(listOf(user(email = "a@x.com")))

        // 1글자 로컬파트도 최소 2칸으로 채워 원본 길이를 그대로 드러내지 않는다.
        assertEquals(listOf("a*@x.com"), authService.findEmailsByNameAndPhone("홍길동", "01012345678"))
    }

    @Test
    fun `findEmails returns empty list when nobody matches`() {
        `when`(userRepository.findAllByNameAndPhoneActive("없는사람", "01099999999")).thenReturn(emptyList())

        assertEquals(emptyList<String>(), authService.findEmailsByNameAndPhone("없는사람", "01099999999"))
    }

    // ── 비밀번호 재설정 ─────────────────────────────────────────────────

    @Test
    fun `requestPasswordReset stays silent for unknown email (no account enumeration)`() {
        `when`(userRepository.findByEmailAndIsDeletedFalse("none@test.com")).thenReturn(null)

        // 예외를 던지지 않아야 한다 — 던지면 이 엔드포인트가 가입 여부 조회기가 된다.
        authService.requestPasswordReset("none@test.com")

        // 토큰도 발급하지 않고 메일도 보내지 않는다.
        verify(passwordResetTokenRepository, never()).save(any())
        verify(passwordResetSender, never()).send(anyString(), anyString())
    }

    @Test
    fun `resetPassword throws when token is unknown`() {
        `when`(passwordResetTokenRepository.findByTokenHash(anyString())).thenReturn(null)
        val ex = assertThrows(BusinessException::class.java) {
            authService.resetPassword("bogus", "newpassword1")
        }
        assertEquals("INVALID_RESET_TOKEN", ex.errorCode)
    }

    @Test
    fun `resetPassword throws when token already used`() {
        val target = user(email = "user@test.com")
        val used = PasswordResetToken(
            user = target,
            tokenHash = "hash",
            expiresAt = OffsetDateTime.now().plusMinutes(30),
            usedAt = OffsetDateTime.now(),
        )
        `when`(passwordResetTokenRepository.findByTokenHash(anyString())).thenReturn(used)

        val ex = assertThrows(BusinessException::class.java) {
            authService.resetPassword("whatever", "newpassword1")
        }
        assertEquals("INVALID_RESET_TOKEN", ex.errorCode)
    }

    @Test
    fun `resetPassword throws when token expired`() {
        val target = user(email = "user@test.com")
        val expired = PasswordResetToken(
            user = target,
            tokenHash = "hash",
            expiresAt = OffsetDateTime.now().minusMinutes(1),
        )
        `when`(passwordResetTokenRepository.findByTokenHash(anyString())).thenReturn(expired)

        val ex = assertThrows(BusinessException::class.java) {
            authService.resetPassword("whatever", "newpassword1")
        }
        assertEquals("INVALID_RESET_TOKEN", ex.errorCode)
    }

    /** 테스트용 사용자. id가 필요한 경로가 있어 리플렉션으로 채운다. */
    // ── 메일 발송 실패 처리 (API-19) ───────────────────────────────────────

    @Test
    fun `공개 재설정 요청은 메일 발송이 실패해도 조용히 성공한다`() {
        // 성공과 실패의 응답이 달라지는 순간, 이 엔드포인트는 "이 이메일로 가입한 사람이
        // 있는가"를 알려주는 조회기가 된다.
        val target = user(email = "quiet@test.com")
        `when`(userRepository.findByEmailAndIsDeletedFalse("quiet@test.com")).thenReturn(target)
        org.mockito.Mockito.doThrow(MailDeliveryException("quiet@test.com"))
            .`when`(passwordResetSender).send(anyString(), anyString())

        // 예외가 밖으로 나오면 안 된다
        authService.requestPasswordReset("quiet@test.com")

        // 시도는 했다 — 실패를 삼킨 것이지 보내지 않은 게 아니다
        verify(passwordResetSender).send(anyString(), anyString())
    }

    @Test
    fun `관리자 경로는 메일 발송 실패를 그대로 올린다`() {
        // 관리자는 대상 계정이 있다는 걸 이미 알고 누른 것이라 숨길 게 없다. 여기서 삼키면
        // 화면에 "발송 완료"가 뜨고, 관리자는 그 말을 사용자에게 전달하고, 사용자는
        // 오지 않는 메일을 기다린다.
        val target = user(email = "admin-target@test.com")
        org.mockito.Mockito.doThrow(MailDeliveryException("admin-target@test.com"))
            .`when`(passwordResetSender).send(anyString(), anyString())

        assertThrows(MailDeliveryException::class.java) {
            authService.issuePasswordResetLinkNow(target)
        }
    }

    @Test
    fun `관리자 경로는 성공하면 토큰을 발급하고 메일을 보낸다`() {
        val target = user(email = "admin-ok@test.com")

        authService.issuePasswordResetLinkNow(target)

        verify(passwordResetTokenRepository).save(any())
        verify(passwordResetSender).send(anyString(), anyString())
    }

    private fun user(email: String, id: UUID = UUID.randomUUID()): User {
        val u = User(email = email, passwordHash = passwordEncoder.encode("password1")!!, nickname = "tester")
        User::class.java.getDeclaredField("id").apply { isAccessible = true }.set(u, id)
        return u
    }
}
