# 관리자 패널 개발 — 인수인계(HANDOFF)

> 다른 Claude 세션이 이 문서만 읽고 이어서 진행할 수 있도록 정리한 기록.
> 마지막 갱신: 2026-07-25, Task 2 구현 커밋 직후(리뷰 대기 중).

## 0. 지금 한 줄 요약

늘봄(Nook) 서비스에 **관리자 패널**을 처음부터 개발 중. 백엔드(Kotlin/Spring Boot, repo `neulbom-nook-api`)
Plan 1을 SDD(subagent-driven-development)로 태스크별 구현 중. **Task 1 완료·리뷰통과, Task 2 구현·커밋 완료(리뷰 대기).**

## 1. 왜 이 작업을 하는가 (배경)

- 기존: 사용자로 가입 후 DB에서 `users.role`을 `ADMIN`으로 UPDATE하면 관리자가 되는 구조.
- 문제: role=ADMIN으로 바꾸니 **로그인이 깨졌다.** 원인 = Spring Security에 RoleHierarchy가 없어
  ADMIN이 ROLE_USER를 상속받지 못함 → 로그인 직후 `GET /users/me`가 403 → 로그인 실패처럼 보임.
- 그래서 관리자 패널을 체계적으로 재설계: 전용 로그인 + 전용 섹션 + 4기능(대시보드/사용자관리/기기·프로비저닝/감사로그)
  + 비밀번호 강제 초기화 + 보안 하드닝.

## 2. 설계·계획 문서 위치 (정본)

- 설계(spec): `neulbom-nook-web/docs/superpowers/specs/2026-07-25-admin-panel-design.md`
  (프론트 repo에 있음. 경로: `D:\workspace\neulbom-web\neulbom-nook-web\...`)
- 계획(plan) Plan 1: `neulbom-nook-api/docs/superpowers/plans/2026-07-25-admin-panel-backend-core.md`
- Plan 2 / Plan 3: **아직 미작성.** (Plan 2 = 관리자 API + 하드닝, Plan 3 = 프론트 관리자 패널)

## 3. 저장소 / 환경 (매우 중요)

- 백엔드 repo: `D:\workspace\neulbom-api\neulbom-nook-api` (git repo, 브랜치 **dev**).
- 프론트 repo: `D:\workspace\neulbom-web\neulbom-nook-web` (git repo, 세션 기본 cwd는 그 상위 `neulbom-web`이라 git 아님 — 하위로 들어가야 함).
- Java 21 있음, JAVA_HOME 설정됨 → `./gradlew` 사용 가능.
- **로컬에 Docker 없음** → Testcontainers 통합 테스트 **로컬 실행 불가**.
- CI(`.github/workflows/deploy.yml`)는 **main 푸시에서만** 돌고 `./gradlew clean build -x test`로 **테스트를 건너뛰고 EC2 배포**함. 즉 CI로 테스트 검증 안 됨.
- 백엔드 실제 실행환경 = EC2의 docker-compose(운영). 지금은 테스트베드(사용자 없음).

## 4. 검증 전략 (합의됨)

로컬 게이트가 약하므로 아래로 나눠 검증한다:
1. **로컬(태스크별 커밋 게이트):** `./gradlew compileKotlin compileTestKotlin` 통과 + Docker 불필요 단위테스트 통과.
   통합테스트(Testcontainers)는 **파일로 작성만 하고 실행하지 않음** — 각 커밋/보고에 "통합테스트 미실행(로컬 Docker 없음)" 명시.
2. **배포 후 URL 검증(핵심):** Plan 1 완료 → 사용자가 main 병합/배포 → 배포된 API를 HTTPS로 검증
   (관리자 로그인 200 / 정지계정 403 ACCOUNT_SUSPENDED / USER 토큰으로 `/admin/**` 403).
   **API 공개 base URL은 아직 사용자에게 못 받음 — 받으면 여기 기록할 것.**
3. **(선택) EC2에서 `./gradlew test`** — Docker 있으니 통합테스트 풀실행. 강제 아님. SSH는 사용자만(내가 접근 금지).

## 5. 사용자(타스님) 선호 / 규칙

- 커밋: 태스크 하나 끝나면 **커밋하고 진행**(사용자가 per-task 커밋 승인함). 단 **push는 하지 않음**(배포는 사용자가 결정).
- **main 직접 push 금지**(운영 자동배포). 작업은 dev.
- 이모지 금지(코드/커밋/UI). UI 아이콘은 `<Icon>` 컴포넌트만(프론트).
- 서버 SSH 접근은 위험하다고 하여 사용 안 함 — 검증은 URL 방식 우선.
- 방식: 내가 "총괄"로 서브에이전트(팀)에 태스크를 맡기고 리뷰, 다 되면 커밋 후 사용자에게 보고.
- 가독성: 실사용자에 5·60대 어르신 포함(프론트 작업 시 11px 미만 금지 등 — Plan 3에서 적용).

## 6. SDD 실행 방법 (이어받는 법)

