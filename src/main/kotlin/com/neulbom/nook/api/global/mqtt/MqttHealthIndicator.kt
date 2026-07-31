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
 * - [markAlive] : 인바운드 메시지 수신 = 연결돼 있다는 직접 증거 → UP
 *
 * 최초 구독 전까지는 DOWN 이며, 이는 readiness 관점에서 의도된 동작이다.
 *
 * ## markAlive 가 필요한 이유 (2026-07-31 실장애)
 *
 * 이벤트만으로 판정하면 **영속 세션에서 DOWN 이 고착된다.**
 * `MqttConfig` 는 `isCleanSession=false` 라 브로커가 세션과 구독을 보관한다.
 * 이 상태로 재연결하면 어댑터가 재구독할 필요가 없어 [MqttSubscribedEvent] 가
 * 발행되지 않고, 앞서 유실 시점에 찍힌 DOWN 이 그대로 남는다.
 *
 * 실제로 API 가 메시지를 정상 수신(EMQX `delivered_msgs` 증가)하는 중에도
 * `/actuator/health` 가 503 DOWN 을 반환했고, 브로커 장애로 오진해 조사에 시간을 썼다.
 *
 * 메시지가 도착했다는 사실은 구독·연결이 모두 살아 있다는 가장 강한 증거이므로
 * 이를 UP 신호로 함께 사용한다. 연결이 끊기면 [MqttConnectionFailedEvent] 가
 * 다시 DOWN 으로 되돌리므로 과대 보고 위험은 없다.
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

    /**
     * 인바운드 메시지 수신을 연결 증거로 기록한다. `MqttSubscriber` 가 매 메시지마다 호출한다.
     *
     * 영속 세션 재연결처럼 [MqttSubscribedEvent] 가 발행되지 않는 경로에서
     * DOWN 이 고착되는 것을 막는 복구 신호다. 토픽 형식이 잘못된 메시지라도
     * "브로커로부터 무언가를 받았다"는 사실은 동일하게 성립하므로 파싱 이전에 호출한다.
     */
    fun markAlive() {
        connected.set(true)
    }

    override fun health(): Health =
        if (connected.get()) {
            Health.up().withDetail("connected", true).build()
        } else {
            Health.down().withDetail("connected", false).build()
        }
}
