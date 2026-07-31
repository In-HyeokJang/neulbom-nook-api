package com.neulbom.nook.api.global.mqtt

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.boot.health.contributor.Status
import org.springframework.integration.mqtt.event.MqttConnectionFailedEvent
import org.springframework.integration.mqtt.event.MqttSubscribedEvent

/**
 * MqttHealthIndicator 단위 테스트.
 *
 * 핵심 회귀: 영속 세션(cleanSession=false) 재연결 시 MqttSubscribedEvent 가 발행되지 않아
 * DOWN 이 고착되던 문제. 메시지 수신(markAlive)으로 복구되는지 확인한다.
 */
class MqttHealthIndicatorTest {

    private lateinit var indicator: MqttHealthIndicator

    @BeforeEach
    fun setUp() {
        indicator = MqttHealthIndicator()
    }

    /** 이벤트 객체는 source 만 있으면 되므로 상태 추적에 영향이 없는 더미를 쓴다. */
    private fun subscribedEvent() = MqttSubscribedEvent(this, "nook/+/sensor", 1)

    private fun connectionFailedEvent() = MqttConnectionFailedEvent(this, RuntimeException("연결 유실"))

    @Test
    fun `최초 구독 전에는 DOWN 이다`() {
        assertEquals(Status.DOWN, indicator.health().status)
    }

    @Test
    fun `구독 성공 이벤트를 받으면 UP 이 된다`() {
        indicator.onSubscribed(subscribedEvent())

        assertEquals(Status.UP, indicator.health().status)
    }

    @Test
    fun `연결 유실 이벤트를 받으면 DOWN 이 된다`() {
        indicator.onSubscribed(subscribedEvent())

        indicator.onConnectionFailed(connectionFailedEvent())

        assertEquals(Status.DOWN, indicator.health().status)
    }

    @Test
    fun `연결 유실 후 재구독 이벤트가 없어도 메시지 수신으로 UP 으로 복구된다`() {
        // given: 연결이 한 번 끊겨 DOWN 으로 떨어진 상태
        indicator.onSubscribed(subscribedEvent())
        indicator.onConnectionFailed(connectionFailedEvent())
        assertEquals(Status.DOWN, indicator.health().status)

        // when: 영속 세션이라 재구독 이벤트 없이 메시지만 다시 들어온다
        indicator.markAlive()

        // then: 실제로 수신 중이므로 UP 이어야 한다 (2026-07-31 실장애 회귀)
        assertEquals(Status.UP, indicator.health().status)
    }

    @Test
    fun `메시지 수신 후 다시 연결이 끊기면 DOWN 으로 돌아간다`() {
        indicator.markAlive()
        assertEquals(Status.UP, indicator.health().status)

        indicator.onConnectionFailed(connectionFailedEvent())

        assertEquals(Status.DOWN, indicator.health().status)
    }

    @Test
    fun `health 상세에 connected 플래그가 포함된다`() {
        indicator.markAlive()

        assertEquals(true, indicator.health().details["connected"])
    }
}
