package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 정지(is_active=false)된 계정이 보유한 refresh 토큰으로 재발급을 시도하면 거부되는지 검증한다. */
class RefreshSuspendedIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    private fun field(json: String, name: String): String =
        Regex(""""$name"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.get(1) ?: ""

    @Test
    fun `정지된 계정의 refresh 토큰은 재발급이 거부된다`() {
        val signup = mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"refresh-suspend@nook.com","password":"password1","nickname":"리프레시정지"}"""),
        ).andExpect(status().isOk).andReturn()
        val refreshToken = field(signup.response.contentAsString, "refreshToken")

        val user = userRepository.findByEmailAndIsDeletedFalse("refresh-suspend@nook.com")!!
        user.isActive = false
        userRepository.save(user)

        mockMvc.perform(
            post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("""{"refreshToken":"$refreshToken"}"""),
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.error.code").value("ACCOUNT_SUSPENDED"))
    }
}
