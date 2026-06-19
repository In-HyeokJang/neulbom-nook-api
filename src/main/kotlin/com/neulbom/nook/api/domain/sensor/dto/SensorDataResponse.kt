package com.neulbom.nook.api.domain.sensor.dto

import com.neulbom.nook.api.domain.sensor.SensorData
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * 센서 데이터 응답 DTO.
 *
 * @property time         측정 일시 (TimescaleDB 파티션 키)
 * @property temperature  온도 (섭씨)
 * @property humidity     습도 (%)
 * @property soilMoisture 토양 수분 (%)
 * @property light        조도 (lux)
 * @property co2          CO2 농도 (ppm)
 */
data class SensorDataResponse(
    val time: OffsetDateTime,
    val temperature: BigDecimal?,
    val humidity: BigDecimal?,
    val soilMoisture: BigDecimal?,
    val light: Int?,
    val co2: BigDecimal?,
) {
    companion object {
        /**
         * SensorData 엔티티를 SensorDataResponse DTO로 변환합니다.
         *
         * @param entity 변환할 SensorData 엔티티
         * @return SensorDataResponse DTO
         */
        fun from(entity: SensorData) = SensorDataResponse(
            time = entity.time,
            temperature = entity.temperature,
            humidity = entity.humidity,
            soilMoisture = entity.soilMoisture,
            light = entity.light,
            co2 = entity.co2,
        )
    }
}
