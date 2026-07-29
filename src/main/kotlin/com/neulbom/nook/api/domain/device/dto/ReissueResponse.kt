package com.neulbom.nook.api.domain.device.dto

import java.util.UUID

/** device_key 재발급 결과. deviceKey raw는 이 응답에서만 1회 노출된다. */
data class ReissueResponse(
    val deviceId: UUID?,
    val deviceKey: String,
    val claimCode: String,
)
