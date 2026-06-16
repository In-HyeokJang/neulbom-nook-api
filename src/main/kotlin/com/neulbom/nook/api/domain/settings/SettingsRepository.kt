package com.neulbom.nook.api.domain.settings

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface SettingsRepository : JpaRepository<Settings, UUID> {
    fun findByUserId(userId: UUID): Settings?
}
