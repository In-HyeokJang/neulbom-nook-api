package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.util.UUID

/**
 * InternalMqttAuthController 단위 테스트.
 * EMQX 인증 위임(allow/deny) 및 내부 토큰 검증(401)을 확인합니다.
 */
@ExtendWith(MockitoExtension::class)
class InternalMqttAuthControllerTest {

    @Mock private lateinit var deviceRepository: DeviceRepository

    private lateinit var controller: InternalMqttAuthController

    @BeforeEach
    fun setUp() {
        controller = InternalMqttAuthController(deviceRepository, "secret-token")
    }

    /** val id 필드에 reflection으로 UUID를 주입한다(ProvisioningServiceTest.injectId와 동일). */
    private fun <T : Any> injectId(clazz: Class<T>, target: T, id: UUID) {
        val field = clazz.getDeclaredField("id")
        field.isAccessible = true
        field.set(target, id)
    }

    @Test
    fun `auth allows when active device found and username matches device id`() {
        // given
        val device = Device(user = null, name = "t", deviceKey = "key123")
        val id = UUID.randomUUID()
        injectId(Device::class.java, device, id)
        `when`(deviceRepository.findByDeviceKey("key123")).thenReturn(device)

        // when
        val res = controller.auth("secret-token", MqttAuthRequest("c", id.toString(), "key123"))

        // then
        assertEquals("allow", res.result)
    }

    @Test
    fun `auth denies when device key unknown`() {
        // given
        `when`(deviceRepository.findByDeviceKey(anyString())).thenReturn(null)

        // when
        val res = controller.auth("secret-token", MqttAuthRequest("c", UUID.randomUUID().toString(), "no-such-key"))

        // then
        assertEquals("deny", res.result)
    }

    @Test
    fun `auth denies when username does not match device id`() {
        // given — 활성 기기는 찾았지만 username이 다른 UUID(device.id 불일치)
        val device = Device(user = null, name = "t", deviceKey = "key123")
        val id = UUID.randomUUID()
        injectId(Device::class.java, device, id)
        `when`(deviceRepository.findByDeviceKey("key123")).thenReturn(device)

        // when
        val res = controller.auth("secret-token", MqttAuthRequest("c", UUID.randomUUID().toString(), "key123"))

        // then
        assertEquals("deny", res.result)
    }

    @Test
    fun `auth denies when device inactive`() {
        // given
        val device = Device(user = null, name = "t", deviceKey = "key123")
        val id = UUID.randomUUID()
        injectId(Device::class.java, device, id)
        device.isActive = false
        `when`(deviceRepository.findByDeviceKey("key123")).thenReturn(device)

        // when
        val res = controller.auth("secret-token", MqttAuthRequest("c", id.toString(), "key123"))

        // then
        assertEquals("deny", res.result)
    }

    @Test
    fun `auth throws 401 when internal token mismatches`() {
        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            controller.auth("wrong", MqttAuthRequest("c", "any", "key123"))
        }
        assertEquals("INTERNAL_TOKEN_MISMATCH", ex.errorCode)
    }
}
