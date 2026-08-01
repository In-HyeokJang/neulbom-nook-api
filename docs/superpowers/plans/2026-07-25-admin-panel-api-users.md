# 관리자 패널 — 사용자 관리 API + 감사 배선 + 정지 보안 (Plan 2/여러) 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 관리자가 화면에서 사용자를 조회·검색하고 role 변경·정지/활성·소프트 삭제·비밀번호 강제 초기화를 할 수 있게 하는 백엔드 API를 만들고, 모든 변경을 감사 로그에 기록하며, 정지의 보안 구멍(refresh 우회)을 막는다.

**Architecture:** 새 컨트롤러 `AdminUserController(/api/v1/admin/users)` + `AdminUserService`가 기존 `UserRepository`·`RefreshTokenRepository`·`AdminAuditService`(Plan 1)·`PasswordEncoder`를 조합한다. 인가는 SecurityConfig의 `/admin/**` = ROLE_ADMIN 게이트가 이미 담당(Plan 1). 민감작업 재인증용 `POST /auth/verify-password`를 추가하고, Plan 1 최종리뷰가 남긴 숙제(정지 계정의 `refresh()` 우회, 정지 시 세션 미폐기)를 함께 닫는다.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Security, Spring Data JPA (Pageable), Flyway, PostgreSQL, JUnit5(`kotlin-test-junit5`), Testcontainers.

## Global Constraints

- 테스트: JUnit5. 통합 테스트는 `com.neulbom.nook.api.support.AbstractIntegrationTest` 상속(Testcontainers). 테스트명 백틱 한글.
- **로컬 Docker 없음** → Testcontainers 통합 테스트는 **작성만 하고 실행하지 않음**. 각 태스크 로컬 게이트 = `./gradlew compileKotlin compileTestKotlin` 통과. 커밋/보고에 "통합테스트 미실행(로컬 Docker 없음)" 명시. 최종 검증은 배포(EC2)+URL.
- 컨트롤러는 `ApiResponse<T>`(`com.neulbom.nook.api.global.response`) 반환. 성공은 `ApiResponse.ok(data)`.
- 현재 로그인 사용자 ID = `UUID.fromString(SecurityContextHolder.getContext().authentication!!.name)` (기존 `UserController.currentUserId()` 패턴 동일).
- 예외: `BusinessException(code, message, HttpStatus = HttpStatus.BAD_REQUEST)`.
- role 값은 문자열 `"USER"`/`"ADMIN"` (Plan 1 기준, `ROLE_` 접두어 없이 저장).
- 정지 = `users.is_active=false`(Plan 1의 V19), 삭제 = 소프트(`is_deleted=true`). 물리삭제 없음.
- 감사 기록: 모든 **변경** 작업 뒤 `adminAuditService.record(adminId, adminEmail, action, targetType="USER", targetId, detail, ip)` 호출. IP는 컨트롤러에서 `HttpServletRequest.remoteAddr`.
- 커밋 브랜치 `dev`, push 금지(배포는 사용자). 커밋은 태스크 단위, 사용자 per-task 커밋 승인함.
- 관리자 도메인 패키지: `com.neulbom.nook.api.domain.admin`.

---

### Task 1: 정지 계정 refresh 차단 (Plan 1 최종리뷰 숙제)

**Files:**
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt` (`refresh` 함수)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/auth/RefreshSuspendedIntegrationTest.kt`

**Interfaces:**
- Consumes: 기존 `AuthService.refresh(tokenValue)`, `RefreshToken.user.isActive`(Plan 1), `BusinessException`.
- Produces: 정지 계정의 refresh 시 `BusinessException("ACCOUNT_SUSPENDED", …, HttpStatus.FORBIDDEN)`, 저장 토큰 폐기.

- [ ] **Step 1: 통합 테스트 작성 — 정지 계정은 refresh도 막힌다**

```kotlin
package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.domain.user.UserRepository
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

/** 정지(is_active=false)된 계정이 보유한 refresh 토큰으로 재발급을 시도하면 거부되는지 검증한다. */
class RefreshSuspendedIntegrationTest : AbstractIntegrationTest() {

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

    @Test
    fun `정지된 계정의 refresh 토큰은 재발급이 거부된다`() {
        val signup = mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"refresh-suspend@nook.com","password":"password1","nickname":"리프레시정지"}"""),
        ).andExpect(status().isOk).andReturn()
        val refreshToken = field(signup.response.contentAsString, "refreshToken")

        val user = userRepository.findByEmailAndIsDeletedFalse("refresh-suspend@nook.com")!!
        user.isActive = false
        userRepository.save(user)

        mockMvc.perform(
            post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("""{"refreshToken":"$refreshToken"}"""),
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.error.code").value("ACCOUNT_SUSPENDED"))
    }
}
```

