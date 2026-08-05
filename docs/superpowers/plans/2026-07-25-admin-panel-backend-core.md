# 관리자 패널 — 백엔드 보안 코어 + 감사 인프라 (Plan 1/3) 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** RoleHierarchy로 관리자 로그인 버그를 고치고, 계정 정지(is_active) 로그인 차단과 감사 로그 인프라를 세운다.

**Architecture:** Spring Security에 `RoleHierarchy` 빈을 추가해 `ROLE_ADMIN > ROLE_USER` 상속을 적용한다. `User` 엔티티에 기존 DB 컬럼 `is_active`를 매핑하고 `AuthService.login`에 정지 검사를 넣는다. 새 도메인 `domain/admin`에 감사 로그 테이블/엔티티/서비스를 추가해, 이후 Plan 2의 관리자 API가 변경 작업을 기록할 토대를 만든다.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Security 6.x, Spring Data JPA, Flyway, PostgreSQL(TimescaleDB), JUnit5(`kotlin-test-junit5`), Testcontainers.

## Global Constraints

- 테스트 프레임워크: JUnit5. 통합 테스트는 `com.neulbom.nook.api.support.AbstractIntegrationTest` 상속(Testcontainers PostgreSQL). 테스트명은 백틱 한글 관례.
- Flyway 마이그레이션: 다음 번호는 `V18`. `uuid_generate_v4()` 확장은 이미 활성(V17에서 사용).
- 예외: `BusinessException(code: String, message: String, status: HttpStatus = ...)` 사용(기존 패턴).
- RoleHierarchy 문자열은 `"ROLE_ADMIN > ROLE_USER"` — `ROLE_DEVICE`는 상속 사슬에서 제외.
- `users.is_active`는 DB에 존재(V1, `NOT NULL DEFAULT TRUE`)하나 엔티티에 미매핑. 마이그레이션 추가 불필요, 엔티티 매핑만 추가.
- 커밋은 CLAUDE.md 규칙상 **타스님 컨펌 후** 실행. 브랜치는 `dev`(main 직접 push 금지). 각 태스크 끝의 커밋 스텝은 컨펌을 받고 실행한다.
- 관리자 도메인 패키지: `com.neulbom.nook.api.domain.admin`.

---

### Task 1: RoleHierarchy 빈 추가 (관리자 로그인 버그 수정)

**Files:**
- Modify: `src/main/kotlin/com/neulbom/nook/api/global/config/SecurityConfig.kt`
- Test(unit): `src/test/kotlin/com/neulbom/nook/api/global/config/RoleHierarchyConfigTest.kt`
- Test(integration): `src/test/kotlin/com/neulbom/nook/api/global/config/RoleHierarchyIntegrationTest.kt`

**Interfaces:**
- Consumes: 기존 `SecurityConfig`, `JwtTokenProvider.createAccessToken(userId: UUID, role: String)`, `UserRepository.save(User)`, `AbstractIntegrationTest`.
- Produces: `RoleHierarchy` 빈. 이후 인가에 ADMIN이 USER 권한을 상속.

- [ ] **Step 1: 단위 테스트 작성 — 계층 문자열이 ADMIN에게 USER 권한을 준다**

```kotlin
package com.neulbom.nook.api.global.config

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl
import org.springframework.security.core.authority.SimpleGrantedAuthority

class RoleHierarchyConfigTest {

    @Test
    fun `ROLE_ADMIN 은 ROLE_USER 권한을 상속한다`() {
        val hierarchy = RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_USER")
        val reachable = hierarchy.getReachableGrantedAuthorities(
            listOf(SimpleGrantedAuthority("ROLE_ADMIN")),
        )
        assertTrue(reachable.any { it.authority == "ROLE_USER" })
        assertTrue(reachable.any { it.authority == "ROLE_ADMIN" })
    }
}
```

- [ ] **Step 2: 테스트 실행 → 실패 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.global.config.RoleHierarchyConfigTest"`
Expected: 컴파일은 되나(RoleHierarchyImpl은 Security 의존성에 존재), 이 테스트는 통과할 수도 있다. 이 스텝의 목적은 계층 문자열 검증이므로, **핵심 실패 검증은 Step 5의 통합 테스트**다. 여기서 PASS면 다음으로 진행.

