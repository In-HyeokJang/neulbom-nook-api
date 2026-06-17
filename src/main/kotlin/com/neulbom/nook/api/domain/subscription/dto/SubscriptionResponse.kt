package com.neulbom.nook.api.domain.subscription.dto

import com.neulbom.nook.api.domain.subscription.Subscription
import com.neulbom.nook.api.domain.subscription.SubscriptionPlan
import com.neulbom.nook.api.domain.subscription.SubscriptionStatus
import java.time.OffsetDateTime

/**
 * 구독 정보 응답 DTO.
 *
 * @property planType  요금제 (FREE, BASIC, PRO)
 * @property status    구독 상태 (ACTIVE, EXPIRED, CANCELLED)
 * @property startedAt 구독 시작 일시 (구독 이력 없으면 null)
 * @property expiredAt 구독 만료 일시 (null이면 무제한)
 */
data class SubscriptionResponse(
    val planType: String,
    val status: String,
    val startedAt: OffsetDateTime?,
    val expiredAt: OffsetDateTime?,
) {
    companion object {
        /**
         * Subscription 엔티티를 SubscriptionResponse DTO로 변환합니다.
         *
         * @param subscription 변환할 구독 엔티티
         * @return SubscriptionResponse DTO
         */
        fun from(subscription: Subscription) = SubscriptionResponse(
            planType = subscription.planType,
            status = subscription.status,
            startedAt = subscription.startedAt,
            expiredAt = subscription.expiredAt,
        )

        /**
         * 구독 이력이 없는 사용자의 기본 FREE 플랜 응답을 반환합니다.
         *
         * @return FREE 플랜 기본 SubscriptionResponse
         */
        fun defaultFree() = SubscriptionResponse(
            planType = SubscriptionPlan.FREE.name,
            status = SubscriptionStatus.ACTIVE.name,
            startedAt = null,
            expiredAt = null,
        )
    }
}
