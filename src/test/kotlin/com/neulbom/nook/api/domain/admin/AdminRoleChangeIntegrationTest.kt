package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

class AdminRoleChangeIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var auditRepo: AdminAuditLogRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `관리자가 USER를 ADMIN으로 승격하면 role이 바뀌고 감사 로그가 남는다`() {
        val admin = userRepository.save(User(email = "role-admin@nook.com", passwordHash = "x", nickname = "롤관리자", role = "ADMIN"))
        val target = userRepository.save(User(email = "role-target@nook.com", passwordHash = "x", nickname = "롤대상", role = "USER"))
        val adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            patch("/api/v1/admin/users/${target.id}/role").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"role":"ADMIN"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.role").value("ADMIN"))

        assertEquals("ADMIN", userRepository.findById(target.id!!).get().role)
        val logged = auditRepo.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100)).content
            .any { it.targetId == target.id && it.action == AuditAction.USER_ROLE_CHANGE }
        assertEquals(true, logged)
    }
}
