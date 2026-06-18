package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.domain.user.dto.UserResponse
import com.neulbom.nook.api.domain.user.dto.UserUpdateRequest
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse as SwaggerApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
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
    @Operation(summary = "내 프로필 수정", description = "닉네임을 수정합니다. 다른 활성 사용자와 중복된 닉네임은 사용 불가.")
    @ApiResponses(
        SwaggerApiResponse(responseCode = "200", description = "수정 성공"),
        SwaggerApiResponse(responseCode = "400", description = "유효성 오류 또는 닉네임 중복 (NICKNAME_DUPLICATE)"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
    )
    @PutMapping("/me")
    fun updateMe(@Valid @RequestBody request: UserUpdateRequest): ApiResponse<UserResponse> =
        ApiResponse.ok(userService.updateMe(currentUserId(), request))

    /**
     * 회원 탈퇴. 소유 기기 비활성화 → 토큰 무효화 → 계정 소프트 삭제 순서로 처리됩니다.
     */
    @Operation(
        summary = "회원 탈퇴",
        description = "계정을 소프트 삭제합니다. 소유 기기가 비활성화되고 모든 세션이 종료됩니다. 탈퇴 후 동일 ESP32는 새 계정으로 재등록 가능합니다."
    )
    @ApiResponses(
        SwaggerApiResponse(responseCode = "204", description = "탈퇴 성공"),
        SwaggerApiResponse(responseCode = "401", description = "인증 필요"),
        SwaggerApiResponse(responseCode = "404", description = "사용자 없음"),
    )
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw() {
        userService.withdraw(currentUserId())
    }

    /** JWT principal에서 현재 로그인 사용자 ID를 추출합니다. */
    private fun currentUserId(): UUID =
        UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)
}