스킬: `superpowers:subagent-driven-development` (base:
`C:\Users\win64\.claude\plugins\cache\claude-plugins-official\superpowers\6.2.0\skills\subagent-driven-development`)
스크립트는 백엔드 repo 안에서 실행해야 함(`cd`).

- 워크스페이스: `neulbom-nook-api/.superpowers/sdd/2026-07-25-admin-panel-backend-core/` (git-ignored 스크래치)
- 원장(정본 복구맵): 위 폴더 `progress.md` — 첫 줄이 plan 파일명, `Task N: complete` 줄이 있으면 그 태스크는 끝난 것.
- 태스크 브리프 추출: `bash <SKILL>/scripts/task-brief <plan> N` → `task-N-brief.md`
- 리뷰 패키지(diff): `bash <SKILL>/scripts/review-package <plan> BASE HEAD` → diff 파일 경로 출력
- 루프: 구현자 서브에이전트 dispatch(브리프+리포트경로 전달) → DONE이면 review-package → 태스크 리뷰어 dispatch
  → spec✅+품질승인이면 원장에 complete 기록 → 다음 태스크. (모델: 구현자는 대개 sonnet, 리뷰어 sonnet.)
- 구현자에겐 항상 위 4장 "로컬 게이트 + 통합테스트 미실행" 지침을 넣을 것.

## 7. 진행 현황 (커밋 해시)

- BASE(작업 시작 전 HEAD): `a9514b3`
- **Task 1 — RoleHierarchy(로그인 복구): 완료·리뷰통과.** commit `59bd0d9`.
  SecurityConfig에 `roleHierarchy()` 빈(`"ROLE_ADMIN > ROLE_USER"`) + 단위/통합 테스트. 단위테스트 1/1 PASS.
- **Task 2 — 계정 정지(is_active) 매핑 + 로그인 차단: 완료·리뷰통과.** commit `9050f43`.
  User.isActive 매핑, AuthService.login에 정지 검사(403 ACCOUNT_SUSPENDED), LoginSuspendedIntegrationTest 작성(미실행). 컴파일 통과.
  Minor(deferred): login KDoc @throws에 ACCOUNT_SUSPENDED 미기재 — 최종리뷰 때 처리.
- **Task 3 — 감사 로그 테이블(V18)+엔티티/리포: 완료·리뷰통과.** commit `2eacb54`.
- **Task 4 — 감사 기록 서비스 AdminAuditService.record: 완료·리뷰통과.** commit `7e143a8`.
- **Plan 1 최종 전체리뷰 → CHANGES REQUESTED → 수정 완료.** commit `adbe440`.
  - 최종리뷰가 잡은 CRITICAL: `users.is_active` 컬럼이 실제로 없었음(plan 전제 오류 — V1의 is_active는 devices 것). prod/test가 ddl-auto: validate라 배포 시 부팅/테스트 전부 깨졌을 것. → **V19__add_users_is_active.sql** 추가로 해결.
  - IMPORTANT: 감사 테스트 jsonb 문자열 동등비교 → Jackson 시맨틱 비교로 수정.
  - MINOR: login KDoc @throws 보완.
- **Plan 1 = COMPLETE.** 커밋 범위 `a9514b3..adbe440` (5커밋). 로컬은 컴파일만 검증 — 통합테스트/마이그레이션 실행은 미실행.

