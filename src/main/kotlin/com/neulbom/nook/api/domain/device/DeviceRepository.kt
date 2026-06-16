package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface DeviceRepository : JpaRepository<Device, UUID> {
    fun findAllByUserId(userId: UUID): List<Device>
    fun findByDeviceKey(deviceKey: String): Device?
    fun existsByDeviceKey(deviceKey: String): Boolean

    /**
     * 특정 사용자 소유의 단일 기기를 조회합니다.
     * 소유권이 없는 기기는 null을 반환합니다.
     */
    @Query("SELECT d FROM Device d WHERE d.id = :id AND d.user.id = :userId AND d.isActive = true")
    fun findByIdAndUserId(@Param("id") id: UUID, @Param("userId") userId: UUID): Device?
}
