package com.neulbom.nook.api.domain.sensor

import org.springframework.data.jpa.repository.JpaRepository
import java.time.OffsetDateTime
import java.util.UUID

interface SensorDataRepository : JpaRepository<SensorData, SensorDataId> {
    fun findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(
        deviceId: UUID,
        from: OffsetDateTime,
        to: OffsetDateTime,
    ): List<SensorData>

    /**
     * 특정 기기의 가장 최신 센서 데이터 1건을 조회합니다.
     * 대시보드 현재값 카드 표시에 사용합니다.
     */
    fun findTopByDeviceIdOrderByTimeDesc(deviceId: UUID): SensorData?
}