- [ ] **Step 3: SecurityConfig에 RoleHierarchy 빈 추가**

`SecurityConfig.kt`의 `passwordEncoder()` 빈 아래에 추가하고, import를 더한다.

```kotlin
import org.springframework.security.access.hierarchicalroles.RoleHierarchy
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl
```

```kotlin
    /**
     * 권한 상속. ADMIN은 USER의 모든 권한을 갖는다.
     * 이게 없으면 role=ADMIN 계정이 ROLE_USER를 못 가져 일반 API(anyRequest().hasRole("USER"))에 403이 나고,
     * 로그인 직후 GET /users/me가 막혀 로그인 자체가 실패한다.
     * ROLE_DEVICE(기기 인증 전용)는 상속 사슬에서 제외한다.
     */
    @Bean
    fun roleHierarchy(): RoleHierarchy =
        RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_USER")
```

- [ ] **Step 4: 통합 테스트 작성 — ADMIN 토큰으로 USER 전용 엔드포인트 접근**

```kotlin
package com.neulbom.nook.api.global.config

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

/**
 * RoleHierarchy가 실제 보안 필터 체인에 적용돼 ADMIN이 USER 전용 API를 통과하는지 검증한다.
 * RoleHierarchy 빈이 없으면 이 테스트는 403으로 실패한다(=수정 대상 버그).
 */
class RoleHierarchyIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var jwtTokenProvider: JwtTokenProvider
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    fun `ADMIN 토큰은 USER 전용 엔드포인트(users me)를 통과한다`() {
        val admin = userRepository.save(
            User(
                email = "admin-hierarchy@nook.com",
                passwordHash = "irrelevant-not-used-in-this-path",
                nickname = "관리자검증",
                role = "ADMIN",
            ),
        )
        val adminToken = jwtTokenProvider.createAccessToken(admin.id!!, "ADMIN")

        mockMvc.perform(
            get("/api/v1/users/me").header("Authorization", "Bearer $adminToken"),
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.data.role").value("ADMIN"))
    }
}
```

- [ ] **Step 5: 통합 테스트 실행 → 통과 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.global.config.RoleHierarchyIntegrationTest"`
Expected: PASS (빈 추가 전이면 403으로 FAIL 했을 것). 두 테스트 모두 green.

- [ ] **Step 6: 커밋 (타스님 컨펌 후)**

```bash
git add src/main/kotlin/com/neulbom/nook/api/global/config/SecurityConfig.kt \
        src/test/kotlin/com/neulbom/nook/api/global/config/RoleHierarchyConfigTest.kt \
        src/test/kotlin/com/neulbom/nook/api/global/config/RoleHierarchyIntegrationTest.kt
git commit -m "fix(security): RoleHierarchy 추가 — ADMIN이 USER 권한 상속(관리자 로그인 403 버그 수정)"
```

---

### Task 2: 계정 정지(is_active) 매핑 + 로그인 차단

**Files:**
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/user/User.kt`
- Modify: `src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt:130-137`
- Test(integration): `src/test/kotlin/com/neulbom/nook/api/domain/auth/LoginSuspendedIntegrationTest.kt`

**Interfaces:**
- Consumes: 기존 `User` 생성자, `AuthService.login(request: LoginRequest)`, `UserRepository`, `BusinessException`.
- Produces: `User.isActive: Boolean`(기본 true). 정지 계정 로그인 시 `BusinessException("ACCOUNT_SUSPENDED", …, HttpStatus.FORBIDDEN)`.

- [ ] **Step 1: 통합 테스트 작성 — 정지 계정은 로그인 403**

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

/**
 * is_active=false(정지) 계정은 자격증명이 맞아도 로그인이 거부되는지 검증한다.
 */
class LoginSuspendedIntegrationTest : AbstractIntegrationTest() {

    @Autowired private lateinit var context: WebApplicationContext
    @Autowired private lateinit var userRepository: UserRepository
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @Test
    fun `정지된 계정은 올바른 비밀번호여도 로그인 403`() {
        mockMvc.perform(
            post("/api/v1/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"suspended@nook.com","password":"password1","nickname":"정지대상"}"""),
        ).andExpect(status().isOk)

        // 관리자 정지에 해당하는 상태를 직접 만든다: is_active=false
        val user = userRepository.findByEmailAndIsDeletedFalse("suspended@nook.com")!!
        user.isActive = false
        userRepository.save(user)

        mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"suspended@nook.com","password":"password1"}"""),
        )
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.error.code").value("ACCOUNT_SUSPENDED"))
    }
}
```

