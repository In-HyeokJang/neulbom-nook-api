package com.neulbom.nook.api.domain.sensor.dto

import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * 센서 이력 차트 API 단일 데이터 포인트.
 * raw(원본)와 hourly(집계) 모두 동일한 구조로 반환합니다.
 *
 * @property time         측정 일시 (raw: 실제 측정 시각, hourly: 1시간 버킷 시작 시각)
 * @property temperature  온도 (섭씨)
 * @property humidity     습도 (%)
 * @property soilMoisture 토양 수분 (%)
 * @property light        조도 (lux)
 * @property co2          CO2 농도 (ppm)
 */
data class SensorHistoryPoint(
    val time: OffsetDateTime,
    val temperature: BigDecimal?,
    val humidity: BigDecimal?,
    val soilMoisture: BigDecimal?,
    val light: Int?,
    val co2: BigDecimal?,
)

/**
 * 센서 이력 차트 API 응답.
 * 조회 범위에 따라 resolution이 자동으로 결정됩니다.
 *
 * @property resolution 데이터 해상도: "raw"(24h 이내) | "hourly"(24h 초과, 1시간 평균)
 * @property data       센서 데이터 포인트 목록 (최신순)
 */
data class SensorHistoryResponse(
    val resolution: String,
    val data: List<SensorHistoryPoint>,
)
