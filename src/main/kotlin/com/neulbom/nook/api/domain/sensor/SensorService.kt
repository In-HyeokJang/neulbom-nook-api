package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.sensor.dto.SensorDataResponse
import com.neulbom.nook.api.domain.sensor.dto.SensorHistoryPoint
import com.neulbom.nook.api.domain.sensor.dto.SensorHistoryResponse
import com.neulbom.nook.api.domain.sensor.dto.SensorPayload
import com.neulbom.nook.api.global.exception.BusinessException
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 센서 데이터 저장 및 조회를 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class SensorService(
    private val sensorDataRepository: SensorDataRepository,
    private val sensorHourlyRepository: SensorHourlyRepository,
    private val deviceRepository: DeviceRepository,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    companion object {
        /** 이 임계값을 초과하면 raw 대신 시간별 집계 뷰(sensor_data_hourly)를 조회합니다. */
        private val HOURLY_THRESHOLD: Duration = Duration.ofHours(24)
    }

    /**
     * MQTT로 수신된 센서 데이터를 저장합니다.
     * 기기가 존재하지 않는 경우 저장을 건너뜁니다.
     *
     * @param deviceId 기기 UUID (MQTT 토픽에서 파싱)
     * @param payload  ESP32에서 수신한 센서 페이로드
     * @return 저장된 SensorData, 기기 없으면 null
     */
    @Transactional
    fun saveSensorData(deviceId: UUID, payload: SensorPayload): SensorData? {
        val device = deviceRepository.findById(deviceId).orElse(null) ?: return null
        return sensorDataRepository.save(
            SensorData(
                time = OffsetDateTime.now(),
                device = device,
                temperature = payload.temperature,
                humidity = payload.humidity,
                soilMoisture = payload.soilMoisture,
                light = payload.light,
                co2 = payload.co2,
            ),
        )
    }

    /**
     * 특정 기기의 가장 최신 센서 데이터 1건을 조회합니다.
     * 대시보드 현재값 카드 초기 로드 및 30초 폴링에 사용합니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증용)
     * @return 최신 SensorDataResponse, 데이터 없으면 null
     * @throws BusinessException 기기를 찾을 수 없거나 권한 없는 경우
     */
    fun findLatestByDevice(deviceId: UUID, userId: UUID): SensorDataResponse? {
        deviceRepository.findByIdAndUserId(deviceId, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)
        return sensorDataRepository.findTopByDeviceIdOrderByTimeDesc(deviceId)
            ?.let { SensorDataResponse.from(it) }
    }

    /**
     * 특정 기기의 시간 범위 내 센서 데이터를 조회합니다.
     * 기기가 없거나 현재 사용자 소유가 아니면 404를 던집니다.
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증용)
     * 범위 상한은 24시간이다. 더 긴 구간은 `/sensor/history` 가 집계해서 준다 —
     * 근거는 [SensorQueryLimits] 참고.
     *
     * @param from     조회 시작 일시
     * @param to       조회 종료 일시
     * @return 센서 데이터 응답 목록 (최신순)
     * @throws BusinessException 기기 없음(404), 구간이 뒤집힘/너무 넓음(400)
     */
    fun findByDeviceAndTimeRange(
        deviceId: UUID,
        userId: UUID,
        from: OffsetDateTime,
        to: OffsetDateTime,
    ): List<SensorDataResponse> {
        // [FIX] findById + device.user.id(Lazy Load) 패턴 제거
        // → findByIdAndUserId 단일 JPQL 쿼리로 소유권 검증 (N+1 방지)
        deviceRepository.findByIdAndUserId(deviceId, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)

        SensorQueryLimits.validateRange(
            from, to,
            SensorQueryLimits.MAX_RAW_RANGE,
            "더 긴 기간은 /sensor/history 를 사용해 주세요.",
        )

        return sensorDataRepository
            .findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(deviceId, from, to, pointLimit())
            .also { warnIfTruncated(it.size, deviceId, "raw") }
            .map { SensorDataResponse.from(it) }
    }

    /**
     * 차트용 센서 이력을 조회합니다.
     * 조회 범위에 따라 해상도를 자동 선택합니다:
     * - 24시간 이하: raw 원본 데이터 (sensor_data)
     * - 24시간 초과: 시간별 집계 평균 (sensor_data_hourly)
     *
     * @param deviceId 기기 UUID
     * @param userId   요청 사용자 ID (소유권 검증용)
     * @param from     조회 시작 일시
     * @param to       조회 종료 일시
     * @return resolution("raw"|"hourly") + 데이터 포인트 목록 (최신순)
     * @throws BusinessException 기기를 찾을 수 없거나 권한 없는 경우
     */
    fun getHistory(
        deviceId: UUID,
        userId: UUID,
        from: OffsetDateTime,
        to: OffsetDateTime,
    ): SensorHistoryResponse {
        deviceRepository.findByIdAndUserId(deviceId, userId)
            ?: throw BusinessException("DEVICE_NOT_FOUND", "기기를 찾을 수 없습니다.", HttpStatus.NOT_FOUND)

        SensorQueryLimits.validateRange(
            from, to,
            SensorQueryLimits.MAX_HISTORY_RANGE,
            "기간을 나눠서 조회해 주세요.",
        )

        val useHourly = Duration.between(from, to) > HOURLY_THRESHOLD

        return if (useHourly) {
            val rows = sensorHourlyRepository
                .findAllByDeviceIdAndBucketBetweenOrderByBucketDesc(deviceId, from, to, pointLimit())
                .also { warnIfTruncated(it.size, deviceId, "hourly") }
            val data = rows
                .map { SensorHistoryPoint(it.bucket, it.avgTemperature, it.avgHumidity, it.avgSoilMoisture, it.avgLight, it.avgCo2) }
            SensorHistoryResponse(resolution = "hourly", data = data)
        } else {
            val rows = sensorDataRepository
                .findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(deviceId, from, to, pointLimit())
                .also { warnIfTruncated(it.size, deviceId, "raw") }
            val data = rows
                .map { SensorHistoryPoint(it.time, it.temperature, it.humidity, it.soilMoisture, it.light, it.co2) }
            SensorHistoryResponse(resolution = "raw", data = data)
        }
    }

    /** 가져올 행 수의 상한. 페이지를 나누려는 게 아니라 한 번에 읽을 양을 자르기 위한 것이다. */
    private fun pointLimit(): Pageable = PageRequest.of(0, SensorQueryLimits.MAX_POINTS)

    /**
     * 상한에 걸려 잘렸으면 로그를 남긴다.
     *
     * 범위 상한을 지키면 정상 상황에서는 도달하지 않는 수치다(raw 24시간 ≈ 2,880점).
     * 여기 걸렸다는 것은 전제가 깨졌다는 뜻이고, 그러면 응답은 조용히 일부만 담고 있다.
     * 말없이 자르면 "데이터가 원래 그만큼"인 것처럼 보인다.
     */
    private fun warnIfTruncated(size: Int, deviceId: UUID, resolution: String) {
        if (size >= SensorQueryLimits.MAX_POINTS) {
            log.warn(
                "센서 조회가 상한({})에서 잘렸습니다 — 응답이 구간 전체를 담고 있지 않습니다. deviceId={}, resolution={}",
                SensorQueryLimits.MAX_POINTS, deviceId, resolution,
            )
        }
    }
}