- [ ] **Step 2: 컴파일 실패 확인**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileTestKotlin`
Expected: 컴파일은 성공(새 심볼 없음). 이 테스트는 현재 코드에선 런타임에 통과하지 못한다(실행은 Docker 필요). 다음 스텝에서 코드를 고친다.

- [ ] **Step 3: refresh에 정지 가드 추가**

`AuthService.refresh`의 마지막 부분을 수정한다.

```kotlin
    fun refresh(tokenValue: String): TokenResponse {
        val stored = refreshTokenRepository.findByToken(tokenValue)
            ?: throw BusinessException("INVALID_TOKEN", "유효하지 않은 토큰입니다.", HttpStatus.UNAUTHORIZED)
        if (stored.expiresAt.isBefore(OffsetDateTime.now())) {
            refreshTokenRepository.delete(stored)
            throw BusinessException("TOKEN_EXPIRED", "토큰이 만료되었습니다.", HttpStatus.UNAUTHORIZED)
        }
        refreshTokenRepository.delete(stored)
        if (!stored.user.isActive) {
            throw BusinessException("ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의하세요.", HttpStatus.FORBIDDEN)
        }
        return issueTokens(stored.user)
    }
```

- [ ] **Step 4: 컴파일 확인**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`
Expected: BUILD SUCCESSFUL. (통합 테스트 실행은 배포/EC2에서.)

- [ ] **Step 5: 커밋**

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/auth/RefreshSuspendedIntegrationTest.kt
git commit -m "fix(auth): 정지 계정의 refresh 토큰 재발급 차단(ACCOUNT_SUSPENDED)"
```

---

### Task 2: 민감작업 재인증 — POST /auth/verify-password

**Files:**
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/auth/dto/VerifyPasswordRequest.kt`
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt` (메서드 추가)
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthController.kt` (엔드포인트 추가)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/auth/VerifyPasswordIntegrationTest.kt`
- (SecurityConfig 변경 없음: `/auth/verify-password`는 permitAll 목록에 없으므로 자동으로 `anyRequest().hasRole("USER")`에 걸려 인증 필요가 된다 — 의도대로.)

**Interfaces:**
- Consumes: `PasswordEncoder`, `UserRepository`, 현재 사용자 ID(principal).
- Produces: `AuthService.verifyPassword(userId: UUID, rawPassword: String): Boolean` — 일치하면 true. 컨트롤러는 불일치 시 `BusinessException("PASSWORD_MISMATCH", …, HttpStatus.UNAUTHORIZED)`.

- [ ] **Step 1: 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.auth

import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 재인증 엔드포인트: 올바른 비밀번호면 200, 틀리면 401. */
class VerifyPasswordIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    private lateinit var mockMvc: MockMvc
    private var token: String = ""

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val res = mockMvc.perform(
            post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"verify@nook.com","password":"password1","nickname":"재인증"}"""),
        ).andReturn()
        token = Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(res.response.contentAsString)?.groupValues?.get(1) ?: ""
    }

    @Test
    fun `올바른 비밀번호면 200`() {
        mockMvc.perform(
            post("/api/v1/auth/verify-password").header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON).content("""{"password":"password1"}"""),
        ).andExpect(status().isOk)
    }

    @Test
    fun `틀린 비밀번호면 401`() {
        mockMvc.perform(
            post("/api/v1/auth/verify-password").header("Authorization", "Bearer $token")
                .contentType(MediaType.APPLICATION_JSON).content("""{"password":"wrongpass"}"""),
        ).andExpect(status().isUnauthorized)
    }
}
```

- [ ] **Step 2: DTO 작성**

`VerifyPasswordRequest.kt`:

```kotlin
package com.neulbom.nook.api.domain.auth.dto

import jakarta.validation.constraints.NotBlank

data class VerifyPasswordRequest(
    @field:NotBlank val password: String,
)
```

- [ ] **Step 3: 서비스 메서드 추가**

`AuthService`에 추가(생성자에 `userRepository`, `passwordEncoder`가 이미 주입돼 있음 — 없으면 기존 필드 확인).

```kotlin
    /**
     * 현재 사용자의 비밀번호가 맞는지 확인한다(민감작업 재인증용).
     * @return 일치하면 true.
     */
    fun verifyPassword(userId: UUID, rawPassword: String): Boolean {
        val user = userRepository.findById(userId)
            .orElseThrow { BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND) }
        return passwordEncoder.matches(rawPassword, user.passwordHash)
    }
```

