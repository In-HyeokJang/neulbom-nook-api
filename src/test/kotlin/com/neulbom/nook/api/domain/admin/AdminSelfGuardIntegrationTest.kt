package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 관리자가 자기 자신을 강등/정지/삭제하지 못하는지 검증한다. */
class AdminSelfGuardIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc
    private lateinit var adminToken: String
    private lateinit var adminId: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val admin = userRepository.save(User(email = "self-admin@nook.com", passwordHash = "x", nickname = "본인관리자", role = "ADMIN"))
        adminId = admin.id!!.toString()
        adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")
    }

    @Test
    fun `본인 role 강등은 409로 막힌다`() {
        mockMvc.perform(
            patch("/api/v1/admin/users/$adminId/role").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"role":"USER"}"""),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }

    @Test
    fun `본인 정지는 409로 막힌다`() {
        mockMvc.perform(
            patch("/api/v1/admin/users/$adminId/status").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"active":false}"""),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }

    @Test
    fun `본인 삭제는 409로 막힌다`() {
        mockMvc.perform(
            delete("/api/v1/admin/users/$adminId").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }
}
