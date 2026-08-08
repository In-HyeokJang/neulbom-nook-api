package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 소식이 끊긴 기기를 OFFLINE 으로 내리는 쿼리 검증 (API-8).
 *
 * 스캐너 빈 자체는 `mqtt.enabled=true` 일 때만 등록되고 테스트 프로파일은 MQTT 가 꺼져 있어
 * 뜨지 않는다. 그래서 여기서는 스캐너가 호출하는 쿼리를 직접 검증한다 — 판정 규칙이
 * 들어 있는 곳이 그 쿼리이기 때문이다.
 */
@Transactional
class DeviceOfflineScanIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var deviceRepository: DeviceRepository
    @Autowired private lateinit var userRepository: UserRepository

    private fun owner() = userRepository.save(
        User(email = "offline-scan@nook.com", passwordHash = "x", nickname = "스캔"),
    )

    private fun device(
        owner: User,
        name: String,
        status: DeviceStatus,
        lastSeenAt: OffsetDateTime?,
        isActive: Boolean = true,
    ) = deviceRepository.save(
        Device(
            user = owner,
            name = name,
            deviceKey = UUID.randomUUID().toString().replace("-", ""),
            status = status.name,
            lastSeenAt = lastSeenAt,
            isActive = isActive,
        ),
    )

    @Test
    fun `임계값을 넘긴 ONLINE 기기만 OFFLINE 으로 내려간다`() {
        val user = owner()
        val now = OffsetDateTime.now()

        val stale = device(user, "끊긴기기", DeviceStatus.ONLINE, now.minusMinutes(10))
        val fresh = device(user, "살아있는기기", DeviceStatus.ONLINE, now.minusSeconds(20))
        val alreadyOffline = device(user, "이미오프라인", DeviceStatus.OFFLINE, now.minusHours(5))
        // 삭제된 기기는 화면에 뜨지 않으므로 건드릴 이유가 없다
        val deleted = device(user, "삭제된기기", DeviceStatus.ONLINE, now.minusHours(5), isActive = false)

        val changed = deviceRepository.markStaleDevicesOffline(now.minusMinutes(3))

        assertEquals(1, changed)
        assertEquals(DeviceStatus.OFFLINE.name, deviceRepository.findById(stale.id!!).get().status)
        assertEquals(DeviceStatus.ONLINE.name, deviceRepository.findById(fresh.id!!).get().status)
        assertEquals(DeviceStatus.OFFLINE.name, deviceRepository.findById(alreadyOffline.id!!).get().status)
        assertEquals(DeviceStatus.ONLINE.name, deviceRepository.findById(deleted.id!!).get().status)
    }

    @Test
    fun `ONLINE 인데 lastSeenAt 이 없는 기기도 내려간다`() {
        // 정상 흐름에서는 나올 수 없는 조합이다. 그대로 두면 영원히 ONLINE 으로 남는다.
        val stuck = device(owner(), "고착기기", DeviceStatus.ONLINE, null)

        val changed = deviceRepository.markStaleDevicesOffline(OffsetDateTime.now().minusMinutes(3))

        assertEquals(1, changed)
        assertEquals(DeviceStatus.OFFLINE.name, deviceRepository.findById(stuck.id!!).get().status)
    }
}
