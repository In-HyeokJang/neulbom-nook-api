package com.neulbom.nook.api.domain.auth

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.OffsetDateTime
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshToken, UUID> {
    fun findByToken(token: String): RefreshToken?

    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.user.id = :userId")
    fun deleteAllByUserId(userId: UUID)

    fun findAllByUserId(userId: UUID): List<RefreshToken>

    /**
     * 만료된 refresh 토큰을 지운다.
     *
     * 만료 토큰은 인증에 쓸 수 없으니 기능상 해가 없지만, 지우는 쪽이 없으면 계속 쌓인다.
     * 유효기간이 7일이라 로그인 한 번마다 한 행씩 남고, 정지·비번변경 때 무효화되는 것들도
     * 행 자체는 남는다. 아무도 안 보는 테이블이 제일 크게 자란다.
     *
     * @return 지운 행 수
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :now")
    fun deleteExpired(@Param("now") now: OffsetDateTime): Int
}
