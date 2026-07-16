package com.neulbom.nook.api.global.filter

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * 모든 요청에 추적 ID(traceId)를 부여하고 요청 처리 결과를 한 줄 로그로 남기는 필터.
 *
 * - 프록시/클라이언트가 보낸 `X-Trace-Id`(또는 `X-Request-Id`)가 있으면 재사용하고, 없으면 새로 생성한다.
 * - traceId 를 SLF4J MDC 와 응답 헤더(`X-Trace-Id`)에 함께 실어, 서버 로그와 클라이언트가 같은 ID 로 이슈를 대조할 수 있게 한다.
 * - 요청 완료 시 `method uri -> status (elapsedMs)` 를 남긴다. actuator 헬스 폴링은 로그 소음이 커서 제외한다.
 *
 * 실사용자 베타에서 "사용자가 겪은 오류"를 서버 로그에서 즉시 추적하기 위한 관측성 기반이다.
 * 필터 체인에서 가장 먼저 실행되어(HIGHEST_PRECEDENCE) 이후 모든 필터/핸들러 로그에 traceId 가 붙는다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class TraceIdFilter : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val traceId = resolveTraceId(request)
        MDC.put(MDC_KEY, traceId)
        response.setHeader(TRACE_HEADER, traceId)
        val start = System.currentTimeMillis()
        try {
            chain.doFilter(request, response)
        } finally {
            if (!isActuator(request)) {
                val elapsed = System.currentTimeMillis() - start
                log.info("{} {} -> {} ({}ms)", request.method, request.requestURI, response.status, elapsed)
            }
            MDC.remove(MDC_KEY)
        }
    }

    /**
     * 요청 헤더에 전달된 추적 ID 를 재사용하거나 없으면 8자리 UUID 로 새로 생성한다.
     *
     * @param request HTTP 요청
     * @return 추적 ID
     */
    private fun resolveTraceId(request: HttpServletRequest): String =
        request.getHeader(TRACE_HEADER)?.takeIf { it.isNotBlank() }
            ?: request.getHeader(REQUEST_ID_HEADER)?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().take(8)

    /**
     * actuator 헬스체크 요청 여부 — 완료 로그를 남기지 않기 위해 사용한다.
     *
     * @param request HTTP 요청
     * @return actuator 경로 여부
     */
    private fun isActuator(request: HttpServletRequest): Boolean =
        request.requestURI.startsWith("/actuator")

    companion object {
        const val MDC_KEY = "traceId"
        const val TRACE_HEADER = "X-Trace-Id"
        const val REQUEST_ID_HEADER = "X-Request-Id"
    }
}
