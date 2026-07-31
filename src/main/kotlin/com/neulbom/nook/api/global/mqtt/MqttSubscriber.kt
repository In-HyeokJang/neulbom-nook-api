package com.neulbom.nook.api.global.mqtt

import tools.jackson.databind.ObjectMapper
import com.neulbom.nook.api.domain.device.DeviceService
import com.neulbom.nook.api.domain.device.DeviceStatus
import com.neulbom.nook.api.domain.sensor.SensorService
import com.neulbom.nook.api.domain.sensor.dto.SensorPayload
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.integration.annotation.ServiceActivator
import org.springframework.messaging.Message
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * MQTT 인바운드 메시지 구독자.
 * `mqttInputChannel`로 수신된 메시지를 토픽 유형에 따라 라우팅합니다.
 * `mqtt.enabled=true` 일 때만 활성화됩니다.
 *
 * 처리 토픽:
 * - `nook/{deviceId}/sensor` → SensorData 저장 + Device.lastSeenAt 갱신
 * - `nook/{deviceId}/status` → Device.status 갱신 (ONLINE / OFFLINE)
 */
@Component
@ConditionalOnProperty(name = ["mqtt.enabled"], havingValue = "true")
class MqttSubscriber(
    private val sensorService: SensorService,
    private val deviceService: DeviceService,
    private val objectMapper: ObjectMapper,
    private val mqttHealthIndicator: MqttHealthIndicator,
) {

    private val log = LoggerFactory.getLogger(MqttSubscriber::class.java)

    /**
     * MQTT 메시지를 수신하여 토픽에 따라 처리합니다.
     *
     * @param message Spring Integration Message (헤더에 mqtt_receivedTopic 포함)
     */
    @ServiceActivator(inputChannel = "mqttInputChannel")
    fun handle(message: Message<*>) {
        // 메시지가 도착했다 = 브로커와 연결돼 있다. 영속 세션 재연결 시 재구독 이벤트가
        // 오지 않아 헬스가 DOWN 으로 고착되는 것을 막는다. 토픽이 잘못돼 아래에서
        // 버려지더라도 연결 사실은 성립하므로 파싱 이전에 기록한다.
        mqttHealthIndicator.markAlive()

        val topic = message.headers["mqtt_receivedTopic"] as? String ?: return
        val payload = message.payload.toString()
        val parts = topic.split("/")

        if (parts.size < 3) {
            log.warn("MQTT 토픽 형식 오류: {}", topic)
            return
        }

        val deviceId = runCatching { UUID.fromString(parts[1]) }.getOrElse {
            log.warn("MQTT 토픽에서 deviceId 파싱 실패: {}", parts[1])
            return
        }

        when (parts[2]) {
            "sensor" -> handleSensor(deviceId, payload)
            "status" -> handleStatus(deviceId, payload)
            else -> log.debug("알 수 없는 토픽 유형 무시: {}", topic)
        }
    }

    /**
     * 센서 데이터 토픽 처리.
     * JSON 페이로드를 SensorPayload로 역직렬화하여 저장합니다.
     *
     * @param deviceId 기기 UUID
     * @param payload  JSON 문자열
     */
    private fun handleSensor(deviceId: UUID, payload: String) {
        runCatching {
            val sensorPayload = objectMapper.readValue(payload, SensorPayload::class.java)
            sensorService.saveSensorData(deviceId, sensorPayload)
            deviceService.updateLastSeen(deviceId)
            log.debug("센서 데이터 저장 완료. deviceId={}", deviceId)
        }.onFailure {
            log.error("센서 데이터 처리 실패. deviceId={}, payload={}", deviceId, payload, it)
        }
    }

    /**
     * 기기 상태 토픽 처리.
     * payload가 "online"이면 ONLINE, 그 외는 OFFLINE으로 설정합니다.
     *
     * @param deviceId 기기 UUID
     * @param payload  "online" 또는 "offline"
     */
    private fun handleStatus(deviceId: UUID, payload: String) {
        val status = if (payload.trim().lowercase() == "online") DeviceStatus.ONLINE else DeviceStatus.OFFLINE
        runCatching {
            deviceService.updateStatusById(deviceId, status)
            log.debug("기기 상태 갱신. deviceId={}, status={}", deviceId, status)
        }.onFailure {
            log.error("기기 상태 갱신 실패. deviceId={}", deviceId, it)
        }
    }
}
