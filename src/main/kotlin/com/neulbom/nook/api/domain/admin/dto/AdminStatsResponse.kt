package com.neulbom.nook.api.domain.admin.dto

data class AdminStatsResponse(
    val totalUsers: Long,
    val activeUsers: Long,
    val suspendedUsers: Long,
    val activeDevices: Long,
    val provisioningIssued: Long,
    val provisioningClaimed: Long,
    val provisioningUnclaimed: Long,
    val recentSignups7d: Long,
)
