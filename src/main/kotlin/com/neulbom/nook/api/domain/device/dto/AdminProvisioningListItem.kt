package com.neulbom.nook.api.domain.device.dto

import java.time.OffsetDateTime
import java.util.UUID

/** 관리자 기기 관리 목록 1행. device_key는 마스킹만(raw 금지). */
data class AdminProvisioningListItem(
    val provisioningId: UUID,
    val deviceId: UUID?,
    val claimCode: String,
    val deviceKeyMasked: String,
    val batchLabel: String?,
    val status: String,
    val ownerEmail: String?,
    val ownerNickname: String?,
    val lastSeenAt: OffsetDateTime?,
    val createdAt: OffsetDateTime,
)

/** device_key 마스킹 — 뒤 4자만 노출(최소 노출). */
fun maskDeviceKeyShort(key: String): String =
    if (key.length <= 4) "****" else "••••" + key.takeLast(4)

/**
 * 상태 파생. claimedAt/deviceActive/deviceStatus로 4상태를 계산한다.
 * @param claimedAt    provisioning.claimed_at (null=미claim)
 * @param deviceActive 연결 device.is_active (device 없으면 null)
 * @param deviceStatus 연결 device.status (device 없으면 null)
 */
fun deriveProvisioningStatus(
    claimedAt: OffsetDateTime?,
    deviceActive: Boolean?,
    deviceStatus: String?,
): String = when {
    claimedAt == null -> "UNCLAIMED"
    deviceActive == false -> "INACTIVE"
    deviceStatus == "ONLINE" -> "ONLINE"
    else -> "WAITING"
}
