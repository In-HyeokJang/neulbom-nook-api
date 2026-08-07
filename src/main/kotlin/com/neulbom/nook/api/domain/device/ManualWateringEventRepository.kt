package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 수동 급수 상한 판정에 쓰는 집계 전용 리포지토리.
 *
 * 집계 기준은 달력상의 '오늘'이 아니라 **호출 시점 기준 직전 24시간**이다.
 * 자정 리셋 방식은 23:59와 00:01에 몰아 쓰면 상한이 두 배가 되는 구멍이 생긴다.
 */
interface ManualWateringEventRepository : JpaRepository<ManualWateringEvent, UUID> {

    /** 해당 기기의 가장 최근 수동 급수 시각. 쿨다운 판정용. 기록이 없으면 null. */
    @Query("SELECT MAX(e.createdAt) FROM ManualWateringEvent e WHERE e.deviceId = :deviceId")
    fun findLastCreatedAt(@Param("deviceId") deviceId: UUID): OffsetDateTime?

    /** [since] 이후 발행된 수동 급수의 누적 시간(초). 기록이 없으면 SUM이 null이므로 0으로 접는다. */
    @Query(
        """
        SELECT COALESCE(SUM(e.durationSec), 0L) FROM ManualWateringEvent e
        WHERE e.deviceId = :deviceId AND e.createdAt >= :since
        """,
    )
    fun sumDurationSecSince(
        @Param("deviceId") deviceId: UUID,
        @Param("since") since: OffsetDateTime,
    ): Long

    /** [since] 이후 발행된 수동 급수 횟수. 짧은 명령 반복(펌프 온오프 연타)을 막는다. */
    fun countByDeviceIdAndCreatedAtGreaterThanEqual(deviceId: UUID, since: OffsetDateTime): Long
}
