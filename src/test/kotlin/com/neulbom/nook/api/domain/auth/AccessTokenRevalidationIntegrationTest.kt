package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/**
 * 이미 발급된 액세스 토큰이 **매 요청마다** DB 상태로 재검증되는지 확인한다.
 *
 * 정지와 강등은 관리자가 "지금" 하는 조치인데, 토큰만 믿으면 만료될 때까지(운영 기본 30분)
 * 아무 일도 일어나지 않는다. 그 사이 정지된 사용자는 급수 명령을 계속 보낼 수 있었다.
 */
class AccessTokenRevalidationIntegrationTest : AbstractIntegrationTest() {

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

    private fun signupAndGetAccessToken(email: String): String {
        val res = mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"$email","password":"password1","nickname":"재검증"}"""),
        ).andReturn()
        return field(res.response.contentAsString, "accessToken")
    }

    @Test
    fun `정지 직후에는 기존 액세스 토큰으로도 요청이 통하지 않는다`() {
        val email = "revalidate-suspend@nook.com"
        val accessToken = signupAndGetAccessToken(email)

        // 정지 전에는 통한다 — 토큰 자체가 문제라서 막히는 게 아님을 먼저 확인한다
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer $accessToken"))
            .andExpect(status().isOk)

        val user = userRepository.findByEmailAndIsDeletedFalse(email)!!
        user.isActive = false
        userRepository.save(user)

        // 토큰은 아직 만료되지 않았지만 계정이 정지됐으므로 인증이 서지 않는다
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer $accessToken"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `강등 직후에는 기존 토큰의 ADMIN claim 으로 관리자 API를 쓸 수 없다`() {
        val email = "revalidate-demote@nook.com"
        val accessToken = signupAndGetAccessToken(email)

        // 관리자로 올린다. 이 시점의 토큰은 아직 role=USER 로 발급된 것이다.
        val user = userRepository.findByEmailAndIsDeletedFalse(email)!!
        user.role = "ADMIN"
        userRepository.save(user)

        // 권한이 토큰이 아니라 DB에서 오므로, 재로그인 없이도 관리자 API가 열린다
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer $accessToken"))
            .andExpect(status().isOk)

        // 강등도 같은 이유로 즉시 먹힌다
        val demoted = userRepository.findByEmailAndIsDeletedFalse(email)!!
        demoted.role = "USER"
        userRepository.save(demoted)

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer $accessToken"))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `탈퇴한 계정의 토큰은 통하지 않는다`() {
        val email = "revalidate-deleted@nook.com"
        val accessToken = signupAndGetAccessToken(email)

        val user = userRepository.findByEmailAndIsDeletedFalse(email)!!
        user.isDeleted = true
        userRepository.save(user)

        // 401 은 HttpStatusEntryPoint 가 본문 없이 내보낸다 — 상태코드만 본다
        mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer $accessToken"))
            .andExpect(status().isUnauthorized)
    }
}
