package com.neulbom.nook.api.domain.subscription

import com.neulbom.nook.api.support.AbstractIntegrationTest
import com.neulbom.nook.api.support.ScenarioIsolation
import org.junit.jupiter.api.BeforeAll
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/**
 * 구독 정보 API 통합 테스트.
 * 구독 이력 없는 신규 사용자에게 FREE 플랜이 응답되는지 확인합니다.
 */
@ScenarioIsolation
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SubscriptionControllerIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc
    private var accessToken: String = ""

    @BeforeEach
    fun setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @BeforeAll
    fun signupAndLogin() {
        val mvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
        val result = mvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"sub@nook.com","password":"password1"}"""),
        ).andReturn()
        accessToken = extractField(result.response.contentAsString, "accessToken")
    }

    @Test
    @Order(1)
    fun `getMySubscription returns FREE plan for new user`() {
        mockMvc.perform(
            get("/api/v1/subscriptions/me")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.planType").value("FREE"))
            .andExpect(jsonPath("$.data.status").value("ACTIVE"))
            // 구독 이력 없으면 startedAt/expiredAt은 null
            .andExpect(jsonPath("$.data.startedAt").value(null as String?))
            .andExpect(jsonPath("$.data.expiredAt").value(null as String?))
    }

    @Test
    @Order(2)
    fun `getMySubscription without token returns 401`() {
        mockMvc.perform(get("/api/v1/subscriptions/me"))
            .andExpect(status().isUnauthorized)
    }

    private fun extractField(json: String, field: String): String {
        val regex = """"$field"\s*:\s*"([^"]+)"""".toRegex()
        return regex.find(json)?.groupValues?.get(1) ?: ""
    }
}
