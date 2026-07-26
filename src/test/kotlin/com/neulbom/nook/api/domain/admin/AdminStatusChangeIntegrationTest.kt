package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.auth.RefreshToken
import com.neulbom.nook.api.domain.auth.RefreshTokenRepository
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.OffsetDateTime

class AdminStatusChangeIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var refreshTokenRepository: RefreshTokenRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `정지하면 is_active=false가 되고 대상의 refresh 토큰이 폐기된다`() {
        val admin = userRepository.save(User(email = "st-admin@nook.com", passwordHash = "x", nickname = "정지관리자", role = "ADMIN"))
        val target = userRepository.save(User(email = "st-target@nook.com", passwordHash = "x", nickname = "정지대상", role = "USER"))
        refreshTokenRepository.save(
            RefreshToken(user = target, token = "tok-${target.id}", expiresAt = OffsetDateTime.now().plusDays(7)),
        )
        val adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            patch("/api/v1/admin/users/${target.id}/status").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"active":false}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.isActive").value(false))

        assertEquals(false, userRepository.findById(target.id!!).get().isActive)
        assertEquals(0, refreshTokenRepository.findAllByUserId(target.id!!).size)
    }
}
