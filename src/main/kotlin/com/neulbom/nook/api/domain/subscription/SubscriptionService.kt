package com.neulbom.nook.api.domain.subscription

import com.neulbom.nook.api.domain.subscription.dto.SubscriptionResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 구독/요금제 조회를 담당하는 서비스.
 */
@Service
@Transactional(readOnly = true)
class SubscriptionService(
    private val subscriptionRepository: SubscriptionRepository,
) {

    /**
     * 현재 로그인한 사용자의 활성 구독 정보를 반환합니다.
     * 구독 이력이 없으면 기본 FREE 플랜으로 응답합니다.
     *
     * @param userId 요청 사용자 ID
     * @return SubscriptionResponse (활성 구독 또는 기본 FREE)
     */
    fun getMySubscription(userId: UUID): SubscriptionResponse {
        val subscription = subscriptionRepository.findByUserIdAndStatus(
            userId,
            SubscriptionStatus.ACTIVE.name,
        )
        return subscription?.let { SubscriptionResponse.from(it) } ?: SubscriptionResponse.defaultFree()
    }
}
