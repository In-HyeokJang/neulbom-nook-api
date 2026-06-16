package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.util.UUID

@Entity
@Table(name = "devices")
class Device(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(nullable = false)
    var name: String,

    @Column(name = "device_key", nullable = false, unique = true)
    val deviceKey: String,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
