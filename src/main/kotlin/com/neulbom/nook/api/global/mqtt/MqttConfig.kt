package com.neulbom.nook.api.global.mqtt

import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.integration.channel.DirectChannel
import org.springframework.integration.mqtt.core.DefaultMqttPahoClientFactory
import org.springframework.integration.mqtt.core.MqttPahoClientFactory
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter
import org.springframework.messaging.MessageChannel
import org.springframework.messaging.MessageHandler

/**
 * MQTT 인바운드/아웃바운드 Spring Integration 설정.
 * `mqtt.enabled=true` 일 때만 빈을 등록합니다.
 */
@Configuration
@ConditionalOnProperty(name = ["mqtt.enabled"], havingValue = "true")
class MqttConfig(private val props: MqttProperties) {

    /**
     * Eclipse Paho MQTT 클라이언트 팩토리.
     * 브로커 URL, 사용자명/비밀번호, 자동 재연결 옵션을 설정합니다.
     *
     * @return MqttPahoClientFactory
     */
    @Bean
    fun mqttClientFactory(): MqttPahoClientFactory {
        val options = MqttConnectOptions().apply {
            serverURIs = arrayOf(props.brokerUrl)
            if (props.username.isNotBlank()) {
                userName = props.username
                password = props.password.toCharArray()
            }
            isAutomaticReconnect = true
            isCleanSession = false
        }
        return DefaultMqttPahoClientFactory().also { it.connectionOptions = options }
    }

    /**
     * 인바운드 채널 — MQTT → Spring Integration.
     *
     * @return DirectChannel
     */
    @Bean
    fun mqttInputChannel(): MessageChannel = DirectChannel()

    /**
     * MQTT 인바운드 어댑터.
     * `nook/+/sensor` 및 `nook/+/status` 토픽을 구독합니다.
     *
     * @return MqttPahoMessageDrivenChannelAdapter
     */
    @Bean
    fun mqttInboundAdapter(): MqttPahoMessageDrivenChannelAdapter {
        val topicPrefix = props.topicPrefix
        return MqttPahoMessageDrivenChannelAdapter(
            "${props.clientId}-inbound",
            mqttClientFactory(),
            "$topicPrefix/+/sensor",
            "$topicPrefix/+/status",
        ).apply {
            setCompletionTimeout(5000)
            setConverter(DefaultPahoMessageConverter())
            setQos(props.qos)
            setOutputChannel(mqttInputChannel())
        }
    }

    /**
     * 아웃바운드 채널 — Spring Integration → MQTT.
     *
     * @return DirectChannel
     */
    @Bean
    fun mqttOutboundChannel(): MessageChannel = DirectChannel()

    /**
     * MQTT 아웃바운드 핸들러.
     * `mqttOutboundChannel`로 전달된 메시지를 EMQX 브로커로 발행합니다.
     *
     * @return MessageHandler
     */
    @Bean
    fun mqttOutboundHandler(): MessageHandler =
        MqttPahoMessageHandler("${props.clientId}-outbound", mqttClientFactory()).apply {
            setAsync(true)
            setDefaultQos(props.qos)
        }
}
