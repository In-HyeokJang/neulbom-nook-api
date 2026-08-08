package com.neulbom.nook.api.domain.sensor

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.OffsetDateTime
import java.util.UUID

interface SensorHourlyRepository : JpaRepository<SensorDataHourly, SensorDataHourlyId> {
    /**
     * 특정 기기의 시간 버킷 범위 내 집계 데이터를 최신순으로 조회합니다.
     * 차트 API에서 조회 범위 > 24시간인 경우에 사용합니다.
     *
     * @param deviceId 기기 UUID
     * @param from     조회 시작 일시
     * @param to       조회 종료 일시
     * @param pageable 페이지를 나누려는 게 아니라 **가져올 행 수의 상한**이다
     *                 (`SensorQueryLimits.MAX_POINTS`)
     * @return 시간별 집계 데이터 목록 (최신순)
     */
    fun findAllByDeviceIdAndBucketBetweenOrderByBucketDesc(
        deviceId: UUID,
        from: OffsetDateTime,
        to: OffsetDateTime,
        pageable: Pageable,
    ): List<SensorDataHourly>
}
