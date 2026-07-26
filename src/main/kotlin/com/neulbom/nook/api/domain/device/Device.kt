package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * ESP32 기기 엔티티.
 *
 * @property user       소유 사용자 (미claim 기기는 null)
 * @property name       사용자 지정 기기명
 * @property deviceKey  ESP32 인증용 고유 키 (X-Device-Key 헤더)
 * @property status     MQTT 연결 상태 (ONLINE / OFFLINE)
 * @property lastSeenAt 마지막 MQTT 메시지 수신 일시
 * @property isActive   활성 여부 (소프트 삭제용)
 */
@Entity
@Table(name = "devices")
class Device(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = true)
    var user: User?,

    @Column(nullable = false)
    var name: String,

    // unique 제약은 DB partial unique index(V12)가 담당 — JPA 레벨 unique=true 불필요
    @Column(name = "device_key", nullable = false)
    val deviceKey: String,

    @Column(nullable = false)
    var status: String = DeviceStatus.OFFLINE.name,

    @Column(name = "last_seen_at")
    var lastSeenAt: OffsetDateTime? = null,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,

    @Column
    var zone: String? = null,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
