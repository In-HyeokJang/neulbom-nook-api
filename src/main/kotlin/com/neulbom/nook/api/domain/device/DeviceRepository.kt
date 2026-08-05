package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface DeviceRepository : JpaRepository<Device, UUID> {
    /** 특정 사용자의 활성화된 기기 목록을 조회합니다. */
    fun findAllByUserIdAndIsActiveTrue(userId: UUID): List<Device>
    fun findByDeviceKey(deviceKey: String): Device?

    /** 관리자 대시보드 통계용 활성 기기 수. */
    fun countByIsActiveTrue(): Long

    /** 활성 기기 중 동일 device_key 존재 여부 (V12 partial unique index 대응) */
    @Query("SELECT COUNT(d) > 0 FROM Device d WHERE d.deviceKey = :deviceKey AND d.isActive = true")
    fun existsByDeviceKeyAndIsActiveTrue(@Param("deviceKey") deviceKey: String): Boolean

    /**
     * 특정 사용자 소유의 단일 기기를 조회합니다.
     * 소유권이 없는 기기는 null을 반환합니다.
     */
    @Query("SELECT d FROM Device d WHERE d.id = :id AND d.user.id = :userId AND d.isActive = true")
    fun findByIdAndUserId(@Param("id") id: UUID, @Param("userId") userId: UUID): Device?

    /** 회원 탈퇴 시 해당 사용자의 모든 활성 기기를 비활성화합니다. */
    @Modifying
    @Query("UPDATE Device d SET d.isActive = false WHERE d.user.id = :userId AND d.isActive = true")
    fun deactivateAllByUserId(@Param("userId") userId: UUID)
}

