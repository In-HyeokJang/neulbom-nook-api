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
        controller = InternalMqttAuthController(
            deviceRepository,
            internalToken = "secret-token",
            backendUsername = "nook-api",
            backendPassword = "backend-secret",
        )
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

    // ── 백엔드 자신의 접속 (API-16) ────────────────────────────────────────

    @Test
    fun `auth allows nook-api 자신의 계정`() {
        // 예전에는 이 계정을 EMQX 대시보드에 손으로 등록해야 했다. 그 단계를 빠뜨린 채
        // 익명 접속만 막으면 백엔드 구독이 끊겨 센서 수신이 통째로 멈춘다.
        val res = controller.auth("secret-token", MqttAuthRequest("nook-api-prod", "nook-api", "backend-secret"))

        assertEquals("allow", res.result)
    }

    @Test
    fun `auth denies 백엔드 계정명에 잘못된 비밀번호`() {
        val res = controller.auth("secret-token", MqttAuthRequest("nook-api-prod", "nook-api", "wrong"))

        assertEquals("deny", res.result)
    }

    @Test
    fun `백엔드 계정이 설정되지 않았으면 그 경로는 열리지 않는다`() {
        // 빈 문자열끼리 우연히 맞아떨어져 아무나 통과하는 일이 없어야 한다
        val noBackend = InternalMqttAuthController(
            deviceRepository,
            internalToken = "secret-token",
            backendUsername = "",
            backendPassword = "",
        )
        `when`(deviceRepository.findByDeviceKey("")).thenReturn(null)

        val res = noBackend.auth("secret-token", MqttAuthRequest("c", "", ""))

        assertEquals("deny", res.result)
    }
}
