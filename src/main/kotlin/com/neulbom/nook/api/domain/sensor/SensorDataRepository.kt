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
}