- [ ] **Step 2: 테스트 실행 → 컴파일 실패 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.domain.auth.LoginSuspendedIntegrationTest"`
Expected: 컴파일 실패 — `User.isActive` 프로퍼티가 아직 없음.

- [ ] **Step 3: User 엔티티에 isActive 매핑 추가**

`User.kt`의 `isDeleted` 프로퍼티 바로 아래에 추가한다.

```kotlin
    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,
```

KDoc의 `@property` 목록에도 한 줄 추가:

```kotlin
 * @property isActive    계정 활성 여부. 관리자가 정지하면 false → 로그인 차단.
```

- [ ] **Step 4: AuthService.login에 정지 검사 추가**

`AuthService.kt`의 `login` 함수에서 비밀번호 검증 직후, `issueTokens` 앞에 넣는다.

```kotlin
    fun login(request: LoginRequest): TokenResponse {
        val user = userRepository.findByEmailAndIsDeletedFalse(request.email)
            ?: throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        if (!passwordEncoder.matches(request.password, user.passwordHash)) {
            throw BusinessException("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.UNAUTHORIZED)
        }
        if (!user.isActive) {
            throw BusinessException("ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의하세요.", HttpStatus.FORBIDDEN)
        }
        return issueTokens(user)
    }
```

- [ ] **Step 5: 테스트 실행 → 통과 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.domain.auth.LoginSuspendedIntegrationTest"`
Expected: PASS.

- [ ] **Step 6: 커밋 (타스님 컨펌 후)**

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/user/User.kt \
        src/main/kotlin/com/neulbom/nook/api/domain/auth/AuthService.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/auth/LoginSuspendedIntegrationTest.kt
git commit -m "feat(auth): 계정 정지(is_active) 매핑 + 정지 계정 로그인 차단"
```

---

### Task 3: 감사 로그 테이블 + 엔티티 + 리포지토리

**Files:**
- Create: `src/main/resources/db/migration/V18__admin_audit_logs.sql`
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AuditAction.kt`
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditLog.kt`
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditLogRepository.kt`
- Test(integration): `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditLogRepositoryTest.kt`

**Interfaces:**
- Consumes: JPA, `AbstractIntegrationTest`.
- Produces:
  - `enum class AuditAction { USER_ROLE_CHANGE, USER_SUSPEND, USER_ACTIVATE, USER_DELETE, USER_PASSWORD_RESET, DEVICE_PROVISION, ADMIN_LOGIN }`
  - `AdminAuditLog(adminId: UUID, adminEmail: String, action: AuditAction, targetType: String?, targetId: UUID?, detail: String?, ip: String?)` — `id: UUID?`, `createdAt: OffsetDateTime`.
  - `AdminAuditLogRepository : JpaRepository<AdminAuditLog, UUID>` with `findAllByOrderByCreatedAtDesc(pageable): Page<AdminAuditLog>`.

- [ ] **Step 1: Flyway 마이그레이션 작성**

`V18__admin_audit_logs.sql`:

```sql
-- 관리자 감사 로그. 관리자(role=ADMIN)가 수행한 변경 작업을 불변 기록으로 남긴다.
CREATE TABLE admin_audit_logs (
    id          UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    admin_id    UUID         NOT NULL REFERENCES users(id),
    admin_email VARCHAR(255) NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(30),
    target_id   UUID,
    detail      JSONB,
    ip          VARCHAR(45),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_admin_audit_logs_created_at ON admin_audit_logs(created_at DESC);
CREATE INDEX idx_admin_audit_logs_admin_id   ON admin_audit_logs(admin_id);
CREATE INDEX idx_admin_audit_logs_action     ON admin_audit_logs(action);

COMMENT ON TABLE  admin_audit_logs            IS '관리자 변경 작업 감사 로그(불변).';
COMMENT ON COLUMN admin_audit_logs.admin_email IS '수행 관리자 이메일 스냅샷(대상 삭제돼도 추적 유지).';
COMMENT ON COLUMN admin_audit_logs.detail      IS 'before/after 등 상세(JSON).';
```

