package com.neulbom.nook.api.domain.subscription

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface SubscriptionRepository : JpaRepository<Subscription, UUID> {
    fun findAllByUserId(userId: UUID): List<Subscription>
    fun findByUserIdAndDeviceId(userId: UUID, deviceId: UUID): Subscription?
}
