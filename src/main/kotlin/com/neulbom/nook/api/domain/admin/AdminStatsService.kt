package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminStatsResponse
import com.neulbom.nook.api.domain.device.DeviceProvisioningRepository
import com.neulbom.nook.api.domain.device.DeviceRepository
import com.neulbom.nook.api.domain.user.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

/** 관리자 대시보드 통계 집계(조회 전용). */
@Service
@Transactional(readOnly = true)
class AdminStatsService(
    private val userRepository: UserRepository,
    private val deviceRepository: DeviceRepository,
    private val provisioningRepository: DeviceProvisioningRepository,
) {
    fun stats(): AdminStatsResponse {
        val total = userRepository.countByIsDeletedFalse()
        val active = userRepository.countByIsActiveTrueAndIsDeletedFalse()
        val issued = provisioningRepository.count()
        val claimed = provisioningRepository.countByClaimedAtIsNotNull()
        return AdminStatsResponse(
            totalUsers = total,
            activeUsers = active,
            suspendedUsers = total - active,
            activeDevices = deviceRepository.countByIsActiveTrue(),
            provisioningIssued = issued,
            provisioningClaimed = claimed,
            provisioningUnclaimed = issued - claimed,
            recentSignups7d = userRepository.countByCreatedAtAfterAndIsDeletedFalse(OffsetDateTime.now().minusDays(7)),
        )
    }
}
