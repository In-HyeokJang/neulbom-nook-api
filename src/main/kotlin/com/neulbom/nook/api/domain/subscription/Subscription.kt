package com.neulbom.nook.api.domain.subscription

import com.neulbom.nook.api.domain.user.User
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 사용자 구독/요금제 엔티티.
 *
 * @property user      구독 사용자
 * @property planType  요금제 (FREE, BASIC, PRO)
 * @property startedAt 구독 시작 일시
 * @property expiredAt 구독 만료 일시 (null이면 무제한)
 * @property status    구독 상태 (ACTIVE, EXPIRED, CANCELLED)
 */
@Entity
@Table(name = "subscriptions")
class Subscription(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(name = "plan_type", nullable = false)
    var planType: String = SubscriptionPlan.FREE.name,

    @Column(name = "started_at", nullable = false)
    val startedAt: OffsetDateTime = OffsetDateTime.now(),

    @Column(name = "expired_at")
    var expiredAt: OffsetDateTime? = null,

    @Column(nullable = false)
    var status: String = SubscriptionStatus.ACTIVE.name,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: OffsetDateTime = OffsetDateTime.now()
}
