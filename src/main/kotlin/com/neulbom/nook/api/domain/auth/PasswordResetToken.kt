package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.user.User
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 비밀번호 재설정 토큰 엔티티. (1회용, 만료 있음)
 *
 * 토큰 원문은 저장하지 않고 SHA-256 해시만 보관한다 — DB가 유출되어도 재설정에 사용할 수 없다.
 *
 * @property user      토큰 소유자
 * @property tokenHash 토큰 원문의 SHA-256 hex 해시
 * @property expiresAt 만료 시각
 * @property usedAt    사용 시각 (null이면 미사용)
 */
@Entity
@Table(name = "password_reset_tokens")
class PasswordResetToken(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(name = "token_hash", nullable = false, unique = true)
    val tokenHash: String,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: OffsetDateTime,

    @Column(name = "used_at")
    var usedAt: OffsetDateTime? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: OffsetDateTime = OffsetDateTime.now()

    /** 만료되었거나 이미 사용된 토큰인지. */
    fun isUnusable(now: OffsetDateTime = OffsetDateTime.now()): Boolean =
        usedAt != null || expiresAt.isBefore(now)
}
