package com.neulbom.nook.api.global.web

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest

/**
 * 실제 클라이언트 IP 판별.
 *
 * 이 값은 두 곳에서 쓰인다 — 레이트리밋의 통 열쇠(API-9)와 관리자 감사 로그(API-12).
 * 둘 다 틀리면 조용히 쓸모없어진다: 제한은 우회되고, 로그에는 프록시 주소만 남는다.
 */
class ClientIpResolverTest {

    private val resolver = ClientIpResolver(trustedProxyCount = 1)

    private fun request(remoteAddr: String, forwardedFor: String? = null) =
        MockHttpServletRequest().apply {
            this.remoteAddr = remoteAddr
            forwardedFor?.let { addHeader("X-Forwarded-For", it) }
        }

    @Test
    fun `헤더가 없으면 소켓 주소를 쓴다`() {
        assertEquals("203.0.113.1", resolver.resolve(request("203.0.113.1")))
    }

    @Test
    fun `프록시 한 홉이면 헤더의 마지막 값이 실제 IP다`() {
        assertEquals(
            "198.51.100.5",
            resolver.resolve(request("127.0.0.1", forwardedFor = "198.51.100.5")),
        )
    }

    @Test
    fun `앞에 위조된 값이 붙어 있어도 프록시가 덧붙인 값을 쓴다`() {
        // 요청자가 "1.2.3.4" 를 적어 보냈고, Caddy 가 그 오른쪽에 실제로 본 주소를 붙였다.
        assertEquals(
            "198.51.100.5",
            resolver.resolve(request("127.0.0.1", forwardedFor = "1.2.3.4, 198.51.100.5")),
        )
    }

    @Test
    fun `홉 수가 신뢰 홉 수보다 적으면 소켓 주소로 떨어진다`() {
        // 신뢰 홉 2개짜리 구성인데 헤더에는 하나뿐 — 프록시를 거치지 않고 직접 들어온
        // 요청일 수 있으므로 위조 가능한 값을 쓰지 않는다.
        val strict = ClientIpResolver(trustedProxyCount = 2)

        assertEquals("10.0.0.9", strict.resolve(request("10.0.0.9", forwardedFor = "1.2.3.4")))
    }

    @Test
    fun `빈 값과 공백은 무시한다`() {
        assertEquals(
            "198.51.100.5",
            resolver.resolve(request("127.0.0.1", forwardedFor = " 1.2.3.4 , , 198.51.100.5 ")),
        )
    }
}
