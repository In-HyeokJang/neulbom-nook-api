package com.neulbom.nook.api.domain.device

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

/**
 * 기기 프로비저닝 레코드 저장소.
 */
interface DeviceProvisioningRepository : JpaRepository<DeviceProvisioning, UUID> {

    /** 정규화된 claim_code로 프로비저닝 레코드를 조회합니다. */
    fun findByClaimCode(claimCode: String): DeviceProvisioning?

    /** 동일 device_key 존재 여부 (생성 시 고유성 보장용). */
    fun existsByDeviceKey(deviceKey: String): Boolean

    /** 동일 claim_code 존재 여부 (생성 시 고유성 보장용). */
    fun existsByClaimCode(claimCode: String): Boolean
}
