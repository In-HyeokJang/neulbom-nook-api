package com.neulbom.nook.api.domain.sensor

import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.sensor.dto.SensorDataResponse
import com.neulbom.nook.api.domain.sensor.dto.SensorPayload
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 센서 데이터 저장 및 조회를 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class SensorService(
    private val sensorDataRepository: SensorDataRepository,
    private val deviceRepository: DeviceRepository,
) {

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
     * @param from     조회 시작 일시
     * @param to       조회 종료 일시
     * @return 센서 데이터 응답 목록 (최신순)
     * @throws BusinessException 기기를 찾을 수 없거나 권한 없는 경우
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
        return sensorDataRepository
            .findAllByDeviceIdAndTimeBetweenOrderByTimeDesc(deviceId, from, to)
            .map { SensorDataResponse.from(it) }
    }
}