- [ ] **Step 2: 엔티티/enum/리포지토리 작성**

`AuditAction.kt`:

```kotlin
package com.neulbom.nook.api.domain.admin

/** 감사 로그에 기록되는 관리자 행위 종류. DB에는 name()이 문자열로 저장된다. */
enum class AuditAction {
    USER_ROLE_CHANGE,
    USER_SUSPEND,
    USER_ACTIVATE,
    USER_DELETE,
    USER_PASSWORD_RESET,
    DEVICE_PROVISION,
    ADMIN_LOGIN,
}
```

`AdminAuditLog.kt`:

```kotlin
package com.neulbom.nook.api.domain.admin

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 관리자 감사 로그 엔티티(불변). 생성만 하고 수정하지 않는다.
 */
@Entity
@Table(name = "admin_audit_logs")
class AdminAuditLog(
    @Column(name = "admin_id", nullable = false)
    val adminId: UUID,

    @Column(name = "admin_email", nullable = false)
    val adminEmail: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    val action: AuditAction,

    @Column(name = "target_type", length = 30)
    val targetType: String? = null,

    @Column(name = "target_id")
    val targetId: UUID? = null,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    val detail: String? = null,

    @Column(length = 45)
    val ip: String? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    val id: UUID? = null

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: OffsetDateTime = OffsetDateTime.now()
}
```

`AdminAuditLogRepository.kt`:

```kotlin
package com.neulbom.nook.api.domain.admin

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface AdminAuditLogRepository : JpaRepository<AdminAuditLog, UUID> {
    fun findAllByOrderByCreatedAtDesc(pageable: Pageable): Page<AdminAuditLog>
}
```

- [ ] **Step 3: 리포지토리 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import java.util.UUID

/**
 * 감사 로그가 저장되고 최신순으로 조회되는지, JSONB detail이 왕복되는지 검증한다.
 */
class AdminAuditLogRepositoryTest : AbstractIntegrationTest() {

    @Autowired private lateinit var repository: AdminAuditLogRepository

    @Test
    fun `감사 로그를 저장하고 최신순 조회로 되찾는다`() {
        val adminId = UUID.randomUUID()
        val targetId = UUID.randomUUID()
        repository.save(
            AdminAuditLog(
                adminId = adminId,
                adminEmail = "admin@nook.com",
                action = AuditAction.USER_ROLE_CHANGE,
                targetType = "USER",
                targetId = targetId,
                detail = """{"before":"USER","after":"ADMIN"}""",
                ip = "127.0.0.1",
            ),
        )

        // DB가 테스트 간 공유될 수 있으므로 전체 개수 대신 방금 저장한 레코드를 특정해 검증한다.
        val page = repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100))
        val log = page.content.first { it.targetId == targetId }

        assertEquals(AuditAction.USER_ROLE_CHANGE, log.action)
        assertEquals(adminId, log.adminId)
        assertEquals("""{"before":"USER","after":"ADMIN"}""", log.detail)
    }
}
```

- [ ] **Step 4: 테스트 실행 → 통과 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.domain.admin.AdminAuditLogRepositoryTest"`
Expected: PASS. (Flyway가 V18을 적용하고, JSONB 매핑이 왕복된다.)

- [ ] **Step 5: 커밋 (타스님 컨펌 후)**

```bash
git add src/main/resources/db/migration/V18__admin_audit_logs.sql \
        src/main/kotlin/com/neulbom/nook/api/domain/admin/ \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditLogRepositoryTest.kt
git commit -m "feat(admin): 감사 로그 테이블(V18) + 엔티티/리포지토리"
```

---

### Task 4: 감사 기록 서비스

**Files:**
- Create: `src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditService.kt`
- Test(integration): `src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditServiceTest.kt`

