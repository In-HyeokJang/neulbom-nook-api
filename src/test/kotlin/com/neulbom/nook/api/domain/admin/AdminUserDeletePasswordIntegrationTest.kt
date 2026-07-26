package com.neulbom.nook.api.domain.admin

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
    fun `비밀번호 강제 초기화는 임시 비번을 반환하고 해시가 바뀐다`() {
        val target = userRepository.save(User(email = "pw-target@nook.com", passwordHash = passwordEncoder.encode("oldpass1")!!, nickname = "비번대상", role = "USER"))
        val res = mockMvc.perform(
            post("/api/v1/admin/users/${target.id}/password-reset").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.temporaryPassword").exists())
            .andReturn()
        val temp = Regex(""""temporaryPassword"\s*:\s*"([^"]+)"""").find(res.response.contentAsString)!!.groupValues[1]
        val updated = userRepository.findById(target.id!!).get()
        assertTrue(passwordEncoder.matches(temp, updated.passwordHash))
    }
}
