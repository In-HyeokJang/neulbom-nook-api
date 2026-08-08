package com.neulbom.nook.api.domain.auth

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.OffsetDateTime
import java.util.UUID

interface PasswordResetTokenRepository : JpaRepository<PasswordResetToken, UUID> {

    fun findByTokenHash(tokenHash: String): PasswordResetToken?

    /**
     * 해당 사용자의 미사용 토큰을 모두 사용 처리해 무효화한다.
     * 새 재설정 요청 시 이전 링크가 살아있으면 안 되므로 발급 직전에 호출한다.
     */
    @Modifying
    @Query("UPDATE PasswordResetToken t SET t.usedAt = :now WHERE t.user.id = :userId AND t.usedAt IS NULL")
    fun invalidateAllByUserId(@Param("userId") userId: UUID, @Param("now") now: OffsetDateTime): Int

    /**
     * 더 이상 쓸 수 없게 된 재설정 토큰을 [cutoff] 이전 것부터 지운다.
     *
     * 대상은 "만료됐거나 이미 사용된" 토큰이다. 둘 다 [PasswordResetToken.isUnusable] 이
     * 거부하므로 남겨 둬도 인증에는 쓸 수 없다.
     *
     * 만료 즉시 지우지 않고 [cutoff] 로 여유를 두는 이유: 방금 링크를 쓴 사람이 다시
     * 눌렀을 때 "이미 사용된 링크입니다"와 "그런 링크는 없습니다"는 다른 안내다.
     * 행이 사라지면 뒤엣것이 되어, 사용자는 자기가 방금 한 일을 부정당한다.
     *
     * @return 지운 행 수
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        DELETE FROM PasswordResetToken t
        WHERE t.createdAt < :cutoff AND (t.expiresAt < :now OR t.usedAt IS NOT NULL)
        """,
    )
    fun deleteUnusableCreatedBefore(
        @Param("now") now: OffsetDateTime,
        @Param("cutoff") cutoff: OffsetDateTime,
    ): Int
}
