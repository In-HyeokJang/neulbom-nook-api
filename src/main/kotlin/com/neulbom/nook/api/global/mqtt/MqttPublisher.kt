package com.neulbom.nook.api.global.mqtt

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.integration.mqtt.support.MqttHeaders
import org.springframework.messaging.MessageChannel
import org.springframework.messaging.support.MessageBuilder
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * MQTT 아웃바운드 메시지 발행자.
 * `nook/{deviceId}/command` 토픽으로 ESP32 제어 명령을 발행합니다.
 * `mqtt.enabled=true` 일 때만 활성화됩니다.
 */
@Component
@ConditionalOnProperty(name = ["mqtt.enabled"], havingValue = "true")
class MqttPublisher(
    private val mqttOutboundChannel: MessageChannel,
    private val props: MqttProperties,
) {

    private val log = LoggerFactory.getLogger(MqttPublisher::class.java)

    /**
     * ESP32 기기로 제어 명령을 발행합니다.
     *
     * @param deviceId 대상 기기 UUID
     * @param payload  JSON 형식의 제어 명령 (예: {"action":"water","duration":5})
     */
    fun publishCommand(deviceId: UUID, payload: String) {
        val topic = "${props.topicPrefix}/$deviceId/command"
        runCatching {
            mqttOutboundChannel.send(
                MessageBuilder.withPayload(payload)
                    .setHeader(MqttHeaders.TOPIC, topic)
                    .setHeader(MqttHeaders.QOS, props.qos)
                    .build(),
            )
            log.debug("MQTT 명령 발행 완료. topic={}, payload={}", topic, payload)
        }.onFailure {
            log.error("MQTT 명령 발행 실패. topic={}", topic, it)
        }
    }
}
