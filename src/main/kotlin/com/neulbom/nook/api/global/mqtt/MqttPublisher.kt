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
     * 실패하면 [MqttPublishException]을 던집니다. 예전에는 로그만 남기고 삼켰는데, 그러면
     * 브로커가 죽어 있어도 사용자는 200과 "명령을 보냈습니다"를 받았다. 호출자가 실패를
     * 알아야 사용자에게 전할 수 있으므로, 삼킬지 말지는 호출자가 정한다 — 사람이 누른
     * 요청은 전하고(503), 스케줄러는 계속 삼킨다(다음 주기가 있다).
     *
     * @param deviceId 대상 기기 UUID
     * @param payload  JSON 형식의 제어 명령 (예: {"action":"water","duration":5})
     * @throws MqttPublishException 브로커로 넘기지 못한 경우
     */
    fun publishCommand(deviceId: UUID, payload: String) {
        val topic = "${props.topicPrefix}/$deviceId/command"
        val message = MessageBuilder.withPayload(payload)
            .setHeader(MqttHeaders.TOPIC, topic)
            .setHeader(MqttHeaders.QOS, props.qos)
            .build()

        val accepted = try {
            mqttOutboundChannel.send(message)
        } catch (e: Exception) {
            log.error("MQTT 명령 발행 실패. topic={}", topic, e)
            throw MqttPublishException(topic, e)
        }

        // send() 는 예외 없이 false 를 돌려줄 수도 있다(채널이 메시지를 받지 못한 경우).
        // 이 경우를 그냥 통과시키면 삼키던 예전과 똑같아진다.
        if (!accepted) {
            log.error("MQTT 명령이 채널에서 거부됨. topic={}", topic)
            throw MqttPublishException(topic)
        }

        log.debug("MQTT 명령 발행 완료. topic={}, payload={}", topic, payload)
    }
}
