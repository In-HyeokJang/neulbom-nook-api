package com.neulbom.nook.api.domain.device

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

/**
 * 소식이 끊긴 기기를 OFFLINE 으로 내리는 스캐너.
 *
 * ## 왜 LWT 만으로는 부족한가
 *
 * 펌웨어는 접속할 때 LWT(will)를 걸어 두므로, 브로커가 연결이 끊긴 걸 알아채면
 * `nook/{id}/status = offline` 을 대신 발행한다. 정상 경로에서는 그걸로 충분하다.
 *
 * 문제는 그 통보가 **오지 않는 경우**다. 브로커가 재시작하면 유언은 발행되지 않고,
 * 서버가 그 순간 끊겨 있었으면 메시지를 못 받는다. 기기가 전원만 뽑힌 채 브로커도 같이
 * 내려간 상황도 마찬가지다. 그러면 화면에는 있지도 않은 "정상 연결"이 계속 떠 있고,
 * 사용자는 물이 나가고 있다고 믿는다. 화분 앞에 가 보기 전까지는 알 수 없다.
 *
 * 그래서 통보를 기다리지 않고 **마지막 소식 시각**으로 직접 판정한다. 기기는 30초마다
 * 센서를 올리므로, 임계값 안에 아무것도 없었다면 연결은 사실상 끊긴 것이다.
 *
 * 이 판정은 되돌릴 수 있다 — 기기에서 메시지가 다시 오면
 * [DeviceService.updateLastSeen] 이 ONLINE 으로 되돌린다.
 *
 * MQTT 가 꺼진 환경에서는 아무도 `lastSeenAt` 을 갱신하지 않아 모든 기기가 OFFLINE 이 되므로,
 * 이 빈 자체를 등록하지 않는다.
 */
@Component
@ConditionalOnProperty(name = ["mqtt.enabled"], havingValue = "true")
class DeviceOfflineScanner(
    private val deviceRepository: DeviceRepository,

    /**
     * 이 시간 동안 아무 메시지도 없으면 OFFLINE 으로 본다 (분).
     *
     * 펌웨어 센서 전송 주기가 30초이므로 3분은 여섯 번 연속으로 빠진 것이다. 더 짧게 잡으면
     * WiFi 가 잠깐 흔들릴 때마다 화면이 깜빡이고, 더 길게 잡으면 "물이 안 나가고 있다"는
     * 사실을 아는 데 그만큼 오래 걸린다.
     */
    @Value("\${device.offline-threshold-minutes:3}") private val offlineThresholdMinutes: Long,
) {

    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * 임계값을 넘긴 기기를 일괄 OFFLINE 처리한다.
     *
     * `fixedDelay` 라 이전 실행이 끝난 뒤 1분을 센다. `fixedRate` 였다면 DB 가 느려질 때
     * 실행이 겹쳐 같은 UPDATE 가 서로를 기다리게 된다.
     *
     * 예외를 잡지 않는다. `@Scheduled` 는 예외를 로그로 남기고 삼키며 다음 주기를 그대로
     * 실행한다 — 여기서 굳이 삼키면 트랜잭션은 이미 롤백 표시된 채로 커밋 시점에 다시
     * 터져서, 로그만 두 겹이 된다. (`DynamicSchedulerService` 는 원시 스케줄러를 써서
     * 예외가 나가면 그 기기 스케줄이 취소되므로 사정이 다르다.)
     */
    @Scheduled(fixedDelayString = "\${device.offline-scan-interval-ms:60000}")
    @Transactional
    fun markStaleDevicesOffline() {
        val threshold = OffsetDateTime.now().minusMinutes(offlineThresholdMinutes)
        val changed = deviceRepository.markStaleDevicesOffline(threshold)

        if (changed > 0) {
            log.info("{}분간 소식 없는 기기 {}대를 OFFLINE 으로 변경.", offlineThresholdMinutes, changed)
        }
    }
}
