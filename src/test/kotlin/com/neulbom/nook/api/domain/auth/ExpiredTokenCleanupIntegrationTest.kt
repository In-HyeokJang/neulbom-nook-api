package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

/**
 * 만료 토큰 정리 쿼리 검증 (API-15).
 *
 * 지우는 쪽이 없어서 두 테이블이 계속 자라던 자리다. 여기서 확인하는 것은
 * "지워야 할 것만 지우는가" 하나다 — 살아 있는 토큰을 지우면 사용자가 로그아웃된다.
 */
@Transactional
class ExpiredTokenCleanupIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var refreshTokenRepository: RefreshTokenRepository
    @Autowired private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository
    @Autowired private lateinit var userRepository: UserRepository

    private fun owner(email: String = "cleanup@nook.com") =
        userRepository.save(User(email = email, passwordHash = "x", nickname = "정리"))

    @Test
    fun `만료된 refresh 토큰만 지운다`() {
        val user = owner()
        val now = OffsetDateTime.now()
        refreshTokenRepository.save(
            RefreshToken(user = user, token = "expired-token", expiresAt = now.minusDays(1)),
        )
        refreshTokenRepository.save(
            RefreshToken(user = user, token = "alive-token", expiresAt = now.plusDays(7)),
        )

        val deleted = refreshTokenRepository.deleteExpired(now)

        assertEquals(1, deleted)
        assertNull(refreshTokenRepository.findByToken("expired-token"), "만료 토큰은 사라져야 한다")
        assertNotNull(
            refreshTokenRepository.findByToken("alive-token"),
            "살아 있는 토큰을 지우면 로그인 중인 사용자가 튕긴다",
        )
    }

    @Test
    fun `쓸 수 없게 된 재설정 토큰만 지운다`() {
        val user = owner()
        val now = OffsetDateTime.now()

        passwordResetTokenRepository.save(
            PasswordResetToken(user = user, tokenHash = "hash-expired", expiresAt = now.minusMinutes(1)),
        )
        passwordResetTokenRepository.save(
            PasswordResetToken(
                user = user,
                tokenHash = "hash-used",
                expiresAt = now.plusMinutes(30),
                usedAt = now.minusMinutes(5),
            ),
        )
        passwordResetTokenRepository.save(
            PasswordResetToken(user = user, tokenHash = "hash-alive", expiresAt = now.plusMinutes(30)),
        )

        // cutoff 를 미래로 둬서 보존기간 조건은 통과시키고, 만료/사용 조건만 본다
        val deleted = passwordResetTokenRepository.deleteUnusableCreatedBefore(
            now = now,
            cutoff = now.plusDays(1),
        )

        assertEquals(2, deleted)
        assertNull(passwordResetTokenRepository.findByTokenHash("hash-expired"))
        assertNull(passwordResetTokenRepository.findByTokenHash("hash-used"))
        assertNotNull(
            passwordResetTokenRepository.findByTokenHash("hash-alive"),
            "아직 유효한 링크를 지우면 메일을 받은 사람이 쓸 수 없게 된다",
        )
    }

    @Test
    fun `보존기간 안의 토큰은 만료됐어도 남긴다`() {
        // 방금 링크를 쓴 사람이 뒤로 가기로 다시 들어왔을 때, 행이 남아 있어야
        // "이미 사용된 링크입니다"라고 말해 줄 수 있다. 지워 버리면 "없는 링크"가 된다.
        val user = owner()
        val now = OffsetDateTime.now()
        passwordResetTokenRepository.save(
            PasswordResetToken(
                user = user,
                tokenHash = "hash-just-used",
                expiresAt = now.plusMinutes(30),
                usedAt = now,
            ),
        )

        val deleted = passwordResetTokenRepository.deleteUnusableCreatedBefore(
            now = now,
            cutoff = now.minusDays(7),
        )

        assertEquals(0, deleted)
        assertNotNull(passwordResetTokenRepository.findByTokenHash("hash-just-used"))
    }
}