### Plan 1 이후 반드시 할 것 (배포 & 검증)
1. **배포:** dev → main 병합(또는 사용자 결정) → GitHub Actions → EC2. (main 푸시 = 운영배포, 테스트 스킵됨. 테스트베드라 OK.)
2. **URL 검증(서버 접근 없이):** 배포된 API에 curl로 — ①관리자 로그인 200 ②정지계정 로그인 403 ACCOUNT_SUSPENDED ③USER 토큰으로 /admin/** 403. (API base URL 사용자에게 받아야 함 — 아직 미수령)
3. **(선택) EC2에서 `./gradlew test`** — Docker 있으니 통합테스트 풀실행.

### Plan 2에서 반드시 처리할 것 (최종리뷰가 남긴 숙제)
- `AuthService.refresh()`에 isActive 가드 추가 + 관리자 정지 시 해당 유저 refresh 토큰 폐기(`refreshTokenRepository.deleteAllByUserId`). 안 그러면 이미 로그인된 정지 대상이 refresh로 무한 연장 가능.
- 각 관리자 변경 API에 `AdminAuditService.record(...)` 실제 배선(현재 호출부 없음 — Plan 1에선 정상).
- 하드 삭제 도입 시 `admin_audit_logs.admin_id` FK 재검토.

## Plan 2 — 사용자 관리 API + 감사 + 정지보안 (COMPLETE, 커밋 adbe440..c8f9346)

계획: `docs/superpowers/plans/2026-07-25-admin-panel-api-users.md`. 6태스크 전부 구현·리뷰·최종리뷰(수정 후)까지 클린. 로컬 컴파일만 검증 — 배포 후 URL 검증 필요.
- 정지계정 refresh 차단 / `POST /auth/verify-password`(재인증) / `GET /admin/users`(검색·페이징)·`/{id}` / `PATCH /{id}/role` / `PATCH /{id}/status`(정지 시 세션폐기) / `DELETE /{id}`(소프트) / `POST /{id}/password-reset`(임시비번 1회노출). 각 변경은 감사로그 기록.

### Plan 2 필수 후속작업 (최종리뷰가 남김)
- **[Important] 마지막 관리자 잠금 방어 — DONE (Task 7+8, 커밋 4b9cf4b,1eefcad).** self-가드 방식: 관리자는 자기 role변경/정지/삭제 불가(SELF_FORBIDDEN 409) + 관리자는 소비자 회원탈퇴 불가(ADMIN_CANNOT_WITHDRAW 409). 마지막 관리자를 없애려면 본인이 본인을 없애야 하므로 self만 막으면 0명 도달 불가. **이 2커밋은 c8f9346 이후라 후속 배포 필요.**
- **[Plan 4] 하드닝:** 로그인 실패 잠금, 관리자 짧은 세션(access token 만료 단축 — 정지/삭제 후 access 잔존 완화), verify-password/password-reset 레이트리밋.
- [Minor] 멱등 감사 중복 / 감사 detail JSON 문자열조립 — 여유 시.

### SSO/소셜 로그인 포워드 노트 (사용자 계획: 카카오/구글/네이버)
- 무료: 구글·카카오·네이버. 애플은 개발자계정 연 $99. 인스타는 인증 제공자로 부적합(Meta Basic Display 2024 종료).
- **주의:** SSO 붙이면 소셜 전용 계정은 비밀번호가 없음 → `verify-password`·비번 강제초기화가 안 통함. 그때 "비번 보유 계정만" 가드 필요.

## 전체 남은 로드맵
- [ ] Plan 2 배포 + URL 검증 (사용자 배포, 나는 curl 세트 제공/실행)
- [ ] Plan 2 후속: 마지막 관리자 보호 가드 (위 [Important])
- [ ] Plan 3 — 관리자 조회 API: `/admin/stats`, `/admin/devices`(전체), `/admin/provisionings`, `/admin/audit-logs`(감사 조회)
- [ ] Plan 4 — 하드닝: 로그인 실패 잠금, 관리자 짧은 세션, 레이트리밋
- [ ] Plan 5~ — 프론트 관리자 패널: `/admin/login` + AdminLayout(사이드바) + 대시보드/사용자/기기/감사 화면 (데스크톱, CSS Modules, 11px 금지)

## 8. 남은 작업 (To-Do)

Plan 1 (백엔드 보안 코어):
- [ ] **Task 2 리뷰** (지금 여기서 이어서). 통과 시 원장에 `Task 2: complete (59bd0d9..9050f43, review clean)`.
- [ ] **Task 3** — 감사 로그 테이블 `V18__admin_audit_logs.sql` + `AdminAuditLog` 엔티티 + `AuditAction` enum + `AdminAuditLogRepository` + 리포지토리 통합테스트(미실행). 로컬 게이트=컴파일. (BASE=Task2 HEAD)
- [ ] **Task 4** — `AdminAuditService.record(...)` + 통합테스트(미실행). 로컬 게이트=컴파일. 마지막에 `./gradlew test`는 Docker 없어 스킵.
- [ ] **Plan 1 최종 리뷰**(whole-branch, 가장 유능한 모델) → 사용자 보고.

이후:
- [ ] **Plan 2 작성 & 실행** — 관리자 API(`/admin/stats`,`/admin/users*`,`/admin/devices`,`/admin/provisionings`,`/admin/audit-logs`,`/auth/verify-password`) + 각 변경에 감사기록 연결 + 하드닝(로그인 실패 잠금, 관리자 짧은 세션). 비밀번호 강제 초기화 포함.
- [ ] **Plan 3 작성 & 실행** — 프론트 `/admin/login` + `AdminLayout`(사이드바) + 대시보드/사용자/기기/감사 화면. 데스크톱 우선, CSS Modules, DESIGN.md 토큰, 11px 금지.
- [ ] **배포 + URL 검증** (사용자가 배포, 나는 curl 세트 제공/실행).

## 9. 주의점 / 함정

- 세션 기본 cwd(`neulbom-web`)는 git repo가 아님 → 백엔드 명령은 반드시 `cd /d/workspace/neulbom-api/neulbom-nook-api`.
- review-package의 BASE는 "그 태스크 구현자 dispatch 직전 HEAD" — `HEAD~1` 쓰지 말 것(멀티커밋 누락).
- 원장 폴더는 git-ignored라 `git clean -fdx` 시 사라짐. 사라지면 `git log`로 복구(커밋 메시지가 태스크별로 명확).
- 통합테스트가 "미실행"이라고 리뷰어가 flag하면 gap 아님(4장 전략) — 총괄이 판정. 단 구현자/리뷰어에게 "flag하지 말라"고 지시하진 말 것(사후 판정).
