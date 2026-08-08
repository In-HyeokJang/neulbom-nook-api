package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.auth.AuthService
import com.neulbom.nook.api.domain.auth.PasswordResetTokenRepository
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

class AdminUserDeletePasswordIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var passwordEncoder: PasswordEncoder
    @Autowired private lateinit var resetTokenRepository: PasswordResetTokenRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc
    private lateinit var adminToken: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val admin = userRepository.save(User(email = "del-admin@nook.com", passwordHash = "x", nickname = "삭제관리자", role = "ADMIN"))
        adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")
    }

    @Test
    fun `관리자가 사용자를 소프트 삭제하면 is_deleted=true가 된다`() {
        val target = userRepository.save(User(email = "del-target@nook.com", passwordHash = "x", nickname = "삭제대상", role = "USER"))
        mockMvc.perform(delete("/api/v1/admin/users/${target.id}").header("Authorization", "Bearer $adminToken"))
            .andExpect(status().isNoContent)
        assertEquals(true, userRepository.findById(target.id!!).get().isDeleted)
    }

    @Test
    fun `비밀번호 강제 초기화는 재설정 토큰을 발급하고 기존 비밀번호는 그대로 둔다`() {
        val target = userRepository.save(User(email = "pw-target@nook.com", passwordHash = passwordEncoder.encode("oldpass1")!!, nickname = "비번대상", role = "USER"))
        mockMvc.perform(
            post("/api/v1/admin/users/${target.id}/password-reset").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.email").value("pw-target@nook.com"))
            .andExpect(jsonPath("$.data.expiresInMinutes").value(AuthService.RESET_TOKEN_TTL_MINUTES))
            // 응답에 로그인 수단이 실려서는 안 된다 — 이 방식으로 바꾼 이유 자체다.
            .andExpect(jsonPath("$.data.temporaryPassword").doesNotExist())

        val updated = userRepository.findById(target.id!!).get()
        assertTrue(passwordEncoder.matches("oldpass1", updated.passwordHash), "비밀번호는 본인만 바꿀 수 있어야 한다")
        assertEquals(1, resetTokenRepository.findAll().count { it.user.id == target.id && it.usedAt == null })
    }

    @Test
    fun `삭제된 계정에는 재설정 메일을 보내지 않는다`() {
        val target = userRepository.save(
            User(email = "pw-deleted@nook.com", passwordHash = "x", nickname = "삭제된비번대상", role = "USER", isDeleted = true),
        )
        mockMvc.perform(
            post("/api/v1/admin/users/${target.id}/password-reset").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isConflict)
        assertEquals(0, resetTokenRepository.findAll().count { it.user.id == target.id })
    }
}
