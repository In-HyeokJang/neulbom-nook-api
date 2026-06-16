package com.neulbom.nook.api.domain.subscription

import com.neulbom.nook.api.domain.device.Device
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "subscriptions")
class Subscription(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    val device: Device,

    @Column(nullable = false)
    var plan: String = "FREE",

    @Column(name = "expires_at")
    var expiresAt: OffsetDateTime? = null,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
