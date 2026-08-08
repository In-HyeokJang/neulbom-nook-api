package com.neulbom.nook.api.global.exception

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

/**
 * 잘못 만들어진 요청이 500 이 아니라 400 을 받는지 확인한다 (API-17).
 *
 * 500 은 "서버가 잘못했다"는 뜻이다. 클라이언트는 재시도하면 될 것처럼 받아들이는데
 * 같은 본문을 다시 보내면 영원히 같은 결과이고, 서버 쪽에서는 남의 잘못이 에러 로그를
 * 채워 진짜 장애를 가린다.
 *
 * 인증이 필요 없는 `/auth/signup` 으로 확인한다 — 본문 파싱은 인증보다 뒤,
 * 컨트롤러 진입 직전에 일어나므로 어느 엔드포인트든 같은 경로를 탄다.
 */
class MalformedRequestIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    private fun postSignup(body: ByteArray) =
        mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body),
        )

    @Test
    fun `깨진 JSON 은 400`() {
        postSignup("""{"email":"a@b.com","password":""".toByteArray())
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
    }

    @Test
    fun `빈 본문은 400`() {
        postSignup(ByteArray(0))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
    }

    @Test
    fun `UTF-8 이 아닌 바이트가 섞인 본문은 400`() {
        // 0xFF 는 UTF-8 에서 나올 수 없는 바이트다. 잘못된 인코딩으로 보낸 한글이 이렇게 온다.
        val broken = byteArrayOf(0x7B, 0x22, 0x65.toByte(), 0xFF.toByte(), 0x22, 0x7D)

        postSignup(broken)
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
    }

    @Test
    fun `타입이 맞지 않는 필드는 400`() {
        // 숫자 자리에 문자열. 지금까지는 Jackson 예외가 그대로 올라가 500 이었다.
        postSignup("""{"email":"a@b.com","password":"password1","nickname":12345678}""".toByteArray())
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `본문 오류 응답에 내부 구조가 새어 나오지 않는다`() {
        // Jackson 예외 메시지에는 클래스 이름과 필드 경로가 담겨 있다. 그대로 내보내면
        // 패키지 구조와 DTO 필드명이 공개된다.
        postSignup("""{"email":}""".toByteArray())
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.error.message").value("요청 형식이 올바르지 않습니다."))
    }
}
