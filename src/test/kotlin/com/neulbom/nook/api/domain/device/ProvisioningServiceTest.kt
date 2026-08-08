package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.admin.AdminAuditService
import com.neulbom.nook.api.domain.device.dto.DeviceResponse
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

/**
 * ProvisioningService 단위 테스트.
 * 관리자 배치 발급과 사용자 claim(성공/미존재/중복/사용자없음) 로직을 검증합니다.
 */
@ExtendWith(MockitoExtension::class)
class ProvisioningServiceTest {

    @Mock private lateinit var provisioningRepository: DeviceProvisioningRepository
    @Mock private lateinit var deviceRepository: DeviceRepository
    @Mock private lateinit var userRepository: UserRepository
    @Mock private lateinit var adminAuditService: AdminAuditService

    private lateinit var service: ProvisioningService

    private val userId = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        service = ProvisioningService(provisioningRepository, deviceRepository, userRepository, adminAuditService)
    }

    /** val id 필드에 reflection으로 UUID를 주입한다(JPA save 모킹용). */
    private fun <T : Any> injectId(clazz: Class<T>, target: T, id: UUID) {
        val field = clazz.getDeclaredField("id")
        field.isAccessible = true
        field.set(target, id)
    }

    // ── 관리자 배치 발급 ──────────────────────────────────────────────────

    @Test
    fun `createBatch generates requested count with unique key and formatted code`() {
        // given
        `when`(provisioningRepository.existsByDeviceKey(anyString())).thenReturn(false)
        `when`(provisioningRepository.existsByClaimCode(anyString())).thenReturn(false)
        `when`(deviceRepository.existsByDeviceKeyAndIsActiveTrue(anyString())).thenReturn(false)
        `when`(deviceRepository.save(org.mockito.ArgumentMatchers.any(Device::class.java)))
            .thenAnswer { inv ->
                val d = inv.arguments[0] as Device
                injectId(Device::class.java, d, UUID.randomUUID())
                d
            }
        `when`(provisioningRepository.save(org.mockito.ArgumentMatchers.any(DeviceProvisioning::class.java)))
            .thenAnswer { inv ->
                val p = inv.arguments[0] as DeviceProvisioning
                injectId(DeviceProvisioning::class.java, p, UUID.randomUUID())
                p
            }

        // when
        val result = service.createBatch(3, "batch-A")

        // then
        assertEquals(3, result.size)
        result.forEach {
            assertNotNull(it.deviceId) // Device id는 null이 아님
            assertEquals(32, it.deviceKey.length) // UUID 하이픈 제거 = 32자
            assertTrue(Regex("^[A-Z0-9]{4}-[A-Z0-9]{4}$").matches(it.claimCode)) { "코드 포맷 불일치: ${it.claimCode}" }
        }
    }

    // ── 사용자 claim ─────────────────────────────────────────────────────

    @Test
    fun `claim throws 404 when code unknown`() {
        // given — 정규화 후 조회했을 때 없음
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(null)

        // when & then — 하이픈/소문자 입력도 정규화되어 조회된다
        val ex = assertThrows(BusinessException::class.java) {
            service.claim(userId, "abcd-2345", null)
        }
        assertEquals("CLAIM_CODE_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `claim throws 409 when code already used`() {
        // given
        val prov = DeviceProvisioning(
            deviceKey = "k".repeat(32),
            claimCode = "ABCD2345",
            claimedAt = OffsetDateTime.now(),
        )
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(prov)

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            service.claim(userId, "ABCD-2345", null)
        }
        assertEquals("CLAIM_CODE_ALREADY_USED", ex.errorCode)
    }

    @Test
    fun `claim throws 404 when user not found`() {
        // given
        val prov = DeviceProvisioning(deviceKey = "k".repeat(32), claimCode = "ABCD2345")
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(prov)
        `when`(userRepository.findById(userId)).thenReturn(Optional.empty())

        // when & then
        val ex = assertThrows(BusinessException::class.java) {
            service.claim(userId, "ABCD2345", null)
        }
        assertEquals("USER_NOT_FOUND", ex.errorCode)
    }

    @Test
    fun `claim attaches owner to pre-created device, marks provisioning, and masks device_key`() {
        // given — A2: 배치 발급 시 이미 만들어진 미claim(user=null) Device가 device_key로 조회된다
        val rawKey = "abcdef0123456789abcdef0123456789" // 32자
        val prov = DeviceProvisioning(deviceKey = rawKey, claimCode = "ABCD2345")
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(prov)
        `when`(userRepository.findById(userId))
            .thenReturn(Optional.of(User(email = "u@test.com", passwordHash = "hash", nickname = "n")))
        val preCreatedDevice = Device(user = null, name = "새 화분", deviceKey = rawKey)
        injectId(Device::class.java, preCreatedDevice, UUID.randomUUID())
        `when`(deviceRepository.findByDeviceKey(rawKey)).thenReturn(preCreatedDevice)

        // when
        val res = service.claim(userId, "abcd-2345", "거실 몬스테라")

        // then
        assertEquals("거실 몬스테라", res.name)
        assertNotNull(preCreatedDevice.user) // 새로 만들지 않고 기존 Device에 주인만 붙었다
        assertNotNull(prov.claimedAt)
        assertNotNull(prov.claimedDeviceId)
        // 사용자에게 device_key 를 아예 넘기지 않는다 — DeviceResponse 에 그 필드가 없다(API-4).
        // 마스킹된 값도 실어 보내지 않으므로, raw 유출 여부를 여기서 확인할 대상 자체가 사라졌다.
        assertFalse(
            DeviceResponse::class.java.declaredFields.any { it.name == "deviceKey" },
            "조회 DTO에 deviceKey 필드가 다시 생겼습니다. 목록/단건 응답으로 인증키가 새어 나갑니다.",
        )
    }

    @Test
    fun `claim 은 잠금 조회로 코드를 읽는다 — 잠금 없는 조회를 쓰면 동시 등록이 둘 다 통과한다`() {
        // 이 테스트가 지키는 것은 "어떤 메서드를 부르는가" 하나다. 평소라면 구현 세부지만,
        // 여기서는 잠금 여부가 곧 정확성이고 그 차이가 단위 테스트로는 달리 드러나지 않는다
        // (모킹된 리포지토리는 두 메서드가 똑같이 동작한다).
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(null)

        assertThrows(BusinessException::class.java) { service.claim(userId, "abcd-2345", null) }

        org.mockito.Mockito.verify(provisioningRepository).findByClaimCodeForUpdate("ABCD2345")
        org.mockito.Mockito.verify(provisioningRepository, org.mockito.Mockito.never())
            .findByClaimCode(anyString())
    }

    @Test
    fun `claim uses default name when name blank`() {
        // given — 선생성 Device의 기본 이름("새 화분")이 그대로 유지된다
        val deviceKey = "abcdef0123456789abcdef0123456789"
        val prov = DeviceProvisioning(deviceKey = deviceKey, claimCode = "ABCD2345")
        `when`(provisioningRepository.findByClaimCodeForUpdate("ABCD2345")).thenReturn(prov)
        `when`(userRepository.findById(userId))
            .thenReturn(Optional.of(User(email = "u@test.com", passwordHash = "hash", nickname = "n")))
        val preCreatedDevice = Device(user = null, name = "새 화분", deviceKey = deviceKey)
        injectId(Device::class.java, preCreatedDevice, UUID.randomUUID())
        `when`(deviceRepository.findByDeviceKey(deviceKey)).thenReturn(preCreatedDevice)

        // when
        val res = service.claim(userId, "ABCD2345", "   ")

        // then — 공백 이름 입력은 무시되고 선생성 시의 기본값이 유지된다
        assertEquals("새 화분", res.name)
    }
}
