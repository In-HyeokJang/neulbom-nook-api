package com.neulbom.nook.api.global.config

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

/**
 * RoleHierarchy가 실제 보안 필터 체인에 적용돼 ADMIN이 USER 전용 API를 통과하는지 검증한다.
 * RoleHierarchy 빈이 없으면 이 테스트는 403으로 실패한다(=수정 대상 버그).
 */
class RoleHierarchyIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwtTokenProvider: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    fun `ADMIN 토큰은 USER 전용 엔드포인트(users me)를 통과한다`() {
        val admin = userRepository.save(
            User(
                email = "admin-hierarchy@nook.com",
                passwordHash = "irrelevant-not-used-in-this-path",
                nickname = "관리자검증",
                role = "ADMIN",
            ),
        )
        val adminToken = jwtTokenProvider.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            get("/api/v1/users/me").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.role").value("ADMIN"))
    }
}
