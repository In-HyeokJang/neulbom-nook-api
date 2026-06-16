package com.neulbom.nook.api.global.mqtt

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * MQTT 연결 설정 프로퍼티.
 * application.yml의 `mqtt.*` 키와 바인딩됩니다.
 *
 * @property enabled      MQTT 활성화 여부 (false면 빈 등록 생략)
 * @property brokerUrl    EMQX 브로커 URL (예: tcp://localhost:1883)
 * @property clientId     클라이언트 식별자
 * @property username     인증 사용자명
 * @property password     인증 비밀번호
 * @property topicPrefix  토픽 공통 prefix (기본값: nook)
 * @property qos          QoS 레벨 (기본값: 1)
 */
@ConfigurationProperties(prefix = "mqtt")
data class MqttProperties(
    val enabled: Boolean = false,
    val brokerUrl: String = "tcp://localhost:1883",
    val clientId: String = "nook-api",
    val username: String = "",
    val password: String = "",
    val topicPrefix: String = "nook",
    val qos: Int = 1,
)