- [ ] **Step 4: 컨트롤러 엔드포인트 추가**

`AuthController`에 추가. 현재 사용자 ID는 principal에서. (AuthController에 principal 추출 헬퍼가 없으면 아래 `currentUserId()`를 추가.)

```kotlin
    @Operation(summary = "비밀번호 재확인", description = "민감 작업 전 현재 비밀번호를 재확인합니다.")
    @PostMapping("/verify-password")
    fun verifyPassword(@Valid @RequestBody request: VerifyPasswordRequest): ApiResponse<Nothing> {
        val ok = authService.verifyPassword(currentUserId(), request.password)
        if (!ok) throw BusinessException("PASSWORD_MISMATCH", "비밀번호가 일치하지 않습니다.", HttpStatus.UNAUTHORIZED)
        return ApiResponse.ok()
    }

    /** JWT principal에서 현재 사용자 ID 추출. */
    private fun currentUserId(): java.util.UUID =
        java.util.UUID.fromString(org.springframework.security.core.context.SecurityContextHolder.getContext().authentication!!.name)
```

필요 import: `BusinessException`, `HttpStatus`, `VerifyPasswordRequest`, `ApiResponse`, `@Valid`, `@PostMapping`, `@RequestBody`. (SecurityConfig는 `/auth/verify-password`를 permitAll 하지 **않는다** — 인증 필요. `/admin/**`도 아니고 `/sensor/**`도 아니므로 `anyRequest().hasRole("USER")`에 걸려 로그인 사용자만 접근 = 의도대로.)

- [ ] **Step 5: 컴파일 확인 + 커밋**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`
Expected: BUILD SUCCESSFUL.

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/auth/dto/VerifyPasswordRequest.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthController.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/auth/VerifyPasswordIntegrationTest.kt
git commit -m "feat(auth): 민감작업 재인증 POST /auth/verify-password"
```

---

### Task 3: 관리자 사용자 조회/검색 — GET /admin/users, GET /admin/users/{id}

**Files:**
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/AdminUserResponse.kt`
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/user/UserRepository.kt` (검색 쿼리 추가)
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt`
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserController.kt`
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminUserQueryIntegrationTest.kt`

**Interfaces:**
- Consumes: `UserRepository`, `AbstractIntegrationTest`, `ApiResponse`.
- Produces:
  - `AdminUserResponse(id, email, nickname, role, isActive, isDeleted, name, phone, createdAt)` + `from(User)`.
  - `UserRepository.searchForAdmin(q: String?, pageable): Page<User>` (소프트삭제 제외, 최신순).
  - `AdminUserService.list(q: String?, pageable): Page<AdminUserResponse>`, `AdminUserService.get(id: UUID): AdminUserResponse`.
  - `AdminUserController` GET `/api/v1/admin/users`(query, pageable), GET `/api/v1/admin/users/{id}`.

- [ ] **Step 1: 응답 DTO 작성**

```kotlin
package com.neulbom.nook.api.domain.admin.dto

import com.neulbom.nook.api.domain.user.User
import java.time.OffsetDateTime
import java.util.UUID

/** 관리자용 사용자 응답 — 소비자용 UserResponse보다 많은 필드(상태/실명/전화) 노출. */
data class AdminUserResponse(
    val id: UUID,
    val email: String,
    val nickname: String,
    val role: String,
    val isActive: Boolean,
    val isDeleted: Boolean,
    val name: String?,
    val phone: String?,
    val createdAt: OffsetDateTime,
) {
    companion object {
        fun from(u: User) = AdminUserResponse(
            id = u.id!!, email = u.email, nickname = u.nickname, role = u.role,
            isActive = u.isActive, isDeleted = u.isDeleted, name = u.name, phone = u.phone,
            createdAt = u.createdAt,
        )
    }
}
```

- [ ] **Step 2: 검색 쿼리 추가**

`UserRepository`에 추가(import: `org.springframework.data.domain.Page`, `Pageable`).

```kotlin
    /** 관리자 사용자 검색 — 이메일/닉네임 부분일치(대소문자 무시), 소프트삭제 제외, 최신순. q가 null/빈문자면 전체. */
    @Query(
        """
        SELECT u FROM User u
        WHERE u.isDeleted = false
          AND (:q IS NULL OR :q = '' 
               OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(u.nickname) LIKE LOWER(CONCAT('%', :q, '%')))
        ORDER BY u.createdAt DESC
        """,
    )
    fun searchForAdmin(@Param("q") q: String?, pageable: Pageable): Page<User>
