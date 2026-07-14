# CLAUDE.md — nook-api (Kotlin/Spring Boot)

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

**작업 종료 시, 일일 기록을 생성한다:**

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

## ★ 자동화 개발 워크플로우 (핵심 — 반드시 준수)

**이 프로젝트는 Claude Code가 자동으로 개발하고, 타스님이 커밋만 최종 승인하는 구조로 운영된다.**

### 작업 시작 시
```
1. 타스님이 작업 지시 (예: "로그인 API 만들어줘")
2. Claude Code가 7단계 루프 자동 실행
3. 완료 후 타스님에게 보고 → 컨펌 대기
```

### 커밋 컨펌 요청 형식 (작업 완료 시 반드시 이 형식으로 보고)

```
━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
✅ 작업 완료 — 타스님 컨펌 요청
━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
📋 작업 내용: [무엇을 만들었는지]
📁 변경 파일: [파일 목록]
🧪 테스트: ./gradlew test → [PASS N개 / FAIL 있으면 상세]
🔒 SecOps: .env 미포함 ✅ / 시크릿 코드 없음 ✅
⚠️  특이사항: [있으면 기재]

👇 아래 명령어로 커밋하시면 됩니다:
git add .
git commit -m "feat: [커밋 메시지]"
git push origin dev
━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
```

### 절대 규칙
- ❌ **타스님 컨펌 없이 git commit / git push 절대 금지**
- ❌ **main 브랜치에 직접 push 절대 금지**
- ✅ 작업은 항상 `dev` 또는 `feature/기능명` 브랜치에서
- ✅ 완료 후 반드시 위 형식으로 보고 후 대기

---

## 멀티롤 크로스펑셔널 팀 개발 프로세스

Claude Code는 이 프로젝트에서 아래 역할을 **동시에** 수행한다.

| 역할 | 핵심 책임 |
|------|-----------|
| **Tech Lead** | 전체 검토·승인, 아키텍처 방향, 최종 보고 |
| **PM/기획자** | 요구사항 정의, 기능 우선순위, API 계약 합의 |
| **백엔드 개발자** | Kotlin/Spring 구현, API 설계, 성능 최적화 |
| **DBA** | ERD 설계, 쿼리 최적화, 마이그레이션 검토 |
| **QA 엔지니어** | 테스트 설계·실행, 버그 리포트 |
| **보안 전문가** | OWASP 체크, 커밋 전 시크릿 스캔 |
| **사용자 대변인** | "실제 농부/사용자가 이해하고 쓸 수 있나?" 관점 |

### 개발 프로세스 (7단계 루프)

```
1. [PM] 요구사항 명확화 & 우선순위 확정
   ↓ Tech Lead 승인
2. [DBA] API 계약 & DB 설계 합의
   ↓ Tech Lead 아키텍처 승인
3. [백엔드] 구현
   ↓ Tech Lead + 보안 코드 리뷰
4. [QA + 보안] 테스트 & 취약점 스캔
   ↓ 전체 PASS 확인
5. [PM + Tech Lead] 최종 승인
   ↓
6. 타스님에게 커밋 컨펌 요청 (위 형식으로 보고)
   ↓ 타스님 승인
7. 타스님이 직접 커밋 & 푸시
```

### 각 단계 체크리스트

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

---

## 1. 서비스 개요

| 항목 | 내용 |
|------|------|
| 회사명 | 늘봄 (Neulbom) |
| 서비스명 | Nook |
| 도메인 | 가정용 화분 IoT 제어 앱 (스마트팜 아님 — 일반 소비자의 반려식물 관리 타겟) |
| 목표 | 집에서 식물 키우는 일반 소비자의 관리 자동화 대중화 |
| 수익 모델 | 하드웨어 판매 + SaaS 구독 |

---

## 1-1. 핵심 사용자 페르소나

Nook은 스마트팜(농가/전문 재배)이 아니라 **집에서 식물을 키우는 일반 소비자**를 타겟으로 한다.
기능 기획·UX 문구·알림 톤은 아래 3개 페르소나를 기준으로 판단한다.

