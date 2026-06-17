package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

/**
 * DeviceSetting JPA 리포지토리.
 */
interface DeviceSettingRepository : JpaRepository<DeviceSetting, UUID> {

    /** 기기 ID로 설정을 조회합니다. */
    fun findByDeviceId(deviceId: UUID): DeviceSetting?

    /** 활성화된 모든 기기 설정을 조회합니다 (앱 시작 시 스케줄러 복원에 사용). */
    fun findAllByIsActiveTrue(): List<DeviceSetting>
}