```

- [ ] **Step 3: 서비스 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminUserResponse
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.exception.BusinessException
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** 관리자 사용자 관리 서비스. 변경 작업(Task 4~6)은 감사 로그를 남긴다. */
@Service
@Transactional(readOnly = true)
class AdminUserService(
    private val userRepository: UserRepository,
) {
    fun list(q: String?, pageable: Pageable): Page<AdminUserResponse> =
        userRepository.searchForAdmin(q, pageable).map(AdminUserResponse::from)

    fun get(id: UUID): AdminUserResponse =
        AdminUserResponse.from(loadUser(id))

    /** 소프트삭제 포함 조회(관리자는 삭제된 계정도 상세를 볼 수 있어야 한다). */
    internal fun loadUser(id: UUID) =
        userRepository.findById(id)
            .orElseThrow { BusinessException("USER_NOT_FOUND", "사용자를 찾을 수 없습니다.", HttpStatus.NOT_FOUND) }
}
```

- [ ] **Step 4: 컨트롤러 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.admin.dto.AdminUserResponse
import com.neulbom.nook.api.global.response.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 관리자 사용자 관리 컨트롤러. ADMIN 전용(SecurityConfig /admin/** 게이트). */
@Tag(name = "Admin User", description = "관리자 사용자 관리")
@RestController
@RequestMapping("/api/v1/admin/users")
class AdminUserController(private val adminUserService: AdminUserService) {

    @GetMapping
    fun list(
        @RequestParam(required = false) query: String?,
        @PageableDefault(size = 20) pageable: Pageable,
    ): ApiResponse<Page<AdminUserResponse>> =
        ApiResponse.ok(adminUserService.list(query, pageable))

    @GetMapping("/{id}")
    fun get(@PathVariable id: UUID): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.get(id))
}
```

- [ ] **Step 5: 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

class AdminUserQueryIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc
    private lateinit var adminToken: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val admin = userRepository.save(
            User(email = "admin-q@nook.com", passwordHash = "x", nickname = "관리자Q", role = "ADMIN"),
        )
        adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")
        userRepository.save(User(email = "target-q@nook.com", passwordHash = "x", nickname = "검색대상", role = "USER"))
    }

    @Test
    fun `관리자는 사용자 목록을 검색할 수 있다`() {
        mockMvc.perform(
            get("/api/v1/admin/users").param("query", "target-q").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.content[0].email").value("target-q@nook.com"))
            .andExpect(jsonPath("$.data.content[0].isActive").value(true))
    }
}
```

- [ ] **Step 6: 컴파일 확인 + 커밋**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/AdminUserResponse.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/user/UserRepository.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserController.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminUserQueryIntegrationTest.kt
git commit -m "feat(admin): 사용자 조회/검색 API(GET /admin/users, /{id})"
```

---

### Task 4: role 변경 — PATCH /admin/users/{id}/role (+감사)

**Files:**
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/RoleChangeRequest.kt`
- Modify: `AdminUserService.kt` (changeRole 추가; 쓰기 트랜잭션)
- Modify: `AdminUserController.kt` (PATCH 추가; HttpServletRequest로 IP)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminRoleChangeIntegrationTest.kt`

**Interfaces:**
- Consumes: `AdminUserService.loadUser`, `AdminAuditService.record`(Plan 1), `UserRepository`.
- Produces: `AdminUserService.changeRole(actorId: UUID, targetId: UUID, newRole: String, ip: String?): AdminUserResponse`. 유효 role만 허용(`USER`/`ADMIN`), 감사 `USER_ROLE_CHANGE`.

- [ ] **Step 1: 요청 DTO**

```kotlin
package com.neulbom.nook.api.domain.admin.dto

import jakarta.validation.constraints.Pattern

data class RoleChangeRequest(
    @field:Pattern(regexp = "USER|ADMIN", message = "role은 USER 또는 ADMIN") val role: String,
)
```

- [ ] **Step 2: 서비스에 changeRole + 감사 의존성 추가**

`AdminUserService` 생성자에 `private val adminAuditService: com.neulbom.nook.api.domain.admin.AdminAuditService` 추가하고:

```kotlin
    @Transactional
    fun changeRole(actorId: UUID, targetId: UUID, newRole: String, ip: String?): AdminUserResponse {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        val before = target.role
        target.role = newRole
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_ROLE_CHANGE, targetType = "USER", targetId = targetId,
            detail = """{"before":"$before","after":"$newRole"}""", ip = ip,
        )
        return AdminUserResponse.from(target)
    }
