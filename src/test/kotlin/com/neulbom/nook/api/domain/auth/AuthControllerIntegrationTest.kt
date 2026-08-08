package com.neulbom.nook.api.domain.auth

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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@ScenarioIsolation
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class AuthControllerIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc

    private var savedRefreshToken: String = ""
    private var savedAccessToken: String = ""

    @BeforeEach
    fun setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    @Order(1)
    fun `signup returns 201 with tokens`() {
        val result = mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email = "test@nook.com")),
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty)
            .andExpect(jsonPath("$.data.refreshToken").isNotEmpty)
            .andReturn()

        savedRefreshToken = extractField(result.response.contentAsString, "refreshToken")
        savedAccessToken = extractField(result.response.contentAsString, "accessToken")
    }

    @Test
    @Order(2)
    fun `signup with duplicate email returns 400`() {
        mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email = "test@nook.com")),
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("EMAIL_DUPLICATE"))
    }

    @Test
    @Order(3)
    fun `login with correct credentials returns 200 with tokens`() {
        mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"test@nook.com","password":"password1"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty)
    }

    @Test
    @Order(4)
    fun `login with wrong password returns 401`() {
        mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"test@nook.com","password":"wrongpassword"}"""),
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
    }

    @Test
    @Order(5)
    fun `refresh with valid token returns 200 with new tokens`() {
        mockMvc.perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"refreshToken":"$savedRefreshToken"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty)
    }

    @Test
    @Order(6)
    fun `signup with short password returns 400`() {
        mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email = "short@nook.com", password = "123")),
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    @Order(8)
    fun `signup with korean email returns 400`() {
        mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email = "한글@nook.com")),
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    @Order(9)
    fun `signup without required consent returns 400`() {
        mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(signupJson(email = "noconsent@nook.com", agreeTerms = false)),
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    @Order(10)
    fun `check-email reports availability without auth`() {
        mockMvc.perform(get("/api/v1/auth/check-email").param("email", "test@nook.com"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.available").value(false))

        mockMvc.perform(get("/api/v1/auth/check-email").param("email", "brandnew@nook.com"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.available").value(true))
    }

    @Test
    @Order(11)
    fun `find-email returns masked address for matching name and phone`() {
        mockMvc.perform(
            post("/api/v1/auth/find-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"name":"홍길동","phone":"01012345678"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.emails[0]").value("te**@nook.com"))
    }

    @Test
    @Order(12)
    fun `password reset-request returns 204 even for unknown email`() {
        // 계정 존재 여부를 노출하지 않아야 하므로 미가입 이메일도 동일하게 성공한다.
        mockMvc.perform(
            post("/api/v1/auth/password/reset-request")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"nobody@nook.com"}"""),
        )
            .andExpect(status().isNoContent)
    }

    /**
     * 회원가입 요청 JSON 헬퍼. 필수 필드가 늘어나 테스트마다 반복되므로 한 곳에서 만든다.
     */
    private fun signupJson(
        email: String,
        password: String = "password1",
        nickname: String? = null,
        name: String = "홍길동",
        phone: String = "01012345678",
        agreeTerms: Boolean = true,
        agreePrivacy: Boolean = true,
    ): String {
        val nicknameField = nickname?.let { """"nickname":"$it",""" } ?: ""
        return """
            {"email":"$email","password":"$password",$nicknameField
             "name":"$name","phone":"$phone",
             "agreeTerms":$agreeTerms,"agreePrivacy":$agreePrivacy,"agreeMarketing":false}
        """.trimIndent()
    }

    @Test
    @Order(7)
    fun `logout with valid token returns 204`() {
        mockMvc.perform(
            delete("/api/v1/auth/logout")
                .header("Authorization", "Bearer $savedAccessToken"),
        )
            .andExpect(status().isNoContent)
    }

    @Test
    @Order(8)
    fun `logout without token returns 401`() {
        mockMvc.perform(delete("/api/v1/auth/logout"))
            .andExpect(status().isUnauthorized)
    }

    private fun extractField(json: String, field: String): String {
        val regex = """"$field"\s*:\s*"([^"]+)"""".toRegex()
        return regex.find(json)?.groupValues?.get(1) ?: ""
    }
}
