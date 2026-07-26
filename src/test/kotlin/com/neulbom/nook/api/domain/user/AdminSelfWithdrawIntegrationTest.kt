package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 관리자 계정은 소비자 회원탈퇴(DELETE /users/me)로 스스로를 삭제할 수 없어야 한다. */
class AdminSelfWithdrawIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `관리자는 회원탈퇴로 자기 계정을 삭제할 수 없다`() {
        val admin = userRepository.save(User(email = "withdraw-admin@nook.com", passwordHash = "x", nickname = "탈퇴관리자", role = "ADMIN"))
        val token = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer $token"))
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("ADMIN_CANNOT_WITHDRAW"))
    }
}