```

- [ ] **Step 3: 컨트롤러 PATCH + IP 추출**

`AdminUserController` 생성자는 그대로. currentAdminId 헬퍼와 PATCH 추가.

```kotlin
    @PatchMapping("/{id}/role")
    fun changeRole(
        @PathVariable id: UUID,
        @Valid @RequestBody request: com.neulbom.nook.api.domain.admin.dto.RoleChangeRequest,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.changeRole(currentAdminId(), id, request.role, httpRequest.remoteAddr))

    private fun currentAdminId(): UUID =
        UUID.fromString(org.springframework.security.core.context.SecurityContextHolder.getContext().authentication!!.name)
```

import 추가: `@PatchMapping`, `@RequestBody`, `@Valid`.

- [ ] **Step 4: 통합 테스트**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

class AdminRoleChangeIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var auditRepo: AdminAuditLogRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `관리자가 USER를 ADMIN으로 승격하면 role이 바뀌고 감사 로그가 남는다`() {
        val admin = userRepository.save(User(email = "role-admin@nook.com", passwordHash = "x", nickname = "롤관리자", role = "ADMIN"))
        val target = userRepository.save(User(email = "role-target@nook.com", passwordHash = "x", nickname = "롤대상", role = "USER"))
        val adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            patch("/api/v1/admin/users/${target.id}/role").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"role":"ADMIN"}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.role").value("ADMIN"))

        assertEquals("ADMIN", userRepository.findById(target.id!!).get().role)
        val logged = auditRepo.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100)).content
            .any { it.targetId == target.id && it.action == AuditAction.USER_ROLE_CHANGE }
        assertEquals(true, logged)
    }
}
```

- [ ] **Step 5: 컴파일 + 커밋**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/RoleChangeRequest.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserController.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminRoleChangeIntegrationTest.kt
git commit -m "feat(admin): 사용자 role 변경 PATCH /admin/users/{id}/role + 감사기록"
```

---

### Task 5: 정지/활성 — PATCH /admin/users/{id}/status (+세션 폐기 +감사)

**Files:**
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/StatusChangeRequest.kt`
- Modify: `AdminUserService.kt` (setActive; 정지 시 refresh 토큰 폐기)
- Modify: `AdminUserController.kt` (PATCH /status)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminStatusChangeIntegrationTest.kt`

**Interfaces:**
- Consumes: `RefreshTokenRepository.deleteAllByUserId`(기존), `AdminAuditService`.
- Produces: `AdminUserService.setActive(actorId, targetId, active: Boolean, ip): AdminUserResponse`. 정지(active=false) 시 대상의 refresh 토큰 전부 폐기. 감사 `USER_SUSPEND`/`USER_ACTIVATE`.

- [ ] **Step 1: 요청 DTO**

```kotlin
package com.neulbom.nook.api.domain.admin.dto

data class StatusChangeRequest(
    val active: Boolean,
)
```

- [ ] **Step 2: 서비스에 setActive + RefreshTokenRepository 주입**

`AdminUserService` 생성자에 `private val refreshTokenRepository: com.neulbom.nook.api.domain.auth.RefreshTokenRepository` 추가.

```kotlin
    @Transactional
    fun setActive(actorId: UUID, targetId: UUID, active: Boolean, ip: String?): AdminUserResponse {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        target.isActive = active
        if (!active) {
            // 정지 즉시 기존 세션 무효화 — 안 그러면 살아있는 refresh로 무한 연장 가능.
            refreshTokenRepository.deleteAllByUserId(targetId)
        }
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = if (active) AuditAction.USER_ACTIVATE else AuditAction.USER_SUSPEND,
            targetType = "USER", targetId = targetId,
            detail = """{"active":$active}""", ip = ip,
        )
        return AdminUserResponse.from(target)
    }
