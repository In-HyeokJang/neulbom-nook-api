package com.neulbom.nook.api.domain.device

import com.neulbom.nook.api.support.AbstractIntegrationTest
import com.neulbom.nook.api.support.ScenarioIsolation
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext


/**
 * Device API 통합 테스트.
 *
 * 순서:
 * 1. 회원가입 후 accessToken 확보
 * 2. 기기 등록 (POST /api/v1/devices) — 201
 * 3. 기기 목록 조회 (GET /api/v1/devices) — 200, 1개
 * 4. 기기 단건 조회 (GET /api/v1/devices/{id}) — 200
 * 5. 인증 없이 기기 등록 — 401
 * 6. 빈 이름으로 기기 등록 — 400
 * 7. 존재하지 않는 기기 조회 — 404
 */
@ScenarioIsolation
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DeviceControllerIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc

    private var accessToken: String = ""
    private var registeredDeviceId: String = ""

    @BeforeEach
    fun setUpMockMvc() {
        // springSecurity() 적용 — JWT 필터와 권한 검사가 실제로 동작
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    @Order(1)
    fun `signup and capture access token`() {
        val result = mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"device-test@nook.com","password":"password1"}"""),
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.success").value(true))
            .andReturn()

        accessToken = extractField(result.response.contentAsString, "accessToken")
    }

    @Test
    @Order(2)
    fun `register device returns 201 with device_key`() {
        val result = mockMvc.perform(
            post("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"베란다 기기"}"""),
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.name").value("베란다 기기"))
            .andExpect(jsonPath("$.data.deviceKey").isNotEmpty)
            .andExpect(jsonPath("$.data.status").value("OFFLINE"))
            .andReturn()

        registeredDeviceId = extractField(result.response.contentAsString, "id")
    }

    @Test
    @Order(3)
    fun `list devices returns 200 with one device`() {
        mockMvc.perform(
            get("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data").isArray)
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].name").value("베란다 기기"))
            // 목록에도 device_key 는 실리지 않는다 — API-4
            .andExpect(jsonPath("$.data[0].deviceKey").doesNotExist())
    }

    @Test
    @Order(4)
    fun `get device by id returns 200`() {
        mockMvc.perform(
            get("/api/v1/devices/$registeredDeviceId")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.id").value(registeredDeviceId))
            // 조회 응답에는 device_key 가 아예 없어야 한다(마스킹된 값도 안 됨) — API-4
            .andExpect(jsonPath("$.data.deviceKey").doesNotExist())
    }

    @Test
    @Order(5)
    fun `register device without auth returns 401`() {
        mockMvc.perform(
            post("/api/v1/devices")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"무인증 기기"}"""),
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    @Order(6)
    fun `register device with blank name returns 400`() {
        mockMvc.perform(
            post("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":""}"""),
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    @Order(7)
    fun `get non-existent device returns 404`() {
        val randomId = "00000000-0000-0000-0000-000000000000"
        mockMvc.perform(
            get("/api/v1/devices/$randomId")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isNotFound)
    }

    @Test
    @Order(8)
    fun `delete device returns 204 and removes from list`() {
        mockMvc.perform(
            delete("/api/v1/devices/$registeredDeviceId")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isNoContent)

        // 삭제 후 목록에서 사라짐
        mockMvc.perform(
            get("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.length()").value(0))
    }

    @Test
    @Order(9)
    fun `delete already deleted device returns 404`() {
        // Order(8)에서 이미 삭제됨 → 재삭제 시 404
        mockMvc.perform(
            delete("/api/v1/devices/$registeredDeviceId")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isNotFound)
    }

    @Test
    @Order(10)
    fun `send command without mqtt returns 503`() {
        // 테스트 환경은 mqtt.enabled=false → 503 Service Unavailable
        // 먼저 새 기기 등록
        val newDevice = mockMvc.perform(
            post("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"명령 테스트 기기"}"""),
        )
            .andExpect(status().isCreated)
            .andReturn()
        val newDeviceId = extractField(newDevice.response.contentAsString, "id")

        mockMvc.perform(
            post("/api/v1/devices/$newDeviceId/command")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"action":"water","duration":5}"""),
        )
            .andExpect(status().isServiceUnavailable)
            .andExpect(jsonPath("$.error.code").value("MQTT_DISABLED"))
    }

    private fun extractField(json: String, field: String): String {
        val regex = """"$field"\s*:\s*"([^"]+)"""".toRegex()
        return regex.find(json)?.groupValues?.get(1) ?: ""
    }
}
