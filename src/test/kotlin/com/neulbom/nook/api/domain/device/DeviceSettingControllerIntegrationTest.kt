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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/**
 * DeviceSetting API 통합 테스트.
 *
 * 순서:
 * 1. 회원가입 + 기기 등록
 * 2. 설정 조회 시 404 (설정 없음)
 * 3. 설정 저장 (PUT) — 201 → 200
 * 4. 설정 조회 성공
 * 5. 설정 수정 (PUT — upsert)
 * 6. isActive=false 로 스케줄 비활성화
 * 7. 유효성 오류 (waterIntervalMin = 0)
 */
@ScenarioIsolation
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class DeviceSettingControllerIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc

    private var accessToken: String = ""
    private var deviceId: String = ""

    @BeforeEach
    fun setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    @Order(1)
    fun `setup - signup and register device`() {
        // 회원가입
        val signupResult = mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"setting-test@nook.com","password":"password1"}"""),
        )
            .andExpect(status().isCreated)
            .andReturn()

        accessToken = extractField(signupResult.response.contentAsString, "accessToken")

        // 기기 등록
        val deviceResult = mockMvc.perform(
            post("/api/v1/devices")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"설정 테스트 기기"}"""),
        )
            .andExpect(status().isCreated)
            .andReturn()

        deviceId = extractField(deviceResult.response.contentAsString, "id")
    }

    @Test
    @Order(2)
    fun `get settings returns 404 when no setting exists`() {
        mockMvc.perform(
            get("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.error.code").value("SETTING_NOT_FOUND"))
    }

    @Test
    @Order(3)
    fun `put settings creates new setting and returns 200`() {
        mockMvc.perform(
            put("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "cropType": "상추",
                      "waterIntervalMin": 60,
                      "waterDurationSec": 5,
                      "isActive": true
                    }
                    """.trimIndent(),
                ),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.cropType").value("상추"))
            .andExpect(jsonPath("$.data.waterIntervalMin").value(60))
            .andExpect(jsonPath("$.data.waterDurationSec").value(5))
            .andExpect(jsonPath("$.data.isActive").value(true))
    }

    @Test
    @Order(4)
    fun `get settings returns 200 after setting saved`() {
        mockMvc.perform(
            get("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.cropType").value("상추"))
            .andExpect(jsonPath("$.data.waterIntervalMin").value(60))
    }

    @Test
    @Order(5)
    fun `put settings updates existing setting`() {
        mockMvc.perform(
            put("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "cropType": "토마토",
                      "waterIntervalMin": 120,
                      "waterDurationSec": 10,
                      "isActive": true
                    }
                    """.trimIndent(),
                ),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.cropType").value("토마토"))
            .andExpect(jsonPath("$.data.waterIntervalMin").value(120))
    }

    @Test
    @Order(6)
    fun `put settings with isActive false disables scheduler`() {
        mockMvc.perform(
            put("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "cropType": "바질",
                      "waterIntervalMin": 30,
                      "waterDurationSec": 3,
                      "isActive": false
                    }
                    """.trimIndent(),
                ),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.isActive").value(false))
    }

    @Test
    @Order(7)
    fun `put settings with invalid waterIntervalMin returns 400`() {
        mockMvc.perform(
            put("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "cropType": "상추",
                      "waterIntervalMin": 0,
                      "waterDurationSec": 5
                    }
                    """.trimIndent(),
                ),
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
    }

    @Test
    @Order(8)
    fun `get settings for another user device returns 404`() {
        // 다른 사용자 가입
        val otherSignup = mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"other-setting@nook.com","password":"password1"}"""),
        ).andReturn()
        val otherToken = extractField(otherSignup.response.contentAsString, "accessToken")

        // 다른 사용자로 원래 기기의 설정 조회 → 404
        mockMvc.perform(
            get("/api/v1/devices/$deviceId/settings")
                .header("Authorization", "Bearer $otherToken"),
        )
            .andExpect(status().isNotFound)
    }

    private fun extractField(json: String, field: String): String {
        val regex = """"$field"\s*:\s*"([^"]+)"""".toRegex()
        return regex.find(json)?.groupValues?.get(1) ?: ""
    }
}
