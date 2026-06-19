package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.device.Device
import jakarta.persistence.*
import java.io.Serializable
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

// TimescaleDB hypertable requires partition key(time) in every unique constraint
data class SensorDataId(
    val time: OffsetDateTime = OffsetDateTime.now(),
    val id: UUID = UUID.randomUUID(),
) : Serializable

@Entity
@IdClass(SensorDataId::class)
@Table(name = "sensor_data")
class SensorData(
    @Id
    val time: OffsetDateTime,

    @Id
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    val device: Device,

    @Column(precision = 5, scale = 2)
    val temperature: BigDecimal? = null,

    @Column(precision = 5, scale = 2)
    val humidity: BigDecimal? = null,

    @Column(name = "soil_moisture", precision = 5, scale = 2)
    val soilMoisture: BigDecimal? = null,

    val light: Int? = null,

    @Column(precision = 7, scale = 2)
    val co2: BigDecimal? = null,
) {
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: OffsetDateTime = OffsetDateTime.now()
}