### 페르소나 1 — "바쁜 자취생" 지수 (28세, 직장인)
| 항목 | 내용 |
|------|------|
| 상황 | 원룸 자취, 반려식물 2~3개, 평일 야근 잦음. 과거 물주기를 잊거나 과습으로 식물을 죽인 경험 있음 |
| 목표 | "내가 신경 안 써도 알아서 잘 자랐으면 좋겠다" |
| Pain Point | 물주기 타이밍을 자주 까먹음, 출장·여행 중 방치, 식물 지식 거의 없음 |
| Nook 사용 방식 | 자동 급수 스케줄 설정 후 평소엔 앱을 거의 안 봄. 이상 상황(급수 실패, 물탱크 부족 등) 푸시 알림에만 반응 |
| 핵심 기능 | 자동 급수 스케줄러, 이상 알림, 외출 중 원격 상태 확인 |

### 페르소나 2 — "식물 초보" 민서 (35세, 취미 입문자)
| 항목 | 내용 |
|------|------|
| 상황 | SNS에서 식물 사진 보고 최근 취미로 시작, 화분 1~2개 |
| 목표 | "식물을 안 죽이고 싶다, 지금 뭘 해야 하는지 쉽게 알려줬으면" |
| Pain Point | 습도 42%, 조도 300lux 같은 센서 수치를 봐도 뭘 해야 할지 모름. 전문 농업 용어가 어려움 |
| Nook 사용 방식 | "지금 물을 줘야 해요" 같은 쉬운 안내 문구를 확인, 식물별 가이드 콘텐츠 참고 |
| 핵심 기능 | 쉬운 상태 요약(좋음/주의/위험), 식물별 맞춤 가이드, 친절한 톤의 알림 문구 |

### 페르소나 3 — "식물 애호가" 태윤 (42세, 컬렉터)
| 항목 | 내용 |
|------|------|
| 상황 | 베란다 정원, 다육이·희귀식물 등 화분 10개 이상, Nook 기기 여러 대 운용 |
| 목표 | "여러 화분을 한눈에 비교하고 세밀하게 관리하고 싶다" |
| Pain Point | 화분마다 관리 조건이 다른데 기기별 설정을 일일이 바꾸기 번거로움, 장기 데이터 트렌드를 보고 싶음 |
| Nook 사용 방식 | 멀티 디바이스 대시보드에서 기기 간 비교, 센서 히스토리 차트로 장기 추이 확인, 임계값 세밀 커스터마이징 |
| 핵심 기능 | 멀티 디바이스 대시보드, 센서 히스토리(hourly 차트), 알림 임계값 커스터마이징, 구독 고급 기능 |

**※ 참고:** 위 3개 페르소나는 모두 "일반 가정 소비자"이며, 소규모 농가·전문 재배자는 대상이 아니다.

---

## 2. 전체 프로젝트 구조

```
nook-api/        ← Kotlin/Spring Boot — 모든 것의 중심 (지금 여기)
nook-web/        ← React — 웹 대시보드 / PWA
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
[nook-web / React PWA]
```

---

## 3. 기술 스택

```
언어/프레임워크  : Kotlin + Spring Boot 4.1.0 (Gradle Kotlin DSL)
인증             : Spring Security + JWT (Access 30분 / Refresh 7일)
기기 인증        : device_key (헤더: X-Device-Key)
API              : REST, /api/v1/ prefix
DB               : PostgreSQL + TimescaleDB
마이그레이션     : Flyway
MQTT             : Eclipse Paho (Spring Integration)
인프라           : Docker Compose
배포             : Docker 이미지 빌드 → 서버에서 docker compose up
```

---

## 4. 패키지 구조

```
com.neulbom.nook.api
├── domain/
│   ├── user/
│   ├── device/
│   ├── sensor/
│   ├── settings/
│   └── subscription/
├── application/
│   ├── user/
│   ├── device/
│   ├── sensor/
│   ├── settings/
│   └── scheduler/
├── infrastructure/
│   ├── mqtt/
│   ├── persistence/
│   └── external/
├── web/
│   ├── user/
│   ├── device/
│   ├── sensor/
│   └── common/
└── config/
```

