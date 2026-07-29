package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.AdminProvisioningListItem
import com.neulbom.nook.api.domain.device.dto.deriveProvisioningStatus
import com.neulbom.nook.api.domain.device.dto.maskDeviceKeyShort
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** 관리자 기기 관리 목록 조회. 상태는 서버에서 파생하고 device_key는 마스킹한다. */
@Service
@Transactional(readOnly = true)
class ProvisioningQueryService(
    private val provisioningRepository: DeviceProvisioningRepository,
) {
    fun list(query: String?, status: String?, pageable: Pageable): Page<AdminProvisioningListItem> =
        provisioningRepository.searchForAdmin(query?.takeIf { it.isNotBlank() }, status?.takeIf { it.isNotBlank() }, pageable)
            .map { r ->
                AdminProvisioningListItem(
                    provisioningId = r.provisioningId,
                    deviceId = r.deviceId,
                    claimCode = r.claimCode,
                    deviceKeyMasked = maskDeviceKeyShort(r.deviceKey),
                    batchLabel = r.batchLabel,
                    status = deriveProvisioningStatus(r.claimedAt, r.deviceActive, r.deviceStatus),
                    ownerEmail = r.ownerEmail,
                    ownerNickname = r.ownerNickname,
                    lastSeenAt = r.lastSeenAt,
                    createdAt = r.createdAt,
                )
            }
}