```

- [ ] **Step 3: 컨트롤러 PATCH /status**

```kotlin
    @PatchMapping("/{id}/status")
    fun setStatus(
        @PathVariable id: UUID,
        @RequestBody request: com.neulbom.nook.api.domain.admin.dto.StatusChangeRequest,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<AdminUserResponse> =
        ApiResponse.ok(adminUserService.setActive(currentAdminId(), id, request.active, httpRequest.remoteAddr))
```

- [ ] **Step 4: 통합 테스트 — 정지 시 상태 변경 + refresh 토큰 폐기 + 감사**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.auth.RefreshToken
import com.neulbom.nook.api.domain.auth.RefreshTokenRepository
import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.OffsetDateTime

class AdminStatusChangeIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var refreshTokenRepository: RefreshTokenRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `정지하면 is_active=false가 되고 대상의 refresh 토큰이 폐기된다`() {
        val admin = userRepository.save(User(email = "st-admin@nook.com", passwordHash = "x", nickname = "정지관리자", role = "ADMIN"))
        val target = userRepository.save(User(email = "st-target@nook.com", passwordHash = "x", nickname = "정지대상", role = "USER"))
        refreshTokenRepository.save(
            RefreshToken(user = target, token = "tok-${target.id}", expiresAt = OffsetDateTime.now().plusDays(7)),
        )
        val adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            patch("/api/v1/admin/users/${target.id}/status").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"active":false}"""),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.isActive").value(false))

        assertEquals(false, userRepository.findById(target.id!!).get().isActive)
        assertEquals(0, refreshTokenRepository.findAllByUserId(target.id!!).size)
    }
}
```

> Interfaces 확인: 테스트가 `refreshTokenRepository.findAllByUserId(UUID): List<RefreshToken>`를 쓴다. 이 메서드가 `RefreshTokenRepository`에 없으면 추가한다: `fun findAllByUserId(userId: UUID): List<RefreshToken>`. (기존에 `deleteAllByUserId(UUID)`가 있으므로 파생 쿼리 규칙은 동일하게 동작.)

- [ ] **Step 5: (필요 시) RefreshTokenRepository에 findAllByUserId 추가 → 컴파일 → 커밋**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/StatusChangeRequest.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserController.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/auth/RefreshTokenRepository.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminStatusChangeIntegrationTest.kt
git commit -m "feat(admin): 사용자 정지/활성 PATCH /admin/users/{id}/status + 세션 폐기 + 감사"
```

---

### Task 6: 소프트 삭제 & 비밀번호 강제 초기화

**Files:**
- Modify: `AdminUserService.kt` (softDelete, resetPassword)
- Modify: `AdminUserController.kt` (DELETE, POST /password-reset)
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/TempPasswordResponse.kt`
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminUserDeletePasswordIntegrationTest.kt`

**Interfaces:**
- Consumes: `DeviceService.deactivateAllByUserId`(기존, 탈퇴에서 사용), `RefreshTokenRepository`, `PasswordEncoder`, `AdminAuditService`.
- Produces:
  - `AdminUserService.softDelete(actorId, targetId, ip)` — 대상 기기 비활성화 + refresh 폐기 + `is_deleted=true`. 감사 `USER_DELETE`.
  - `AdminUserService.resetPassword(actorId, targetId, ip): String` — 임시 비밀번호 생성·설정·반환, refresh 폐기. 감사 `USER_PASSWORD_RESET`.
  - `TempPasswordResponse(temporaryPassword: String)`.

- [ ] **Step 1: 서비스에 softDelete + resetPassword (+DeviceService, PasswordEncoder 주입)**

`AdminUserService` 생성자에 `private val deviceService: com.neulbom.nook.api.domain.device.DeviceService`, `private val passwordEncoder: org.springframework.security.crypto.password.PasswordEncoder` 추가.

```kotlin
    @Transactional
    fun softDelete(actorId: UUID, targetId: UUID, ip: String?) {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        deviceService.deactivateAllByUserId(targetId)
        refreshTokenRepository.deleteAllByUserId(targetId)
        target.isDeleted = true
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_DELETE, targetType = "USER", targetId = targetId,
            detail = """{"email":"${target.email}"}""", ip = ip,
        )
    }

    @Transactional
    fun resetPassword(actorId: UUID, targetId: UUID, ip: String?): String {
        val actor = loadUser(actorId)
        val target = loadUser(targetId)
        val temp = generateTempPassword()
        target.passwordHash = passwordEncoder.encode(temp)!!
        refreshTokenRepository.deleteAllByUserId(targetId) // 기존 세션 무효화
        adminAuditService.record(
            adminId = actorId, adminEmail = actor.email,
            action = AuditAction.USER_PASSWORD_RESET, targetType = "USER", targetId = targetId,
            detail = null, ip = ip, // 임시 비번은 로그에 남기지 않는다.
        )
        return temp
    }

    /** 관리자용 임시 비밀번호(12자, 영숫자). */
    private fun generateTempPassword(): String {
        val chars = ('A'..'Z') + ('a'..'z') + ('0'..'9')
        return (1..12).map { chars.random() }.joinToString("")
    }
```

- [ ] **Step 2: 응답 DTO**

```kotlin
package com.neulbom.nook.api.domain.admin.dto

