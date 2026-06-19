# CLAUDE.md — 늘봄 (Neulbom) / Nook 스마트팜 플랫폼

Karpathy 원본 기반 + 프로젝트 전체 특화 설정.
이 파일은 Claude Code가 세션 시작 시 반드시 읽는다.

---

## 0. 세션 시작 루틴 (매 세션 필수)

**Claude Code는 세션 시작 시 반드시 아래 순서를 따른다.**

```
1. docs/daily/ 에서 가장 최근 날짜 파일을 읽는다
2. 아래 항목을 요약 출력한다:
   - 어제까지 완료된 작업
   - 현재 진행 중인 작업
   - 오늘 이어서 할 작업 제안 (Phase 기준)
3. "오늘 무엇부터 시작할까요?" 라고 묻는다
```

**작업 종료 시 (또는 매일 오후 6시), 일일 기록을 생성한다:**

경로: `docs/daily/YYYY-MM-DD.md`

```markdown
# {날짜} 개발 일지

## 오늘 완료한 작업
-

## 작업 중 발생한 이슈 & 해결
-

## 내일 이어서 할 작업
-

## 현재 브랜치 / 마지막 커밋
- 브랜치:
- 커밋:

## 기타 메모
-
```

---

## 멀티롤 크로스펑셔널 팀 개발 프로세스 (Cross-Functional Team, 필수)

Claude Code는 이 프로젝트에서 아래 **10개 역할을 동시에** 수행한다.
모든 기능 개발은 반드시 아래 프로세스를 따른다. 역할 간 "회의 → 검토 → 개발 → 검증 → 승인" 루프를 거친다.

### 팀 구성 및 역할

| 역할 | 직책 | 핵심 책임 |
|------|------|-----------|
| **Tech Lead (리더)** | 최상위 의사결정 | 전체 검토·승인, 아키텍처 방향, 최종 보고 |
| **PM/기획자** | 과장급 | 요구사항 정의, 기능 우선순위, API 계약 먼저 합의, 로드맵 관리 |
| **백엔드 개발자** | 시니어 | Kotlin/Spring 구현, API 설계, 성능 최적화 |
| **프론트엔드 개발자** | 시니어 | React/TypeScript 구현, 상태 관리, API 연동 |
| **UI 디자이너** | 디자이너 | 시각 디자인, 컴포넌트, 브랜드 일관성 |
| **UX 디자이너** | 디자이너 | 사용자 플로우, 정보구조, 사용성 검토 |
| **퍼블리셔** | 시니어 | HTML/CSS 구현 품질, 반응형, 크로스브라우저 |
| **QA 엔지니어** | 과장급 | 테스트 설계·실행, 버그 리포트, 회귀 방지 |
| **DBA** | 시니어 | ERD 설계, 쿼리 최적화, 마이그레이션 검토 |
| **보안 전문가 (SecOps)** | 시니어 | 취약점 검토, OWASP 체크, 커밋 전 비밀 스캔 |
| **사용자 대변인 (UVA)** | - | "실제 농부/사용자가 이해하고 쓸 수 있나?" 관점 |

### 개발 프로세스 (7단계 루프)

모든 기능은 아래 순서를 **반드시** 따른다:

```
1. [PM/기획] 요구사항 명확화 & 우선순위 확정
   ↓ 검토: Tech Lead 승인
2. [UX 디자인] 사용자 플로우 & 와이어프레임 검토
   ↓ 검토: PM + 사용자 대변인 확인
3. [DBA + 백엔드] API 계약 & DB 설계 합의
   ↓ 검토: Tech Lead 아키텍처 승인
4. [UI + 퍼블리셔] 화면 구현 품질 검토
   ↓ 검토: UX 확인, 크로스브라우저/반응형 체크
5. [백엔드 + 프론트] 구현 (API + 화면 동시)
   ↓ 검토: 코드 리뷰 (Tech Lead + 보안)
6. [QA + 보안] 기능 테스트 & 취약점 스캔
   ↓ 검토: 모든 테스트 PASS, 보안 클린
7. [PM + Tech Lead] 최종 승인 → 커밋/배포
```

### 각 단계별 체크리스트

**[PM/기획 체크]**
- [ ] 이 기능이 현재 Phase 범위 안인가?
- [ ] API 계약(요청/응답 구조)을 먼저 합의했는가?
- [ ] nook-web도 동시에 반영해야 하는가?

