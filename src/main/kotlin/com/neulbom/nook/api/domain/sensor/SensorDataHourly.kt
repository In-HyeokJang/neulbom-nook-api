package com.neulbom.nook.api.domain.sensor

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import org.hibernate.annotations.Immutable
import org.hibernate.annotations.Subselect
import org.hibernate.annotations.Synchronize
import java.io.Serializable
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

data class SensorDataHourlyId(
    val bucket: OffsetDateTime = OffsetDateTime.MIN,
    val deviceId: UUID = UUID.randomUUID(),
) : Serializable

/**
 * TimescaleDB 시간별 집계 뷰(sensor_data_hourly)에 대한 읽기 전용 엔티티.
 *
 * @Subselect: 실제 테이블이 아닌 SQL 서브쿼리로 매핑 → ddl-auto:validate 검증 우회
 * @Synchronize: sensor_data 쓰기 후 1차 캐시를 플러시하여 집계 뷰와 정합성 보장
 *
 * 사용 시점: 조회 범위 > 24시간인 차트 API (raw 대신 집계 데이터 반환)
 *
 * @property bucket        시간 버킷 (1시간 단위 시작 일시)
 * @property deviceId      기기 UUID
 * @property avgTemperature 시간 평균 온도 (섭씨)
 * @property avgHumidity   시간 평균 습도 (%)
 * @property avgSoilMoisture 시간 평균 토양 수분 (%)
 * @property avgLight      시간 평균 조도 (lux)
 * @property avgCo2        시간 평균 CO2 (ppm)
 * @property dataCount     집계된 원본 데이터 수
 */
@Entity
@Immutable
@Subselect(
    """
    SELECT bucket, device_id,
           avg_temperature, avg_humidity, avg_soil_moisture,
           avg_light, avg_co2, data_count
    FROM sensor_data_hourly
    """
)
@Synchronize("sensor_data")
@IdClass(SensorDataHourlyId::class)
class SensorDataHourly(
    @Id
    @Column(name = "bucket")
    val bucket: OffsetDateTime,

    @Id
    @Column(name = "device_id")
    val deviceId: UUID,

    @Column(name = "avg_temperature")
    val avgTemperature: BigDecimal?,

    @Column(name = "avg_humidity")
    val avgHumidity: BigDecimal?,

    @Column(name = "avg_soil_moisture")
    val avgSoilMoisture: BigDecimal?,

    @Column(name = "avg_light")
    val avgLight: Int?,

    @Column(name = "avg_co2")
    val avgCo2: BigDecimal?,

    @Column(name = "data_count")
    val dataCount: Long,
)
