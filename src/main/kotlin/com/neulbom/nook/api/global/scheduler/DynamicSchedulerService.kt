package com.neulbom.nook.api.global.scheduler

import com.neulbom.nook.api.domain.device.DeviceSetting
import com.neulbom.nook.api.global.mqtt.MqttPublisher
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ScheduledFuture

/**
 * 유저별 기기 급수 스케줄을 동적으로 관리하는 서비스.
 *
 * 기기 설정(DeviceSetting)이 저장/수정될 때 스케줄러를 등록/변경/취소하며,
 * 앱 시작 시 DB에서 활성화된 설정을 로드하여 스케줄을 복원합니다.
 * 스케줄 실행 시 MQTT `nook/{deviceId}/command` 토픽으로 급수 명령을 발행합니다.
 *
 * ObjectMapper 의존성을 제거하고 JSON을 직접 조립하여 auto-configuration 이슈를 방지합니다.
 */
@Service
class DynamicSchedulerService {

    private val log = LoggerFactory.getLogger(DynamicSchedulerService::class.java)

    /** MQTT가 비활성화 상태이면 null — 스케줄 실행 시 로그만 남김 */
    @Suppress("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired(required = false)
    private var mqttPublisher: MqttPublisher? = null

    private val scheduler = ThreadPoolTaskScheduler().apply {
        poolSize = 5
        setThreadNamePrefix("nook-scheduler-")
        initialize()
    }

    /** deviceId → 실행 중인 ScheduledFuture 맵 (스레드 안전) */
    private val tasks = ConcurrentHashMap<UUID, ScheduledFuture<*>>()

    /**
     * 기기 급수 스케줄을 등록합니다.
     * 기존 스케줄이 있으면 취소 후 재등록합니다.
     * [setting.isActive]가 false이면 스케줄을 취소합니다.
     *
     * @param deviceId 기기 UUID
     * @param setting  급수 설정 (간격, 지속 시간, 활성화 여부)
     */
    fun register(deviceId: UUID, setting: DeviceSetting) {
        if (!setting.isActive) {
            cancel(deviceId)
            log.debug("스케줄 비활성화 상태 — 등록 생략. deviceId={}", deviceId)
            return
        }
        scheduleWatering(deviceId, setting.waterIntervalMin, setting.waterDurationSec)
    }

    /**
     * 급수 간격과 지속 시간으로 스케줄을 직접 등록합니다.
     * [CropCycleService]에서 작물 재배 사이클 시작 시 사용합니다.
     *
     * @param deviceId    기기 UUID
     * @param intervalMin 급수 간격 (분)
     * @param durationSec 급수 지속 시간 (초)
     */
    fun register(deviceId: UUID, intervalMin: Int, durationSec: Int) {
        scheduleWatering(deviceId, intervalMin, durationSec)
    }

    /**
     * 기기의 급수 스케줄을 취소합니다.
     *
     * @param deviceId 취소할 기기 UUID
     */
    fun cancel(deviceId: UUID) {
        tasks.remove(deviceId)?.let { future ->
            future.cancel(false)
            log.info("급수 스케줄 취소. deviceId={}", deviceId)
        }
    }

    /**
     * 등록된 모든 스케줄을 취소합니다. 앱 종료 시 호출됩니다.
     */
    @PreDestroy
    fun cancelAll() {
        tasks.keys.toList().forEach { cancel(it) }
        scheduler.shutdown()
        log.info("모든 급수 스케줄 종료 완료.")
    }

    /**
     * 현재 등록된 활성 스케줄 기기 수를 반환합니다.
     *
     * @return 활성 스케줄 수
     */
    fun activeCount(): Int = tasks.size

    /**
     * 급수 스케줄을 실제로 등록하는 내부 메서드.
     * 기존 스케줄을 취소하고 새 스케줄을 등록합니다.
     *
     * @param deviceId    기기 UUID
     * @param intervalMin 급수 간격 (분)
     * @param durationSec 급수 지속 시간 (초)
     */
    private fun scheduleWatering(deviceId: UUID, intervalMin: Int, durationSec: Int) {
        cancel(deviceId)
        val future = scheduler.scheduleAtFixedRate(
            buildTask(deviceId, durationSec),
            Instant.now().plusSeconds(INITIAL_DELAY_SEC),
            Duration.ofMinutes(intervalMin.toLong()),
        )
        tasks[deviceId] = future
        log.info("급수 스케줄 등록 완료. deviceId={}, interval={}min, duration={}sec", deviceId, intervalMin, durationSec)
    }

    /**
     * 급수 명령을 MQTT로 발행하는 Runnable을 생성합니다.
     * JSON 직렬화는 ObjectMapper 없이 직접 문자열 조립으로 처리합니다.
     *
     * @param deviceId    대상 기기 UUID
     * @param durationSec 급수 지속 시간 (초)
     * @return Runnable
     */
    private fun buildTask(deviceId: UUID, durationSec: Int): Runnable = Runnable {
        runCatching {
            // ObjectMapper 의존성 없이 직접 JSON 조립
            val payload = """{"action":"water","duration":$durationSec}"""
            val publisher = mqttPublisher
            if (publisher != null) {
                publisher.publishCommand(deviceId, payload)
                log.debug("급수 명령 발행. deviceId={}, duration={}sec", deviceId, durationSec)
            } else {
                log.warn("MQTT 비활성화 상태 — 급수 명령 스킵. deviceId={}", deviceId)
            }
        }.onFailure {
            log.error("급수 명령 발행 실패. deviceId={}", deviceId, it)
        }
    }

    companion object {
        /** 스케줄 등록 후 첫 실행까지의 초기 지연 (초) */
        private const val INITIAL_DELAY_SEC = 10L
    }
}
