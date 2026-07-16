package com.neulbom.nook.api.global.mqtt

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.context.event.EventListener
import org.springframework.integration.mqtt.event.MqttConnectionFailedEvent
import org.springframework.integration.mqtt.event.MqttSubscribedEvent
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MQTT 브로커 연결 상태를 헬스체크에 노출하는 인디케이터. (`/actuator/health` 의 `mqtt` 컴포넌트)
 *
 * `mqtt.enabled=true` 일 때만 등록된다.
 *
 * Paho 어댑터에는 현재 연결 여부를 조회하는 지원 API가 없어(연결 상태는 콜백으로만 통지됨),
 * Spring Integration 이 발행하는 연결 이벤트로 상태를 추적한다.
 * - [MqttSubscribedEvent] : 구독 성공 = 브로커 연결됨 → UP
 * - [MqttConnectionFailedEvent] : 연결 실패 또는 연결 유실 → DOWN
 *
 * 자동 재연결(`isAutomaticReconnect=true`) 시 재구독이 일어나며 다시 UP 으로 돌아온다.
 * 최초 구독 전까지는 DOWN 이며, 이는 readiness 관점에서 의도된 동작이다.
 */
@Component
@ConditionalOnProperty(name = ["mqtt.enabled"], havingValue = "true")
class MqttHealthIndicator : HealthIndicator {

    /** 브로커 연결 여부. 이벤트 콜백 스레드와 헬스체크 스레드가 함께 접근하므로 원자적으로 다룬다. */
    private val connected = AtomicBoolean(false)

    /** 구독 성공 = 브로커와 연결된 상태. */
    @EventListener
    fun onSubscribed(event: MqttSubscribedEvent) {
        connected.set(true)
    }

    /** 연결 실패 또는 기존 연결 유실. */
    @EventListener
    fun onConnectionFailed(event: MqttConnectionFailedEvent) {
        connected.set(false)
    }

    override fun health(): Health =
        if (connected.get()) {
            Health.up().withDetail("connected", true).build()
        } else {
            Health.down().withDetail("connected", false).build()
        }
}
