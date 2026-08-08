package com.neulbom.nook.api.domain.user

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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/**
 * 사용자 프로필 API 통합 테스트.
 */
@ScenarioIsolation
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class UserControllerIntegrationTest : AbstractIntegrationTest() {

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
                .content("""{"email":"profile@nook.com","password":"password1","nickname":"원래닉네임"}"""),
        ).andReturn()
        accessToken = extractField(result.response.contentAsString, "accessToken")
    }

    @Test
    @Order(1)
    fun `getMe returns 200 with user profile`() {
        mockMvc.perform(
            get("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.email").value("profile@nook.com"))
            .andExpect(jsonPath("$.data.nickname").value("원래닉네임"))
            .andExpect(jsonPath("$.data.role").value("USER"))
    }

    @Test
    @Order(2)
    fun `getMe without token returns 401`() {
        mockMvc.perform(get("/api/v1/users/me"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    @Order(3)
    fun `updateMe returns 200 with updated nickname`() {
        mockMvc.perform(
            put("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"nickname":"새닉네임"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.nickname").value("새닉네임"))
    }

    @Test
    @Order(4)
    fun `updateMe with short nickname returns 400`() {
        mockMvc.perform(
            put("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"nickname":"a"}"""),
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
    }

    private fun extractField(json: String, field: String): String {
        val regex = """"$field"\s*:\s*"([^"]+)"""".toRegex()
        return regex.find(json)?.groupValues?.get(1) ?: ""
    }
}
