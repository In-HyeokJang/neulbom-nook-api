package com.neulbom.nook.api.domain.subscription

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.OffsetDateTime
import java.util.UUID

/**
 * SubscriptionService 단위 테스트.
 * 구독 조회 및 기본 FREE 플랜 응답 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class SubscriptionServiceTest {

    @Mock private lateinit var subscriptionRepository: SubscriptionRepository

    private lateinit var subscriptionService: SubscriptionService

    private val userId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        subscriptionService = SubscriptionService(subscriptionRepository)
    }

    @Test
    fun `getMySubscription returns active subscription when exists`() {
        // given
        val sub = buildSubscription(planType = SubscriptionPlan.BASIC.name, status = SubscriptionStatus.ACTIVE.name)
        `when`(subscriptionRepository.findByUserIdAndStatus(userId, SubscriptionStatus.ACTIVE.name))
            .thenReturn(sub)

        // when
        val result = subscriptionService.getMySubscription(userId)

        // then
        assertEquals(SubscriptionPlan.BASIC.name, result.planType)
        assertEquals(SubscriptionStatus.ACTIVE.name, result.status)
    }

    @Test
    fun `getMySubscription returns FREE default when no subscription exists`() {
        // given
        `when`(subscriptionRepository.findByUserIdAndStatus(userId, SubscriptionStatus.ACTIVE.name))
            .thenReturn(null)

        // when
        val result = subscriptionService.getMySubscription(userId)

        // then
        assertEquals(SubscriptionPlan.FREE.name, result.planType)
        assertEquals(SubscriptionStatus.ACTIVE.name, result.status)
        assertNull(result.startedAt)
        assertNull(result.expiredAt)
    }

    /**
     * 테스트용 Subscription 인스턴스를 생성합니다.
     * user FK는 null이어도 되므로 reflection 없이 빈 객체로 대체합니다.
     */
    private fun buildSubscription(planType: String, status: String): Subscription {
        // Subscription 생성자는 user를 필요로 하지만, 서비스 로직은 user 객체를 직접 사용하지 않음
        // 단위 테스트에서는 실제 User 인스턴스 대신 mock으로 대체
        val userMock = org.mockito.Mockito.mock(com.neulbom.nook.api.domain.user.User::class.java)
        return Subscription(
            user = userMock,
            planType = planType,
            startedAt = OffsetDateTime.now(),
            status = status,
        )
    }
}