/** 비밀번호 강제 초기화 결과 — 임시 비밀번호는 이 응답에서만 노출된다. */
data class TempPasswordResponse(
    val temporaryPassword: String,
)
```

- [ ] **Step 3: 컨트롤러 DELETE + POST /password-reset**

```kotlin
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: UUID, httpRequest: jakarta.servlet.http.HttpServletRequest) {
        adminUserService.softDelete(currentAdminId(), id, httpRequest.remoteAddr)
    }

    @PostMapping("/{id}/password-reset")
    fun resetPassword(
        @PathVariable id: UUID,
        httpRequest: jakarta.servlet.http.HttpServletRequest,
    ): ApiResponse<com.neulbom.nook.api.domain.admin.dto.TempPasswordResponse> =
        ApiResponse.ok(
            com.neulbom.nook.api.domain.admin.dto.TempPasswordResponse(
                adminUserService.resetPassword(currentAdminId(), id, httpRequest.remoteAddr),
            ),
        )
```

import 추가: `@DeleteMapping`, `@PostMapping`, `@ResponseStatus`, `HttpStatus`.

- [ ] **Step 4: 통합 테스트 — 소프트삭제 + 임시비번 초기화**

```kotlin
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
```

- [ ] **Step 5: 컴파일 + 커밋**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserController.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/dto/TempPasswordResponse.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminUserDeletePasswordIntegrationTest.kt
git commit -m "feat(admin): 사용자 소프트삭제 + 비밀번호 강제 초기화 + 감사"
```

---

### Task 7: 본인(마지막 관리자) 보호 가드

**Files:**
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt` (changeRole/setActive/softDelete에 self-가드)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminSelfGuardIntegrationTest.kt`

**Interfaces:**
- Consumes: 기존 changeRole/setActive/softDelete.
- Produces: 관리자가 자기 자신(`actorId == targetId`)의 role 변경·정지·삭제를 시도하면 `BusinessException("SELF_FORBIDDEN", …, HttpStatus.CONFLICT)`. (self-활성화는 무해하므로 막지 않음.)

**근거:** 마지막 남은 관리자를 제거하려면 결국 본인이 본인을 제거해야 하므로, self-액션만 막으면 "활성 관리자 0명"에 도달하는 경로가 차단된다(별도 카운트 쿼리 불필요, 테스트 단순).

