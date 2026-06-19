package com.neulbom.nook.api.domain.sensor.dto

import java.math.BigDecimal

/**
 * ESP32에서 MQTT로 전송하는 센서 데이터 페이로드 DTO.
 *
 * @property temperature  온도 (섭씨, nullable)
 * @property humidity     습도 (%, nullable)
 * @property soilMoisture 토양 수분 (%, nullable) — 자동급수 트리거 기준
 * @property light        조도 (lux, nullable)
 * @property co2          CO2 농도 (ppm, nullable)
 */
data class SensorPayload(
    val temperature: BigDecimal? = null,
    val humidity: BigDecimal? = null,
    val soilMoisture: BigDecimal? = null,
    val light: Int? = null,
    val co2: BigDecimal? = null,
)