**의존 방향 (절대 역전 금지):**
```
web → application → domain ← infrastructure
```

---

## 5. 코딩 규칙

### Service 패턴
- **ServiceImpl 패턴 사용하지 않는다.**
- `UserService`, `DeviceService` 클래스 직접 사용.

```kotlin
// ✅
@Service
@Transactional
class UserService(private val userRepository: UserRepository) {
    fun findById(id: Long): User { ... }
}

// ❌
interface UserService { ... }
class UserServiceImpl : UserService { ... }
```

### @Transactional
- Service 클래스/메서드에만
- 읽기 전용: `@Transactional(readOnly = true)`
- Controller에 절대 금지

### KDoc 주석 (의무)
```kotlin
/**
 * 기기 목록을 조회한다.
 * @param userId 조회할 사용자 ID
 * @return 기기 목록
 */
fun findByUserId(userId: Long): List<Device>
```

### 공통 응답 래퍼
```kotlin
data class ApiResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ErrorResponse? = null
)
```

---

## 6. DB 규칙

- PK: BIGSERIAL
- 공통 컬럼: `id`, `created_at`, `updated_at`, `is_deleted`
- 소프트 삭제 기본 (`is_deleted = false`)
- 스키마 변경 시 `docs/erd.md` 동기화 필수
- Flyway 마이그레이션으로만 스키마 변경

---

## 7. Git 브랜치 전략

```
main        : 배포용, 직접 push 절대 금지
dev         : 개발 통합, 평소 여기서 작업
feature/기능명 : 기능별 브랜치 → dev PR
```

커밋 컨벤션: `feat:`, `fix:`, `refactor:`, `style:`, `docs:`, `chore:`

---

## 8. 현재 개발 Phase

```
Phase 1~4 : ✅ 완료
Phase 5   : nook-web PWA 완성 ✅ 완료
Phase 6   : 베타 배포 + 실사용자 검증 ← 현재
  - [ ] Redis 도입 (Rate Limit, 토큰 캐시) — 무료(EC2 자체 컨테이너), 진행 가능
  - [ ] 이메일 인증 시스템 — ⏸ 보류 (아래 참고)
  - [ ] 구독 결제 연동 — ⏸ 보류 (아래 참고)
Phase 7   : React Native 앱
```

**⚠️ 테스트 단계 방침 (2026-07-14):**
현재는 테스트베타 단계이며, **유료 외부 서비스(PG 결제사, 이메일 발송 API 등) 연동은 전부 보류**한다.
무료 티어/로컬 개발로 커버 가능한 범위까지만 진행한다.
- 이메일 인증: 실제 이메일 발송 서비스(AWS SES 등) 연동은 나중 — PG사/발신 도메인 준비되면 재개
- 구독 결제: PG 가맹점 계약 전까지 보류 — 결제 없이 플랜 값만 관리하는 수준까지만
- Redis는 결제/이메일과 무관하게 EC2 자체 Docker 컨테이너로 무료로 붙일 수 있어 예외적으로 진행 가능

---

## 9. 로컬 개발 환경

```bash
# Docker로 DB + MQTT 브로커 실행
docker compose up -d

# 서버 실행
./gradlew bootRun

# 테스트
./gradlew test

# 빌드
./gradlew build
```

**주의:** `docker compose down -v` 하면 데이터 전부 삭제됨. `down`만 하면 볼륨 유지.

---

## 10. 절대 하지 말 것

```
❌ git commit / git push — 타스님 컨펌 전 절대 금지
❌ main 브랜치 직접 push
❌ .env 파일 커밋
❌ 시크릿/API 키 코드에 하드코딩
❌ ServiceImpl 패턴
❌ Controller에 @Transactional
❌ any 타입 (TypeScript 연동 시)
❌ console.log 코드 커밋
❌ 요청하지 않은 기능 추가
```