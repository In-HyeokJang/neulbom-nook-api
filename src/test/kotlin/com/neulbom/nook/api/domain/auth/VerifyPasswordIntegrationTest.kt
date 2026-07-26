package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 재인증 엔드포인트: 올바른 비밀번호면 200, 틀리면 401. */
class VerifyPasswordIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc
    private var token: String = ""

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val res = mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"verify@nook.com","password":"password1","nickname":"재인증"}"""),
        ).andReturn()
        token = Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(res.response.contentAsString)?.groupValues?.get(1) ?: ""
    }

    @Test
    fun `올바른 비밀번호면 200`() {
        mockMvc.perform(
            post("/api/v1/auth/verify-password").header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON).content("""{"password":"password1"}"""),
        ).andExpect(status().isOk)
    }

    @Test
    fun `틀린 비밀번호면 401`() {
        mockMvc.perform(
            post("/api/v1/auth/verify-password").header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON).content("""{"password":"wrongpass"}"""),
        ).andExpect(status().isUnauthorized)
    }
}
