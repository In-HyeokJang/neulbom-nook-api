package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

/**
 * 수동 급수 명령이 발행됐다는 사실의 기록.
 *
 * 이 행이 있다는 것은 **서버가 MQTT로 명령을 내보냈다**는 뜻이지, 기기가 실제로 물을
 * 줬다는 뜻이 아니다. 기기의 실제 급수 결과는 ACK(X-1)가 들어와야 알 수 있다.
 * 상한 판정은 그때까지 "내보낸 명령" 기준으로 보수적으로 한다 — 실제보다 많이 셀 수는
 * 있어도 적게 세지는 않는다.
 *
 * 연관 엔티티를 `@ManyToOne`으로 잡지 않고 ID만 들고 있는 이유: 이 기록은 판정용
 * 집계에만 쓰이고 Device/User 를 타고 들어갈 일이 없다. 연관을 걸면 급수 명령 경로에
 * 불필요한 로딩만 늘어난다.
 *
 * @property deviceId    대상 기기 ID
 * @property userId      명령을 발행한 사용자 ID
 * @property durationSec 요청된 급수 시간(초). 요청에 없으면 최악값으로 계상한다.
 */
@Entity
@Table(name = "manual_watering_events")
class ManualWateringEvent(

    @Column(name = "device_id", nullable = false)
    var deviceId: UUID,

    @Column(name = "user_id", nullable = false)
    var userId: UUID,

    @Column(name = "duration_sec", nullable = false)
    var durationSec: Int,

) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
