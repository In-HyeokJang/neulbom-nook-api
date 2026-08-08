package com.neulbom.nook.api.domain.sensor

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.OffsetDateTime
import java.util.UUID

interface SensorDataRepository : JpaRepository<SensorData, SensorDataId> {
    /**
     * 구간 내 원본 데이터를 최신순으로 조회한다.
     *
     * [pageable] 은 페이지를 나누려는 게 아니라 **가져올 행 수의 상한**이다. 상한 없이
     * 두면 잘못 적은 날짜 하나로 수백만 행이 메모리에 올라온다(`SensorQueryLimits` 참고).
     */
    fun findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(
        deviceId: UUID,
        from: OffsetDateTime,
        to: OffsetDateTime,
        pageable: Pageable,
    ): List<SensorData>

    /**
     * 특정 기기의 가장 최신 센서 데이터 1건을 조회합니다.
     * 대시보드 현재값 카드 표시에 사용합니다.
     */
    fun findTopByDeviceIdOrderByTimeDesc(deviceId: UUID): SensorData?
}
