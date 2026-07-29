package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.admin.AdminAuditService
import com.neulbom.nook.api.domain.admin.AuditAction
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import java.lang.reflect.Field
import java.util.Optional
import java.util.UUID

/**
 * ProvisioningService.reissue 단위 테스트.
 * device_key 재발급 시 provisioning/device 갱신 및 감사 기록을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class ProvisioningReissueTest {

    @Mock private lateinit var provisioningRepository: DeviceProvisioningRepository
    @Mock private lateinit var deviceRepository: DeviceRepository
    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var adminAuditService: AdminAuditService

    private lateinit var service: ProvisioningService

    @BeforeEach
    fun setUp() {
        service = ProvisioningService(provisioningRepository, deviceRepository, userRepository, adminAuditService)
    }

    /** val id 필드에 reflection으로 UUID를 주입한다(JPA save 모킹용). */
    private fun inject(target: Any, field: String, value: Any) {
        val f: Field = target.javaClass.getDeclaredField(field)
        f.isAccessible = true
        f.set(target, value)
    }

    @Test
    fun `재발급하면 device_key가 새 값으로 바뀌고 device도 갱신되고 감사가 남는다`() {
        // given
        val provId = UUID.randomUUID()
        val oldKey = "oldkey0000000000000000000000000000000000"
        val prov = DeviceProvisioning(deviceKey = oldKey, claimCode = "ABCD2345")
        inject(prov, "id", provId)
        val device = Device(user = null, name = "t", deviceKey = oldKey)
        val deviceId = UUID.randomUUID()
        inject(device, "id", deviceId)
        val admin = User(email = "a@a.com", passwordHash = "x", nickname = "adm")
        val adminId = UUID.randomUUID()
        inject(admin, "id", adminId)

        `when`(provisioningRepository.findById(provId)).thenReturn(Optional.of(prov))
        `when`(userRepository.findById(adminId)).thenReturn(Optional.of(admin))
        `when`(deviceRepository.findByDeviceKey(oldKey)).thenReturn(device)
        `when`(deviceRepository.existsByDeviceKeyAndIsActiveTrue(anyString())).thenReturn(false)
        `when`(provisioningRepository.existsByDeviceKey(anyString())).thenReturn(false)

        // when
        val res = service.reissue(adminId, provId, "1.2.3.4")

        // then
        assertNotEquals(oldKey, res.deviceKey)
        assertEquals(res.deviceKey, prov.deviceKey)
        assertEquals(res.deviceKey, device.deviceKey)
        verify(adminAuditService).record(
            adminId,
            "a@a.com",
            AuditAction.DEVICE_KEY_REISSUE,
            "DEVICE",
            deviceId,
            """{"provisioningId":"$provId"}""",
            "1.2.3.4",
        )
    }
}
