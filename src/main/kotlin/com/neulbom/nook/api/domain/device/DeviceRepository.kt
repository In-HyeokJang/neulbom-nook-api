package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface DeviceRepository : JpaRepository<Device, UUID> {
    fun findAllByUserId(userId: UUID): List<Device>
    fun findByDeviceKey(deviceKey: String): Device?
    fun existsByDeviceKey(deviceKey: String): Boolean
}
