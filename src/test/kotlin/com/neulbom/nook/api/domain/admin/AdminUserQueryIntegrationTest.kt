package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

class AdminUserQueryIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc
    private lateinit var adminToken: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val admin = userRepository.save(
            User(email = "admin-q@nook.com", passwordHash = "x", nickname = "관리자Q", role = "ADMIN"),
        )
        adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")
        userRepository.save(User(email = "target-q@nook.com", passwordHash = "x", nickname = "검색대상", role = "USER"))
    }

    @Test
    fun `관리자는 사용자 목록을 검색할 수 있다`() {
        mockMvc.perform(
            get("/api/v1/admin/users").param("query", "target-q").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.content[0].email").value("target-q@nook.com"))
            .andExpect(jsonPath("$.data.content[0].isActive").value(true))
    }
}
