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
}
