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
        val interval = Duration.ofMinutes(intervalMin.toLong())
        // ★ 첫 실행을 "지금 + 한 주기 뒤"로 잡는다.
        //   예전에는 등록 10초 뒤였는데, 등록은 설정 저장·작물 등록·앱 재시작마다 일어난다.
        //   즉 "설정을 저장하면 10초 뒤 물이 나간다"였고, 서버를 재배포할 때마다 모든 기기에
        //   급수가 한 번씩 나갔다. 설정을 만지는 행위 자체가 급수 트리거여서는 안 된다.
        val future = scheduler.scheduleAtFixedRate(
            buildTask(deviceId, durationSec),
            Instant.now().plus(interval),
            interval,
        )
        tasks[deviceId] = future
        log.info("급수 스케줄 등록 완료. deviceId={}, interval={}min, duration={}sec, 첫 실행={}",
            deviceId, intervalMin, durationSec, Instant.now().plus(interval))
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
            // ★ src="schedule" — 기기가 "사람이 누른 급수"와 "시계가 울린 급수"를 구분하게 한다.
            //   펌웨어는 schedule 명령에만 토양수분·쿨다운·잠금 게이트를 적용한다. 이 필드가
            //   없으면 기기는 둘을 구분할 수 없어 젖은 흙에도 시간마다 물을 붓는다.
            val payload = """{"action":"water","duration":$durationSec,"src":"schedule"}"""
            val publisher = mqttPublisher
            if (publisher != null) {
                publisher.publishCommand(deviceId, payload)
                log.debug("급수 명령 발행. deviceId={}, duration={}sec", deviceId, durationSec)
            } else {
                log.warn("MQTT 비활성화 상태 — 급수 명령 스킵. deviceId={}", deviceId)
            }
        }.onFailure {
            // 여기서 삼키는 것은 의도된 것이다. 스케줄 급수에는 다음 주기가 있고, 예외가
            // ScheduledFuture 밖으로 나가면 그 기기의 스케줄이 통째로 취소된다 —
            // 브로커가 잠깐 끊긴 대가로 급수가 영원히 멈춘다.
            // 다만 사용자는 이 실패를 알 방법이 여전히 없다. 그건 알림 채널(X-3)의 몫이다.
            log.error("급수 명령 발행 실패 — 다음 주기에 재시도됨. deviceId={}", deviceId, it)
        }
    }
}
