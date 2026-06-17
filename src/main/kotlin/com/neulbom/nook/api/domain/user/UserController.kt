package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.user.dto.UserResponse
import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.*
import java.util.UUID

/**
 * 사용자 프로필 조회 및 수정 컨트롤러.
 * 모든 엔드포인트는 JWT Bearer 인증이 필요합니다.
 */
@Tag(name = "User", description = "사용자 프로필 조회 / 수정")
@RestController
@RequestMapping("/api/v1/users")
class UserController(private val userService: UserService) {

    /**
     * 현재 로그인한 사용자의 프로필을 반환합니다.
     *
     * @return UserResponse
     */
    @Operation(summary = "내 프로필 조회", description = "현재 로그인한 사용자의 프로필을 반환합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "조회 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @GetMapping("/me")
    fun getMe(): ApiResponse<UserResponse> =
        ApiResponse.ok(userService.getMe(currentUserId()))

    /**
     * 현재 로그인한 사용자의 닉네임을 수정합니다.
     *
     * @param request 수정 요청 (닉네임)
     * @return 수정된 UserResponse
     */
    @Operation(summary = "내 프로필 수정", description = "닉네임을 수정합니다.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "수정 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 (VALIDATION_ERROR)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @PutMapping("/me")
    fun updateMe(@Valid @RequestBody request: UserUpdateRequest): ApiResponse<UserResponse> =
        ApiResponse.ok(userService.updateMe(currentUserId(), request))

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
