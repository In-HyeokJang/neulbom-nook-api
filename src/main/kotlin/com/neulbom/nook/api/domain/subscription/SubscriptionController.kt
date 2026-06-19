package com.neulbom.nook.api.domain.subscription

import com.neulbom.nook.api.domain.subscription.dto.SubscriptionResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * 구독/요금제 조회 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "Subscription", description = "구독 / 요금제 조회")
@RestController
@RequestMapping("/api/v1/subscriptions")
class SubscriptionController(
    private val subscriptionService: SubscriptionService,
) {

    /**
     * 현재 로그인한 사용자의 구독 정보를 반환합니다.
     * 구독 이력이 없으면 기본 FREE 플랜으로 응답합니다.
     *
     * @return SubscriptionResponse
     */
    @Operation(
        summary = "내 구독 정보 조회",
        description = "현재 활성 구독을 반환합니다. 구독 이력이 없으면 FREE 플랜으로 응답합니다.",
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @GetMapping("/me")
    fun getMySubscription(): ApiResponse<SubscriptionResponse> =
        ApiResponse.ok(subscriptionService.getMySubscription(currentUserId()))

    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
