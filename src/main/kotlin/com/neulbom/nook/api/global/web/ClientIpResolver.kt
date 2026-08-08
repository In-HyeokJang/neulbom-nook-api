package com.neulbom.nook.api.global.web

import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * 요청의 실제 클라이언트 IP를 구한다.
 *
 * ## 왜 `remoteAddr` 만으로는 안 되는가
 *
 * 서비스는 Caddy 뒤에 있다. 그래서 `request.remoteAddr` 은 언제나 프록시 주소다.
 * 감사 로그에 그 값을 넣으면 모든 관리자 작업이 같은 IP에서 일어난 것으로 남는다 —
 * "누가 어디서 했는가"를 남기려고 만든 로그가 아무것도 알려주지 않게 된다.
 *
 * ## 왜 `X-Forwarded-For` 를 그대로 쓰면 안 되는가
 *
 * 이 헤더는 요청자가 마음대로 채워 보낼 수 있다. 맨 앞 값은 곧 "요청자가 적어 넣은 값"이라
 * 신뢰할 수 없다. 프록시는 헤더 **오른쪽에** 자기가 실제로 본 주소를 덧붙이므로,
 * 신뢰할 수 있는 홉 수만큼 오른쪽에서 센 값이 진짜다.
 *
 * 요청자가 `1.2.3.4` 를 위조해도 Caddy 를 지나면 `1.2.3.4, <진짜IP>` 가 되고 뒤엣것을 본다.
 *
 * [trustedProxyCount] 가 실제 구성보다 크면 위조된 값을 실제 IP로 오인한다.
 * 프록시를 늘리면 이 값도 같이 늘려야 한다.
 */
@Component
class ClientIpResolver(
    @Value("\${rate-limit.trusted-proxy-count:1}") private val trustedProxyCount: Int,
) {

    /**
     * @return 실제 클라이언트 IP. 헤더가 없거나 홉 수가 모자라면 위조 불가능한 소켓 주소.
     */
    fun resolve(request: HttpServletRequest): String {
        val header = request.getHeader(FORWARDED_FOR_HEADER) ?: return request.remoteAddr
        val hops = header.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val index = hops.size - trustedProxyCount
        return if (index in hops.indices) hops[index] else request.remoteAddr
    }

    private companion object {
        private const val FORWARDED_FOR_HEADER = "X-Forwarded-For"
    }
}