- [ ] **Step 1: 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.domain.user.User
import com.neulbom.nook.api.domain.user.UserRepository
import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 관리자가 자기 자신을 강등/정지/삭제하지 못하는지 검증한다. */
class AdminSelfGuardIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc
    private lateinit var adminToken: String
    private lateinit var adminId: String

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val admin = userRepository.save(User(email = "self-admin@nook.com", passwordHash = "x", nickname = "본인관리자", role = "ADMIN"))
        adminId = admin.id!!.toString()
        adminToken = jwt.createAccessToken(admin.id!!, "ADMIN")
    }

    @Test
    fun `본인 role 강등은 409로 막힌다`() {
        mockMvc.perform(
            patch("/api/v1/admin/users/$adminId/role").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"role":"USER"}"""),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }

    @Test
    fun `본인 정지는 409로 막힌다`() {
        mockMvc.perform(
            patch("/api/v1/admin/users/$adminId/status").header("Authorization", "Bearer $adminToken")
                .contentType(MediaType.APPLICATION_JSON).content("""{"active":false}"""),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }

    @Test
    fun `본인 삭제는 409로 막힌다`() {
        mockMvc.perform(
            delete("/api/v1/admin/users/$adminId").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("SELF_FORBIDDEN"))
    }
}
```

- [ ] **Step 2: 컴파일 실패 확인**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileTestKotlin`
Expected: 컴파일 성공(새 심볼 없음). 런타임 검증은 Docker 필요 — 다음 스텝에서 가드를 추가.

- [ ] **Step 3: AdminUserService에 self-가드 추가**

각 메서드에서 `loadUser(actorId)`/`loadUser(targetId)` 호출 전에(또는 target 로드 직후, 상태 변경 전에) 아래 가드를 넣는다. 세 메서드에서 재사용할 private 헬퍼를 추가:

```kotlin
    /** 관리자가 자기 자신에게 위험한 조치(강등/정지/삭제)를 하는 것을 막는다. */
    private fun forbidSelfAction(actorId: UUID, targetId: UUID) {
        if (actorId == targetId) {
            throw BusinessException(
                "SELF_FORBIDDEN",
                "본인 계정에는 이 작업을 할 수 없습니다.",
                org.springframework.http.HttpStatus.CONFLICT,
            )
        }
    }
```

- `changeRole` 본문 맨 앞에: `forbidSelfAction(actorId, targetId)`
- `softDelete` 본문 맨 앞에: `forbidSelfAction(actorId, targetId)`
- `setActive` 는 정지일 때만 막는다(self-활성화는 무해): 본문 맨 앞에
  ```kotlin
  if (!active) forbidSelfAction(actorId, targetId)
  ```

- [ ] **Step 4: 컴파일 확인**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: 커밋**

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminUserService.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminSelfGuardIntegrationTest.kt
git commit -m "feat(admin): 본인 계정 강등/정지/삭제 방어(SELF_FORBIDDEN) — 마지막 관리자 잠금 예방"
```

---

### Task 8: 관리자 자기-탈퇴 차단 (마지막 관리자 잠금 구멍 마감)

**Files:**
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/user/UserService.kt` (`withdraw`에 role 가드)
- Test: `src/test/kotlin/com/neulbom/nook/api/domain/user/AdminSelfWithdrawIntegrationTest.kt`

**Interfaces:**
- Consumes: 기존 `UserService.withdraw(userId)`, `findActiveUser`, `BusinessException`.
- Produces: 관리자(role=ADMIN)가 `DELETE /api/v1/users/me`(회원 탈퇴)를 호출하면 `BusinessException("ADMIN_CANNOT_WITHDRAW", …, HttpStatus.CONFLICT)`. 일반 사용자 탈퇴는 그대로 동작.

**근거:** Task 7은 `/admin/**` self-액션만 막았다. ADMIN은 ROLE_USER를 상속하므로 소비자용 회원탈퇴로 자기를 소프트삭제해 관리자 0명이 될 수 있다(리뷰 지적). 이 경로도 막아야 잠금 예방이 완결된다.

- [ ] **Step 1: 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.user

import com.neulbom.nook.api.global.jwt.JwtTokenProvider
import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

/** 관리자 계정은 소비자 회원탈퇴(DELETE /users/me)로 스스로를 삭제할 수 없어야 한다. */
class AdminSelfWithdrawIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwt: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @Test
    fun `관리자는 회원탈퇴로 자기 계정을 삭제할 수 없다`() {
        val admin = userRepository.save(User(email = "withdraw-admin@nook.com", passwordHash = "x", nickname = "탈퇴관리자", role = "ADMIN"))
        val token = jwt.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(delete("/api/v1/users/me").header("Authorization", "Bearer $token"))
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.error.code").value("ADMIN_CANNOT_WITHDRAW"))
    }
}
```

- [ ] **Step 2: 컴파일 확인(실패 아님) → 가드 추가**

`UserService.withdraw`에서 `val user = findActiveUser(userId)` 직후, 나머지 로직 전에 추가:

```kotlin
        if (user.role == "ADMIN") {
            throw BusinessException(
                "ADMIN_CANNOT_WITHDRAW",
                "관리자 계정은 스스로 탈퇴할 수 없습니다. 다른 관리자에게 문의하세요.",
                org.springframework.http.HttpStatus.CONFLICT,
            )
        }
```

(HttpStatus가 이미 import돼 있으면 짧은 형태 사용 가능.)

- [ ] **Step 3: 컴파일 확인**

Run: `cd /d/workspace/neulbom-api/neulbom-nook-api && ./gradlew compileKotlin compileTestKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: 커밋**

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/user/UserService.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/user/AdminSelfWithdrawIntegrationTest.kt
git commit -m "fix(user): 관리자 자기-탈퇴 차단(ADMIN_CANNOT_WITHDRAW) — 마지막 관리자 잠금 구멍 마감"
```

---

## Plan 2 완료 기준

- 관리자가 `/admin/users`로 목록·검색·상세 조회 가능.
- role 변경·정지/활성·소프트 삭제·비밀번호 강제 초기화 동작, **각 변경이 `admin_audit_logs`에 기록**.
- 정지·삭제·비번초기화 시 대상 refresh 토큰 폐기, 정지 계정은 login·refresh 모두 차단.
- `POST /auth/verify-password` 로 민감작업 재인증 가능.
- `./gradlew compileKotlin compileTestKotlin` 통과(로컬). 통합테스트/런타임은 배포 후 EC2+URL 검증.

## 검증(배포 후 URL)

관리자 토큰으로: `GET /admin/users?query=` → 200 목록 · `PATCH /admin/users/{id}/status {"active":false}` → 정지 후 그 계정 로그인 403 · `POST /admin/users/{id}/password-reset` → 임시비번으로 로그인 성공 · `GET /admin/audit-logs`(다음 계획) 로 기록 확인.

## 다음 계획(분리)

- **Plan 3 — 관리자 조회 API:** `/admin/stats`(대시보드), `/admin/devices`(전체 기기 목록), `/admin/provisionings`, `/admin/audit-logs`(감사 조회).
- **Plan 4 — 하드닝:** 로그인 실패 잠금, 관리자 짧은 세션(ADMIN access token 만료 단축).
- **Plan 5~ — 프론트 관리자 패널:** `/admin/login` + AdminLayout + 화면들.