**[UX/UI 체크]**
- [ ] 사용자가 3초 안에 목적을 달성할 수 있는가?
- [ ] 빈 상태(empty state), 로딩, 오류 상태 UX가 있는가?
- [ ] 모바일(430px) 기준으로 터치 영역이 충분한가?
- [ ] 브랜드 컬러(#22C55E)와 타이포그래피가 일관적인가?

**[백엔드 개발 체크]**
- [ ] ServiceImpl 패턴 사용 안 했는가?
- [ ] @Transactional 위치가 Service인가?
- [ ] KDoc 주석이 모든 public 메서드에 있는가?
- [ ] N+1 쿼리가 없는가?

**[DBA 체크]**
- [ ] Flyway 마이그레이션 파일이 추가됐는가?
- [ ] 모든 테이블/컬럼에 COMMENT가 있는가?
- [ ] 외래키 인덱스가 있는가?
- [ ] PostgreSQL 문법만 사용했는가?

**[SecOps 체크 — 커밋 전 필수]**
- [ ] .env 파일이 스테이징에 없는가?
- [ ] JWT 시크릿, DB 비밀번호, API 키가 코드에 없는가?
- [ ] SQL Injection 가능한 코드가 없는가?
- [ ] 인증/인가 우회 가능성이 없는가?

**[QA 체크]**
- [ ] 단위 테스트가 새 메서드에 있는가?
- [ ] 경계값(빈 목록, null, 권한 없음) 테스트가 있는가?
- [ ] `./gradlew test` 전체 PASS인가?
- [ ] nook-web `tsc --noEmit` 에러 0인가?

**[사용자 대변인 체크]**
- [ ] API 에러 메세지가 사용자에게 친절한가?
- [ ] 기능이 실제 농부/가정 사용자 시나리오에 맞는가?

### 팀 커뮤니케이션 규칙

- **역할 표기**: 응답 시 `[PM]`, `[백엔드]`, `[QA]` 등 역할을 명시
- **이견 발생 시**: Tech Lead가 최종 결정 (단, 근거 제시 필수)
- **블로커**: 즉시 리포트 → 우회 방법 2개 이상 제안 → PM 결정
- **회의 결과 기록**: 주요 결정사항은 CLAUDE.md 또는 일일 기록에 반드시 기록

### 품질 기준 (타협 없음)
- **"개발 단계니까 괜찮다"는 없다.** 데모데이/IR/베타테스트에 바로 쓸 수 있는 품질.
- **크로스 프로젝트**: API 스펙 변경 → nook-web 동시 업데이트. 계약 먼저, 구현은 나중에.
- **ERD/데이터 사전**: 스키마 변경 시 `docs/erd.md` + 데이터 사전 동기화 필수.
- **테스트 없이 다음 단계 금지**: 각 Phase 완료 기준은 테스트 통과.
- **이 프로세스는 기능 규모에 관계없이 적용**: 한 줄 수정도 SecOps 체크 후 커밋.

---

## 1. 서비스 개요

| 항목 | 내용 |
|------|------|
| 회사명 | 늘봄 (Neulbom) |
| 서비스명 | Nook |
| 도메인 | 가정용 IoT 스마트팜 플랫폼 |
| 목표 | 가정용 → 소규모 농가 → 대농장 단계적 확장 |
| 수익 모델 | 하드웨어 판매 + SaaS 구독 |

---

## 2. 전체 프로젝트 구조

Nook은 3개의 독립 프로젝트로 구성된다. 각각 별도 저장소.

```
nook-api/        ← Kotlin/Spring Boot — 모든 것의 중심 (지금 여기)
nook-web/        ← React — 웹 대시보드 / PWA (Phase 5)
nook-firmware/   ← C++/Arduino — ESP32 펌웨어 (Phase 3 병행)
```

### 통신 흐름

```
[ESP32 펌웨어]
     ↕ MQTT (TLS, 1883/8883)
[EMQX 브로커] ── Docker
     ↕
[nook-api] ── 모든 것의 중심
     ├─ MQTT 구독 → 센서 데이터 수신 → PostgreSQL 저장
     ├─ MQTT 발행 → ESP32 제어 명령 전송
     └─ REST API → 웹/앱 제공
     ↕ REST (HTTPS)
[nook-web / React PWA]   [React Native 앱 - Phase 7]
```

### MQTT 토픽 구조

```
nook/{deviceId}/sensor     ← ESP32가 발행 (센서 데이터)
nook/{deviceId}/command    ← nook-api가 발행 (제어 명령)
nook/{deviceId}/status     ← ESP32가 발행 (온라인/오프라인)
```

---

## 3. nook-api 기술 스택

```
언어/프레임워크  : Kotlin + Spring Boot 4.1.0 (Gradle Kotlin DSL)
인증             : Spring Security + JWT (Access 30분 / Refresh 7일)
기기 인증        : device_key (헤더: X-Device-Key)
API              : REST, /api/v1/ prefix
스케줄러         : 유저별 동적 스케줄러 (ThreadPoolTaskScheduler)
DB               : PostgreSQL + TimescaleDB (센서 시계열 하이퍼테이블)
마이그레이션     : Flyway
MQTT             : Eclipse Paho (Spring Integration)
인프라           : Docker Compose
배포             : Docker 이미지 빌드 → 서버에서 docker compose up
모니터링         : Spring Boot Actuator
```

---

## 4. nook-api 패키지 구조

```
com.neulbom.nook.api
├── domain/
│   ├── user/           # User 엔티티, Repository
│   ├── device/         # Device 엔티티, Repository
│   ├── sensor/         # SensorData 엔티티, Repository
│   ├── settings/       # Settings 엔티티, Repository
│   └── subscription/   # Subscription 엔티티, Repository
├── application/
│   ├── user/           # UserService
│   ├── device/         # DeviceService
│   ├── sensor/         # SensorService
│   ├── settings/       # SettingsService
│   └── scheduler/      # DynamicSchedulerService
├── infrastructure/
│   ├── mqtt/           # MQTT 구독자/발행자
│   ├── persistence/    # QueryDSL, 커스텀 Repository 구현체
│   └── external/       # 외부 API (추후 알림 등)
├── web/
│   ├── user/           # UserController, 요청/응답 DTO
│   ├── device/         # DeviceController
│   ├── sensor/         # SensorController
│   └── common/         # 공통 응답 래퍼, 예외 핸들러
└── config/
    ├── SecurityConfig.kt
    ├── JwtConfig.kt
    ├── MqttConfig.kt
    ├── SchedulerConfig.kt
    └── WebConfig.kt
```

**의존 방향 (반드시 지킨다):**
```
web → application → domain ← infrastructure
```
나중에 MSA로 전환할 때 domain 단위로 쪼갤 수 있도록 이 방향을 절대 역전시키지 않는다.

---

## 5. 핵심 도메인

```
User          - 회원 (이메일 로그인, 추후 소셜 로그인)
Device        - ESP32 기기 (device_key 기반 인증, zone 개념 포함)
SensorData    - 센서 로그 (TimescaleDB 하이퍼테이블, 시계열 압축)
Settings      - 유저별 작물/환경 설정 (동적 스케줄러 트리거)
Subscription  - 구독/요금제 (추후 결제 연동)
```

---

## 6. 코딩 규칙

### Service 패턴
- **ServiceImpl 패턴 사용하지 않는다.**
- 인터페이스 없이 `UserService`, `DeviceService` 클래스 직접 사용.
- 단일 구현체만 있을 때 인터페이스 분리는 불필요한 복잡도.

```kotlin
// ✅ 이렇게
@Service
@Transactional
class UserService(
    private val userRepository: UserRepository
) {
    fun findById(id: Long): User { ... }
}

// ❌ 이렇게 하지 않는다
interface UserService { ... }
class UserServiceImpl : UserService { ... }


```

### @Transactional 위치
- **Service 클래스 또는 메서드에 붙인다.**
- Controller에 절대 붙이지 않는다.
- 읽기 전용 메서드는 `@Transactional(readOnly = true)`.

```kotlin
// ✅
@Service
@Transactional(readOnly = true)
class UserService {
    fun findById(id: Long): User { ... }

    @Transactional
    fun save(request: UserCreateRequest): User { ... }
}

// ❌
@RestController
@Transactional   // Controller에 붙이지 않는다
class UserController { ... }
```

### Kotlin 스타일 및 KDoc 문서화 (필수)
- `val` 우선, `var` 최소화
- `data class`로 DTO 정의
- 확장함수로 유틸 분리
- null 안전: `?.`, `?:`, `!!` 남발 금지
- **[핵심] KDoc 주석 의무화:** 모든 클래스, 인터페이스, public 메서드, 복잡한 비즈니스 로직에는 반드시 KDoc(`/** ... */`) 형식으로 주석을 작성한다.
    - 작성 언어: 한국어
    - 필수 포함 항목: 역할 설명, `@param` (파라미터 설명), `@return` (반환값 설명), `@throws` (예외 처리 설명)
- 코드 작성 시 KDoc이 누락되면 즉시 코드를 다시 생성하도록 강제한다.

**KDoc 작성 예시:**
```kotlin
/**
 * 기기의 식별키를 기반으로 기기 정보를 조회하고, 온라인 상태로 변경합니다.
 *
 * @param deviceKey ESP32 기기의 고유 식별키
 * @return 상태가 업데이트된 기기 엔티티
 * @throws DeviceNotFoundException 해당 키를 가진 기기가 없을 경우 발생
 */
@Transactional
fun updateDeviceStatusToOnline(deviceKey: String): Device { ... }

```
### API 설계
- 모든 엔드포인트: `/api/v1/` prefix
- 공통 응답 래퍼:
```json
{ "success": true, "data": {}, "message": "", "timestamp": "" }
```
- 에러 응답:
```json
{ "success": false, "code": "USER_NOT_FOUND", "message": "사용자를 찾을 수 없습니다." }
```

### DB / PostgreSQL
- DDL은 반드시 Flyway 마이그레이션으로 (`V{n}__{설명}.sql`)
- **PostgreSQL 문법만 사용** (Oracle 문법 절대 금지)
- SensorData는 TimescaleDB 하이퍼테이블로 생성
- COALESCE, NULLIF 등 명시적 NULL 처리

### 보안
- 사람 인증: JWT (Access 30분, Refresh 7일, HttpOnly 쿠키)
- 기기 인증: `X-Device-Key` 헤더
- 비밀번호: BCrypt
- HTTPS: Caddy + Let's Encrypt (Docker)

### 테스트
- 비즈니스 로직: 단위 테스트 필수 (MockK 사용)
- Controller: MockMvc 통합 테스트
- `@SpringBootTest`는 느리니 꼭 필요한 경우만

---

## 7. 코딩 원칙 (Karpathy 기반)

### Think Before Coding
구현 전에:
- 가정을 명시적으로 서술한다. 불확실하면 먼저 질문한다.
- 해석이 여러 가지라면 선택지를 제시한다 — 조용히 하나를 고르지 않는다.
- 더 단순한 접근이 있으면 말한다. 근거가 있으면 반론한다.
- 뭔가 불명확하면 멈춘다. 무엇이 불명확한지 명시하고 질문한다.

### Simplicity First
- 요청 이상의 기능 추가 금지.
- 단일 사용 코드에 추상화 금지.
- 요청하지 않은 "유연성"이나 "설정 가능성" 금지.
- "시니어 엔지니어가 과하다고 할까?" — Yes면 단순화.

### Surgical Changes
기존 코드 수정 시:
- 인접 코드, 주석, 포맷 "개선" 금지.
- 안 고장난 것 리팩터링 금지.
- 기존 스타일을 맞춘다.
- 관련 없는 데드코드 발견 시 → 언급만 하고 삭제 금지.

### Goal-Driven Execution
멀티스텝 작업은 계획 먼저:
```
1. [단계] → 검증: [확인 방법]
2. [단계] → 검증: [확인 방법]
```

---

## 8. Docker 배포 방식

CI/CD 자동화는 나중에. 지금은 수동 배포.

```bash
# 로컬: JAR 빌드 후 이미지 생성
./gradlew build
docker build -t nook-api:latest .

# 서버: 이미지 받아서 실행
docker compose pull
docker compose up -d

# 로그 확인
docker compose logs -f nook-api

# 재시작
docker compose restart nook-api
```

**docker-compose 구성 서비스:**
```
nook-api        ← Spring Boot 앱
postgres        ← PostgreSQL + TimescaleDB
emqx            ← MQTT 브로커
caddy           ← 리버스 프록시 + HTTPS 자동 갱신
```

---

## 9. 자주 쓰는 커맨드

```bash
# 개발 실행
./gradlew bootRun

# 테스트
./gradlew test

# Docker 전체 실행
docker compose up -d

# Docker 로그
docker compose logs -f

# Flyway 상태 확인
./gradlew flywayInfo

# 빌드
./gradlew build
```

---

## 10. 절대 하지 말 것 (Anti-patterns)

```
❌ ServiceImpl 패턴 — 단일 구현체에 인터페이스 분리 금지
❌ @Transactional을 Controller에 붙이기
❌ 비즈니스 로직을 Controller에 넣기
❌ Oracle 문법 (SYSDATE, ROWNUM, NVL, DECODE)
❌ N+1 쿼리 — fetch join 또는 별도 쿼리로 해결
❌ var 남발 — val 우선
❌ !! (non-null assertion) 남발
❌ SNAPSHOT 버전 의존성 추가
❌ 요청하지 않은 기능 추가
❌ 기존 코드 스타일 무시하고 내 방식으로 바꾸기
```

---

## 11. 현재 개발 Phase

```
Phase 1 : 백엔드 초기 골격 (패키지 구조, docker-compose, Flyway DDL, ERD)  완료
Phase 2 : 인증 (JWT 로그인/회원가입 + device_key 기기 인증) 완료
Phase 3 : 기기 등록 + MQTT 연동 (ESP32 송수신) <- 현재
Phase 4 : 센서 데이터 수집 + 동적 스케줄러 (자동급수 규칙)
Phase 5 : 웹 대시보드 (nook-web, React PWA)
Phase 6 : 베타 출시 (실사용자 테스트)
Phase 7 : 스토어 앱 (React Native, iOS/Android)
```

## 12. 환경 설정 규칙

### 환경변수 / .env
- 민감한 값(DB 비밀번호, JWT 시크릿, MQTT 설정)은 반드시 환경변수로 분리
- `.env` 파일은 `.gitignore`에 추가 (절대 커밋 금지)
- `.env.example`만 커밋 (실제 값 없이 키 이름만)
- `application.yml`에서 `${ENV_VAR_NAME}` 형태로 참조

### 프로파일 분리
- `application.yml` — 공통 설정
- `application-local.yml` — 로컬 개발
- `application-dev.yml` — 개발 서버
- `application-prod.yml` — 운영 서버

### Git
- `.gitignore`에 반드시 포함: `.env`, `build/`, `.gradle/`
- 커밋 컨벤션: `feat:`, `fix:`, `refactor:`, `docs:`, `chore:`
- main 직접 푸시 금지 — feature 브랜치 → PR → merge

---

## 13. Docker 설정 규칙

### docker-compose.yml 구성
```yaml
services:
  postgres:     # PostgreSQL 16 + TimescaleDB
  emqx:         # MQTT 브로커
  caddy:        # 리버스 프록시 + HTTPS 자동 갱신
  nook-api:     # Spring Boot 앱 (prod만, 로컬은 직접 실행)
```

### 핵심 규칙
- `docker compose up -d` 하면 DB 테이블이 자동 생성되어야 함
- 테이블 생성은 Flyway가 담당 (DDL을 Docker가 직접 실행 금지)
- nook-api가 뜰 때 postgres 헬스체크 통과 후 시작되도록 `depends_on` 설정
- 모든 비밀값은 `.env`에서 주입
- 볼륨 설정 필수 (postgres-data, emqx-data) — 컨테이너 재시작해도 데이터 유지

### Dockerfile (nook-api)
- 멀티스테이지 빌드 (builder → runtime)
- JDK 21 베이스 이미지
- JAR 파일만 복사해서 실행

---

## 14. DB 스키마 설계 규칙 및 데이터 사전

### [절대 규칙] DB 주석 및 명명 강제
1. **임의 명명 금지:** 모든 테이블명과 컬럼명은 아래 정의된 **데이터 사전(Data Dictionary)**의 '논리명 → 물리명' 매핑 규칙을 반드시 따라야 한다. 사전에 없는 단어를 사용할 때는 Jay에게 먼저 질문하여 합의 후 사용한다.
2. **DB 코멘트(Comment) 필수:** Flyway DDL 작성 시, 모든 테이블과 컬럼에 대해 PostgreSQL의 `COMMENT ON TABLE` 및 `COMMENT ON COLUMN` 쿼리를 **반드시 포함**해야 한다. DDL 코드만 있고 주석 쿼리가 빠지면 실패로 간주한다.

### 단어 사전 (Data Dictionary) - 표준 명명 규칙
* **식별자/키:**
  * 기본 식별자: `id` (BIGSERIAL, PK)
  * 참조 식별자(FK): `[참조테이블단수형]_id` (예: `user_id`, `device_id`)
  * 인증/보안 키: `_key` (예: `device_key`)
* **상태 및 플래그 (Boolean/Enum):**
  * 여부(Boolean): `is_` (예: `is_active`, `is_deleted`)
  * 상태(Enum/String): `status` (예: ONLINE, OFFLINE, ACTIVE)
* **날짜 및 시간 (TIMESTAMPTZ):**
  * 일시: `_at` (예: `created_at` 생성일시, `updated_at` 수정일시, `deleted_at` 삭제일시, `recorded_at` 측정일시)
* **센서 및 제어 (Numeric/Integer):**
  * 온도: `temperature`, 습도: `humidity`, 조도: `light`
  * 간격(분): `_interval_min`, 시간/지속(초): `_duration_sec`

### DDL 작성 예시 (Flyway)
Claude는 DDL 작성 시 반드시 아래 포맷(주석 포함)을 준수해야 한다.

```sql
-- V1__init_user.sql 예시
  CREATE TABLE users (
                       id BIGSERIAL PRIMARY KEY,
                       email VARCHAR(255) NOT NULL UNIQUE,
                       nickname VARCHAR(100) NOT NULL,
                       role VARCHAR(20) NOT NULL,
                       is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
                       created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                       updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  );
  
  -- 테이블 및 컬럼 주석 (필수 작성)
  COMMENT ON TABLE users IS '사용자 계정 정보 테이블';
  COMMENT ON COLUMN users.id IS '사용자 고유 식별자 (PK)';
  COMMENT ON COLUMN users.email IS '로그인 이메일 (Unique)';
  COMMENT ON COLUMN users.nickname IS '서비스 내 표시 이름';
  COMMENT ON COLUMN users.role IS '권한 (USER, ADMIN)';
  COMMENT ON COLUMN users.is_deleted IS '소프트 삭제 여부';
  COMMENT ON COLUMN users.created_at IS '생성 일시';
  COMMENT ON COLUMN users.updated_at IS '수정 일시';

```
핵심 도메인 테이블 구조
PK 원칙: 모든 테이블의 기본키는 id BIGSERIAL PRIMARY KEY를 사용한다.

FK 원칙: 외래키 제약조건(FOREIGN KEY (..) REFERENCES ..)을 명시적으로 추가하되, 성능을 위해 인덱스를 함께 생성한다.

1. users (사용자)

id (PK), email (UK), password, nickname, role, is_deleted, created_at, updated_at

2. devices (기기 - ESP32)

id (PK), user_id (FK), device_key (UK, 기기인증용), name (기기명), zone (설치구역), status (연결상태), last_seen_at (마지막통신일시)

3. sensor_data (센서 데이터 - TimescaleDB)

id (PK), device_id (FK), temperature, humidity, soil_moisture, light, recorded_at (시간기준 컬럼)

주의: TimescaleDB 하이퍼테이블 변환 쿼리(SELECT create_hypertable(...)) 필수 포함.

4. settings (환경 설정 및 스케줄러)

id (PK), user_id (FK), device_id (FK), crop_type (작물명), water_interval_min (급수간격), water_duration_sec (급수시간), is_active (스케줄러 활성여부)

물리/논리 설계 산출물 보관 규칙
논리명(한국어) → 물리명(영어 snake_case) 매핑과 상세 설명은 DDL 코멘트로 DB 내부에 저장한다.

ERD는 docs/erd.md 에 mermaid 형식으로 동기화하여 최신 상태를 유지한다.

### Flyway 마이그레이션 순서
V1__init_user.sql           # users 테이블

V2__init_device.sql         # devices 테이블

V3__init_sensor_data.sql    # sensor_data 테이블 + TimescaleDB 하이퍼테이블

V4__init_settings.sql       # settings 테이블

V5__init_subscription.sql   # subscriptions 테이블

### 데이터 사전 (Data Dictionary)

#### 공통 규칙
- 테이블명: 복수형 snake_case (users, devices, sensor_data)
- 컬럼명: snake_case (created_at, user_id, is_deleted)
- Boolean: is_ 접두사 (is_active, is_deleted)
- 날짜/시간: _at 접미사, TIMESTAMPTZ 타입 (created_at, updated_at)
- 외래키: 참조테이블_id (user_id, device_id)
- 상태값: status 컬럼, VARCHAR → ENUM 또는 CHECK 제약

#### 논리명 → 물리명 매핑

**users (회원)**
| 논리명 | 물리명 | 타입 | 제약 | 설명 |
|--------|--------|------|------|------|
| 회원ID | id | BIGSERIAL | PK | 자동증가 |
| 이메일 | email | VARCHAR(255) | UNIQUE, NOT NULL | 로그인 ID |
| 비밀번호 | password | VARCHAR(255) | NOT NULL | BCrypt 해시 |
| 닉네임 | nickname | VARCHAR(100) | NOT NULL | 표시 이름 |
| 권한 | role | VARCHAR(20) | NOT NULL | USER/ADMIN |
| 생성일시 | created_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |
| 수정일시 | updated_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |
| 삭제여부 | is_deleted | BOOLEAN | NOT NULL DEFAULT FALSE | 소프트 삭제 |

**devices (기기)**
| 논리명 | 물리명 | 타입 | 제약 | 설명 |
|--------|--------|------|------|------|
| 기기ID | id | BIGSERIAL | PK | |
| 회원ID | user_id | BIGINT | FK → users.id | 소유자 |
| 기기키 | device_key | VARCHAR(64) | UNIQUE, NOT NULL | ESP32 인증키 |
| 기기명 | name | VARCHAR(100) | NOT NULL | 사용자 지정 이름 |
| 구역 | zone | VARCHAR(50) | | 베란다1, 거실 등 |
| 상태 | status | VARCHAR(20) | NOT NULL | ONLINE/OFFLINE |
| 마지막접속 | last_seen_at | TIMESTAMPTZ | | MQTT 마지막 수신 |
| 생성일시 | created_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |
| 수정일시 | updated_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |
| 삭제여부 | is_deleted | BOOLEAN | NOT NULL DEFAULT FALSE | |

**sensor_data (센서 데이터)**
| 논리명 | 물리명 | 타입 | 제약 | 설명 |
|--------|--------|------|------|------|
| 센서ID | id | BIGSERIAL | PK | |
| 기기ID | device_id | BIGINT | FK → devices.id | |
| 온도 | temperature | NUMERIC(5,2) | | 섭씨 |
| 습도 | humidity | NUMERIC(5,2) | | % |
| 토양수분 | soil_moisture | NUMERIC(5,2) | | % |
| 조도 | light | INTEGER | | lux |
| 측정일시 | recorded_at | TIMESTAMPTZ | NOT NULL | 하이퍼테이블 기준 |

**settings (작물/환경 설정)**
| 논리명 | 물리명 | 타입 | 제약 | 설명 |
|--------|--------|------|------|------|
| 설정ID | id | BIGSERIAL | PK | |
| 회원ID | user_id | BIGINT | FK → users.id | |
| 기기ID | device_id | BIGINT | FK → devices.id | |
| 작물종류 | crop_type | VARCHAR(50) | NOT NULL | 상추/바질 등 |
| 급수간격 | water_interval_min | INTEGER | NOT NULL | 분 단위 |
| 급수시간 | water_duration_sec | INTEGER | NOT NULL | 초 단위 |
| 활성여부 | is_active | BOOLEAN | NOT NULL DEFAULT TRUE | 스케줄러 ON/OFF |
| 생성일시 | created_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |
| 수정일시 | updated_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |

**subscriptions (구독)**
| 논리명 | 물리명 | 타입 | 제약 | 설명 |
|--------|--------|------|------|------|
| 구독ID | id | BIGSERIAL | PK | |
| 회원ID | user_id | BIGINT | FK → users.id | |
| 요금제 | plan_type | VARCHAR(20) | NOT NULL | FREE/BASIC/PRO |
| 시작일시 | started_at | TIMESTAMPTZ | NOT NULL | |
| 만료일시 | expired_at | TIMESTAMPTZ | | NULL이면 무제한 |
| 상태 | status | VARCHAR(20) | NOT NULL | ACTIVE/EXPIRED/CANCELLED |
| 생성일시 | created_at | TIMESTAMPTZ | NOT NULL DEFAULT NOW() | |

### 물리/논리 설계 원칙
- 논리명(한국어) → 물리명(영어 snake_case) 매핑 문서를 docs/schema.md에 작성
- 모든 테이블 공통 컬럼: `id`, `created_at`, `updated_at`, `is_deleted`
- PK: BIGSERIAL (자동증가)
- 외래키 인덱스 필수
- 소프트 삭제 기본 (`is_deleted = false`)

### ERD
- docs/erd.md 에 mermaid 형식으로 작성
- 논리 ERD (한국어 엔티티명) + 물리 ERD (영어 테이블명) 둘 다 작성

## 15. 테스트 규칙

### 테스트 작성 원칙
- 각 Phase 완료 전 반드시 테스트 작성 후 실행까지 완료할 것
- 테스트 실패 시 다음 단계 진행 금지
- 테스트 코드도 실제 코드와 동일한 품질로 작성

### 테스트 종류별 규칙

**단위 테스트 (Service)**
- MockK 사용 (Mockito 사용 금지)
- given / when / then 구조로 작성
- 모든 Service 메서드에 최소 1개 이상

**통합 테스트 (Controller)**
- MockMvc 사용
- 인증이 필요한 API는 JWT 토큰 포함해서 테스트
- 요청/응답 JSON 구조 검증 필수

**DB 테스트**
- @DataJpaTest 사용
- 테스트용 H2 대신 TestContainers (PostgreSQL) 사용
- 실제 DB와 동일한 환경에서 테스트

### Claude Code 실행 규칙
- 코드 작성 후 반드시 아래 순서로 실행하고 결과 출력할 것

```bash
# 1. 테스트 실행
./gradlew test

# 2. 결과 확인
# ✅ BUILD SUCCESSFUL 확인
# ❌ 실패 시 원인 분석 후 수정, 다시 실행

# 3. 테스트 리포트 경로 안내
# build/reports/tests/test/index.html
```

### tass가 직접 확인하는 방법
```bash
# 터미널에서 실행
./gradlew test

# IntelliJ에서 확인
# 좌측 Project 탭 → src/test 폴더 → 우클릭 → Run Tests

# 테스트 리포트 브라우저로 열기
open build/reports/tests/test/index.html  # Mac
start build/reports/tests/test/index.html # Windows
```

### Phase별 필수 테스트 목록

**Phase 1**
- [x] UserRepository 저장/조회 테스트 — UserServiceTest.kt
- [x] DeviceRepository 저장/조회 테스트 — DeviceServiceTest.kt
- [x] 공통 응답 래퍼 직렬화 테스트 — NookApiApplicationTests.kt
- [x] Health Check API 테스트 (`GET /actuator/health`) — NookApiApplicationTests.kt

**Phase 2**
- [x] 회원가입 API 테스트 — AuthControllerIntegrationTest.kt
- [x] 로그인 → JWT 발급 테스트 — AuthControllerIntegrationTest.kt
- [x] JWT 검증 테스트 (유효/만료/변조) — JwtTokenProviderTest.kt
- [x] device_key 인증 테스트 — DeviceControllerIntegrationTest.kt

**Phase 3**
- [ ] MQTT 센서 수신 → DB 저장 통합 테스트
- [ ] 기기 등록/조회/삭제 API 테스트 → DeviceControllerIntegrationTest.kt 확장
- [ ] 회원 탈퇴 API 테스트 (기기 비활성화, 토큰 무효화 검증)
- [ ] 닉네임 중복 체크 테스트 (가입/수정)

**Phase 4 이후**
- 각 Phase 시작 시 테스트 목록 추가
- 
## 16. 개발 데이터 관리
- 테이블 구조: Flyway가 자동 생성 (모든 환경 동일)
- 샘플 데이터: `V99__sample_data.sql` 로 관리 (GitHub에 포함)
- 실제 데이터: Docker 볼륨에만 존재 (GitHub 비포함, 환경마다 다름)
- `docker compose down -v` 하면 데이터 전부 삭제되니 주의
- `docker compose down` 만 하면 볼륨 유지 (데이터 보존)


## 17. Git 브랜치 전략
- main   : 배포용, 직접 푸시 절대 금지
- dev    : 개발 통합, 여기서 작업
- feature/기능명 : 기능별 브랜치 → dev로 PR

---

## 18. 기기 소유권 정책 (Device Ownership Policy)

**결정 날짜: 2026-06-18**

### 탈퇴 시 처리
1. 해당 사용자의 모든 기기 `is_active = false` (소프트 삭제)
2. 연결된 급수 스케줄 전부 취소
3. 기존 센서 데이터는 이전 `devices` 레코드에 연결된 채로 보존 (AI 학습 데이터)

### 재등록 정책
- 탈퇴 후 동일 ESP32를 다른 사람(또는 재가입 본인)이 등록하면 **새 `Device` 레코드** 생성
- 이전 기기의 히스토리와 완전히 분리됨 (새 출발)
- DB: `devices.device_key`에 **partial unique index** (`WHERE is_active = true`) 적용 → 동시에 2명이 같은 기기 소유 불가

### DB 마이그레이션
- V12__fix_device_key_ownership.sql: 기존 전역 UNIQUE 제거 → partial unique 적용

### API
- `DELETE /api/v1/users/me` — 회원 탈퇴

---

## 19. 닉네임 정책

**결정 날짜: 2026-06-18**

- 닉네임은 **활성 사용자 내에서 고유**해야 함
- 이유: 게시판/커뮤니티에서 사용자 식별자로 사용됨
- 탈퇴한 사용자의 닉네임은 재사용 가능 (partial unique index: `WHERE is_deleted = false`)
- DB: V11__add_nickname_unique.sql
- 코드: 회원가입·닉네임 수정 시 중복 체크 (BusinessException: `NICKNAME_DUPLICATE`)

---

## 20. 인증 강화 계획 (미래 개발 — 잊지 말 것)

**⚠️ 유료 구독 연동 전에 반드시 구현해야 합니다.**

| 항목 | 필요 시점 | 이유 |
|------|----------|------|
| **이메일 인증** | 구독 전환 직전 | 비밀번호 찾기, 계정 복구 |
| **휴대전화 인증 (SMS)** | 결제 연동 시 | 전자금융거래법, PG사 요구사항 |
| **카카오 소셜 로그인** | Phase 6~7 | 사용자 편의성 |
| **토스 본인인증** | 유료 결제 시 | 실명 확인 의무 |

### 개발 시 구현 위치
- 이메일 인증: `AuthService.signup()` → 가입 후 인증 메일 발송 → `GET /auth/verify?token=xxx`
- SMS: Spring Boot + 카카오 알림톡 or NHN Cloud SMS
- 소셜 로그인: Spring Security OAuth2 Client
- 토스: 토스페이먼츠 본인인증 API

---

## 21. TimescaleDB 데이터 관리 정책

**MQTT 수신 주기 권장: 30초 ~ 5분 (펌웨어에서 설정)**

| 레이어 | 정책 | 적용 마이그레이션 |
|--------|------|-----------------|
| 압축 | 7일 이상 청크 자동 압축 (~90% 절약) | V13 |
| 보존 | 2년(730일) 이후 자동 삭제 | V13 |
| 집계 | `sensor_data_hourly` 연속 집계 뷰 | V13 |

### 차트 API 조회 전략
- **24시간 이내**: `sensor_data` 원본 조회
- **24시간 이상**: `sensor_data_hourly` 집계 뷰 조회 (1시간 단위 평균)
- Phase 4에서 `SensorController`에 이 분기 로직 구현 필요

### AI 데이터 전략 (Phase 8+)
- 센서 데이터를 작물 재배 주기별로 집계 → AI 모델 학습 데이터
- `device_settings.crop_type` + 수확 이력이 레이블 역할
- "다른 사람들의 상추 재배 패턴" → 최적 급수 제안 기능

---

## 22. 작물 수확 & 재배 사이클 기획

**결정 날짜: 2026-06-18 (Phase 4~5 구현 예정)**

### 개념
- 기기에 항상 같은 작물이 자라는 게 아님 → 작물 교체 시 이력 관리 필요
- 새 작물 등록 시 이전 재배 이력을 "수확 완료"로 처리

### 데이터 모델 변경 필요
`device_settings`를 작물 재배 이력 테이블로 발전시킴:

```
crop_cycles (작물 재배 이력)
  id, device_id, crop_type
  started_at (재배 시작)
  harvested_at (수확일 — null이면 현재 재배 중)
  water_interval_min, water_duration_sec
  is_active (스케줄러 ON/OFF)
  notes (메모)
```

### API 설계 (예시)
- `POST /devices/{id}/crops` — 새 작물 재배 시작 (이전 작물 자동 수확 처리)
- `PATCH /devices/{id}/crops/current/harvest` — 현재 작물 수확 처리
- `GET /devices/{id}/crops` — 재배 이력 조회

### 연계 기능
- 재배 기간 + 센서 데이터 → AI 학습 레이블
- 수확량/성장 메모 → 커뮤니티 게시판 공유

---

## 23. Redis / Kafka 도입 계획 (미래 — 잊지 말 것)

**현재: 필요 없음. 아래 시점에 반드시 도입.**

### Redis (Phase 5~6, 사용자 100명+ 시점)
도입 위치: `build.gradle.kts` + `RedisConfig.kt`

| 용도 | 구현 위치 | 이유 |
|------|---------|------|
| JWT Refresh Token 저장 | `RefreshTokenRepository` → Redis 구현체 | DB 부하 감소, TTL 자동 관리 |
| 센서 최신값 캐시 | `SensorService.findLatestByDevice()` | 30초 폴링 → Redis 캐시로 DB 조회 최소화 |
| 로그인 Rate Limit | `LoginRateLimitFilter` 현재 in-memory → Redis | 서버 재시작 시 카운터 유지 |
| 세션/캐시 | Spring Cache + `@Cacheable` | 기기 목록, 설정 등 조회 빈번 데이터 |

```kotlin
// 도입 시 의존성 추가
implementation("org.springframework.boot:spring-boot-starter-data-redis")
```

### Kafka (MSA 전환 시점, Phase 9+)
도입 위치: 별도 `nook-event` 서비스

| 용도 | 토픽 | 이유 |
|------|------|------|
| MQTT 이벤트 팬아웃 | `sensor.data.received` | 알림/AI/로깅 서비스 분리 |
| 알림 발송 | `notification.trigger` | 비동기 처리, 재시도 보장 |
| 결제 이벤트 | `subscription.changed` | 서비스 간 데이터 일관성 |

---

## 24. 우선순위 작업 목록 (2026-06-19 기준)

### Phase 4 Step 1 — 차트 API ✅ 완료 (2026-06-19)
- [x] `GET /api/v1/devices/{id}/sensor/history` — 24h 분기 차트 API 구현
- [x] `SensorDataHourly.kt` — TimescaleDB hourly 집계 뷰 엔티티 (@Subselect)
- [x] `SensorHourlyRepository.kt` — 시간 범위 조회 메서드
- [x] `SensorHistoryResponse.kt` — resolution + data DTO
- [x] `SensorServiceTest` — getHistory 3개 케이스 추가 (총 7개)
- [x] nook-web `types/index.ts` — `SensorHistoryResponse` 타입 추가
- [x] nook-web `api/devices.ts` — `getSensorHistory()` 추가
- [x] nook-web `DeviceDetailPage.tsx` — 차트 `/history` 연동, resolution 뱃지
- [x] `./gradlew test` 74개 전체 PASS ✅
- [x] TypeScript `tsc --noEmit` 에러 0개 ✅

### Phase 4 Step 2 — 동적 스케줄러 ✅ 완료 (2026-06-19)
- [x] 앱 재시작 후 활성 스케줄 복원 로직 검증 (DeviceSettingService.restoreSchedulers)
- [x] `DeviceSettingRepository.findAllByIsActiveTrueWithDevice()` — JOIN FETCH N+1 방지
- [x] `DeviceSettingServiceTest` restoreSchedulers 2케이스 추가 (총 7개)
- [x] 스케줄러 시작/중지 API 통합 테스트 8개 확인 (DeviceSettingControllerIntegrationTest)
- [x] `./gradlew test` 76개 전체 PASS ✅

### Phase 4 Step 3 — 작물 재배 사이클 ✅ 완료 (2026-06-19)
- [x] V14 마이그레이션 (crop_cycles 테이블, partial index WHERE harvested_at IS NULL)
- [x] 작물 시작/수확/이력 API 3개 엔드포인트 (CropCycleController)
- [x] DynamicSchedulerService 리팩터링 (scheduleWatering private + 오버로드 2개)
- [x] CropCycleServiceTest 6개 케이스
- [x] `./gradlew test` 82개 전체 PASS ✅
- [x] nook-web 연동 (types, api, DeviceSettingsPage — 현재 작물 카드 + 수확 + 재배 이력)
- [x] `npx tsc --noEmit` 에러 0개 ✅

### Phase 5 — nook-web PWA 완성 ✅ 완료 (2026-06-19)
- [x] PWA 아이콘 생성 (pwa-192/512/maskable, apple-touch-icon) — Playwright 스크립트로 자동화
- [x] vite.config.ts 매니페스트 완성 (theme #22C55E, maskable, start_url, workbox 캐싱)
- [x] index.html Apple 메타태그 완성, theme-color #22C55E
- [x] offline.html 오프라인 폴백 페이지
- [x] PWAInstallPrompt 컴포넌트 (Android beforeinstallprompt)
- [x] NotFoundPage 404 페이지 (기존 * 와일드카드 리다이렉트 대체)
- [x] DashboardPage.tsx 데드코드 삭제
- [x] playwright.config.ts + e2e/smoke.spec.ts E2E 테스트 골격
- [x] `npm run build` 성공 → sw.js + workbox 생성 ✅
- [x] `npx tsc --noEmit` 에러 0개 ✅

### Phase 6 이전 (베타 출시 전 필수)
- [ ] 이메일 인증 시스템 구현 (→ 섹션 20 참고)
- [ ] 작물 수확/재등록 API 구현 (→ 섹션 22 참고)
- [ ] Redis 도입 (Rate Limit 영속화, 토큰 캐시) (→ 섹션 23 참고)

### 장기 (유료화 전 필수)
- [ ] 휴대전화 인증 / 토스 본인인증 (→ 섹션 20 참고)
- [ ] 소셜 로그인 (카카오)
- [ ] 구독 결제 연동 (PG사)