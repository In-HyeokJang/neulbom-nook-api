# ADMIN 로그인 활성화 — JWT role 전파 설계

- 작성일: 2026-07-25
- 대상 repo: neulbom-nook-api (백엔드). neulbom-nook-web은 코드 변경 없음.
- 브랜치: dev

## 1. 배경 / 문제

관리자 기능(`/api/v1/admin/**`, 기기 사전 발급)은 `SecurityConfig`에서 `hasRole("ADMIN")`으로
게이트돼 있고, 프론트도 `user.role === 'ADMIN'`으로 진입점을 노출한다. 그러나 **role이 요청
시점의 인증 컨텍스트에 전혀 전달되지 않는다.**

- `JwtAuthenticationFilter`가 모든 로그인 유저에게 `ROLE_USER`를 **하드코딩**한다.
- Access token(`JwtTokenProvider`)은 subject(userId)만 담고 role claim이 없다.

결과: `UPDATE users SET role='ADMIN'` 을 해도 `/api/v1/admin/**` 은 계속 403. DB 플래그만으로는
관리자가 될 수 없다. (`docs/daily/2026-07-20.md`의 "ADMIN 계정 부여" 미완 TODO의 실제 원인.)

## 2. 목표 / 비목표

- 목표: 전용 관리자 계정으로 로그인하면 관리자 API/화면에 접근 가능.
- 비목표: 역할 관리 UI, 다중 role, 권한 세분화, 감사 로그. (베타 · 1인 관리자 범위)

## 3. 결정

- 방식: **JWT access token에 role claim을 심는다.** (대안: 필터에서 매 요청 DB 조회 — 반려.
  현재 무상태 필터 구조를 유지하고 per-request DB 조회를 피하기 위함.)
- 승격 대상: **전용 관리자 계정 신규.** 일반 사용자 계정과 분리.

## 4. 변경 상세 (백엔드 3파일)

### 4-1. JwtTokenProvider
- `createAccessToken(userId: UUID, role: String = "USER")` — access token 빌드 시 `role` claim 추가.
  기존 호출부(테스트 포함) 호환 위해 기본값 `"USER"`.
- `getRole(token: String): String` — role claim 반환, 없으면 `"USER"`.
- refresh token은 role 불필요(필터가 검사하는 건 access token뿐) → `createRefreshToken` 무변경.

### 4-2. JwtAuthenticationFilter
- 하드코딩 `SimpleGrantedAuthority("ROLE_USER")` 제거.
- `val role = jwtTokenProvider.getRole(token)` → `SimpleGrantedAuthority("ROLE_$role")` 부여.

### 4-3. AuthService.issueTokens
- `createAccessToken(userId)` → `createAccessToken(userId, user.role)`.
- login·refresh 공통 경로라 한 곳 수정으로 둘 다 커버.

## 5. DB (배포 prod, EC2) — DBA 절차

배포 사이트에서 전용 이메일로 회원가입 후, prod DB에 1회:

```sql
UPDATE users SET role = 'ADMIN', updated_at = NOW()
 WHERE email = '<관리자 이메일>' AND role <> 'ADMIN';
-- 반영 확인
SELECT email, role FROM users WHERE email = '<관리자 이메일>';
```

멱등: `role <> 'ADMIN'` 가드로 재실행해도 안전. 마이그레이션(V-파일) 아님 — 운영 데이터 조작이므로
seed가 아니라 수동 실행.

## 6. 안전성 / 엣지

- **구토큰 폴백:** role claim 없는 기존 토큰 → `getRole`이 `"USER"` 반환. 배포 직후 기발급 토큰은
  관리자가 조용히 열리는 게 아니라 USER로 막힌다(안전한 방향).
- **승격 반영 시점:** access token 만료(30분) 후 refresh 시 `issueTokens`가 최신 `user.role`로
  재발급 → 자동 반영. 즉시 원하면 재로그인 1회.
- **권한 상승 경로:** role은 서버가 DB 기준으로만 토큰에 심는다. 클라이언트가 role을 주입할 통로 없음.

## 7. 검증

### 자동 (커밋 전, 로컬 실행 가능)
- 유닛: `JwtTokenProviderTest` — role claim이 실리고 `getRole`이 읽는지, 기본값 USER.
- 유닛: 필터 authority 테스트 — ADMIN 토큰 → `ROLE_ADMIN`, role 없는 토큰 → `ROLE_USER`.
- `./gradlew test` (유닛). 통합 테스트(Testcontainers)는 Docker 필요 → **CI에서만**.

### 수동 (push→EC2 배포 후, 담당자)
1. 배포 사이트에서 전용 관리자 이메일로 회원가입.
2. §5 SQL로 role=ADMIN 승격.
3. 재로그인 → 설정 화면에 "기기 사전 발급" 진입점이 뜨는지(실제 브라우저).
4. `/admin/devices`에서 실제로 배치 생성 성공하는지. USER 계정으론 진입점 미노출 + 직접 접근 시 튕김.

> curl 200은 브라우저 동작의 증거가 아님 — 3·4는 실제 클라이언트로 확인.

## 8. 배포 순서 주의

- api는 **main push에서만** 배포 + test 돌리는 CI 없음(`build -x test`) → dev에서 검증 후 main 머지,
  EC2 재기동으로 반영.
- 이번 변경은 코드만(마이그레이션 아님)이라 V-migration 부팅 리스크 없음.
- role UPDATE는 배포 완료 후 prod DB에 1회.

## 9. 인수 기준 (PM)

- [ ] 유닛 테스트 통과(로컬).
- [ ] ADMIN 토큰으로 `/admin/devices` 접근 가능, USER 토큰으론 403.
- [ ] 전용 관리자 계정 재로그인 후 관리자 화면 실제 동작(브라우저).
- [ ] 일반 사용자 경험 무변화(기존 USER 흐름 회귀 없음).
