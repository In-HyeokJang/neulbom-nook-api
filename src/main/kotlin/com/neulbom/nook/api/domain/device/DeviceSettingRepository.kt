package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

/**
 * DeviceSetting JPA 리포지토리.
 */
interface DeviceSettingRepository : JpaRepository<DeviceSetting, UUID> {

    /** 기기 ID로 설정을 조회합니다. */
    fun findByDeviceId(deviceId: UUID): DeviceSetting?

    /**
     * 활성화된 모든 기기 설정을 device와 함께 조회합니다 (앱 시작 시 스케줄러 복원에 사용).
     * JOIN FETCH로 N+1 방지.
     */
    @Query("SELECT ds FROM DeviceSetting ds JOIN FETCH ds.device WHERE ds.isActive = true")
    fun findAllByIsActiveTrueWithDevice(): List<DeviceSetting>
}
