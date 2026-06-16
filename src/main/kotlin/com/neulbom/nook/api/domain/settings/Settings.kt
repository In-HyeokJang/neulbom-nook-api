package com.neulbom.nook.api.domain.settings

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.global.entity.BaseEntity
import jakarta.persistence.*
import java.util.UUID

@Entity
@Table(name = "settings")
class Settings(
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    val user: User,

    @Column(name = "notification_enabled", nullable = false)
    var notificationEnabled: Boolean = true,

    @Column(name = "temperature_unit", nullable = false)
    var temperatureUnit: String = "CELSIUS",
) : BaseEntity() {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null
}
