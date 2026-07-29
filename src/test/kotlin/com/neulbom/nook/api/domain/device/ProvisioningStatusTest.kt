package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.device.dto.deriveProvisioningStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime

class ProvisioningStatusTest {
    private val now = OffsetDateTime.parse("2026-07-26T00:00:00Z")

    @Test fun `claimed_at 없으면 UNCLAIMED`() =
        assertEquals("UNCLAIMED", deriveProvisioningStatus(null, null, null))

    @Test fun `claim됐고 device 비활성이면 INACTIVE`() =
        assertEquals("INACTIVE", deriveProvisioningStatus(now, false, "ONLINE"))

    @Test fun `claim됐고 활성 온라인이면 ONLINE`() =
        assertEquals("ONLINE", deriveProvisioningStatus(now, true, "ONLINE"))

    @Test fun `claim됐고 활성 오프라인이면 WAITING`() =
        assertEquals("WAITING", deriveProvisioningStatus(now, true, "OFFLINE"))

    @Test fun `claim됐지만 device 행이 없으면 WAITING`() =
        assertEquals("WAITING", deriveProvisioningStatus(now, null, null))
}