**Interfaces:**
- Consumes: `AdminAuditLogRepository`, `AuditAction`, `AdminAuditLog`.
- Produces: `AdminAuditService.record(adminId: UUID, adminEmail: String, action: AuditAction, targetType: String? = null, targetId: UUID? = null, detail: String? = null, ip: String? = null)` — 감사 로그 1건 저장. Plan 2의 관리자 API가 호출한다.

- [ ] **Step 1: 서비스 통합 테스트 작성**

```kotlin
package com.neulbom.nook.api.domain.admin

import com.neulbom.nook.api.support.AbstractIntegrationTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import java.util.UUID

class AdminAuditServiceTest : AbstractIntegrationTest() {

    @Autowired private lateinit var auditService: AdminAuditService
    @Autowired private lateinit var repository: AdminAuditLogRepository

    @Test
    fun `record 는 감사 로그 1건을 저장한다`() {
        val targetId = UUID.randomUUID()
        auditService.record(
            adminId = UUID.randomUUID(),
            adminEmail = "admin@nook.com",
            action = AuditAction.USER_SUSPEND,
            targetType = "USER",
            targetId = targetId,
            detail = """{"reason":"test"}""",
            ip = "10.0.0.1",
        )

        // DB가 테스트 간 공유될 수 있으므로 방금 기록한 레코드를 특정해 검증한다.
        val page = repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 100))
        val log = page.content.first { it.targetId == targetId }
        assertEquals(AuditAction.USER_SUSPEND, log.action)
    }
}
```

- [ ] **Step 2: 테스트 실행 → 컴파일 실패 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.domain.admin.AdminAuditServiceTest"`
Expected: 컴파일 실패 — `AdminAuditService` 없음.

- [ ] **Step 3: 서비스 구현**

`AdminAuditService.kt`:

```kotlin
package com.neulbom.nook.api.domain.admin

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * 관리자 변경 작업을 감사 로그로 기록한다. Plan 2의 관리자 API가 각 변경 직후 호출한다.
 */
@Service
class AdminAuditService(
    private val repository: AdminAuditLogRepository,
) {
    @Transactional
    fun record(
        adminId: UUID,
        adminEmail: String,
        action: AuditAction,
        targetType: String? = null,
        targetId: UUID? = null,
        detail: String? = null,
        ip: String? = null,
    ) {
        repository.save(
            AdminAuditLog(
                adminId = adminId,
                adminEmail = adminEmail,
                action = action,
                targetType = targetType,
                targetId = targetId,
                detail = detail,
                ip = ip,
            ),
        )
    }
}
```

- [ ] **Step 4: 테스트 실행 → 통과 확인**

Run: `./gradlew test --tests "com.neulbom.nook.api.domain.admin.AdminAuditServiceTest"`
Expected: PASS.

- [ ] **Step 5: 전체 테스트로 회귀 확인**

Run: `./gradlew test`
Expected: 전체 PASS. RoleHierarchy 변경이 기존 인가 테스트를 깨지 않았는지 확인.

- [ ] **Step 6: 커밋 (타스님 컨펌 후)**

```bash
git add src/main/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditService.kt \
        src/test/kotlin/com/neulbom/nook/api/domain/admin/AdminAuditServiceTest.kt
git commit -m "feat(admin): 감사 기록 서비스(AdminAuditService.record)"
```

---

## Plan 1 완료 기준

- role=ADMIN 계정이 로그인되고 일반 API(`/users/me`)와 관리자 API에 모두 접근 가능(RoleHierarchy).
- 정지(is_active=false) 계정은 로그인 403(`ACCOUNT_SUSPENDED`).
- `admin_audit_logs` 테이블과 `AdminAuditService.record(...)`가 준비됨(Plan 2가 사용).
- `./gradlew test` 전체 통과.

## 다음 계획

- **Plan 2 — 백엔드 관리자 API + 하드닝:** `/admin/stats`, `/admin/users*`, `/admin/devices`, `/admin/provisionings`, `/admin/audit-logs`, `/auth/verify-password`; 각 변경에 `AdminAuditService.record` 연결; 로그인 실패 잠금, 관리자 짧은 세션.
- **Plan 3 — 프론트 관리자 패널:** `/admin/login` + `AdminLayout` + 대시보드/사용자/기기/감사 화면.
