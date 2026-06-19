# Nook API — 실행 및 테스트 가이드

## 사전 준비

| 도구 | 버전 | 확인 방법 |
|------|------|-----------|
| JDK | 21 | `java -version` |
| Docker Desktop | 최신 | `docker -v` |
| IntelliJ IDEA | 2024+ | — |
| curl 또는 Postman | — | `curl --version` |

---

## 1. 로컬 개발 실행 (Docker DB + 직접 앱 실행)

### 1-1. DB · MQTT 브로커 시작

```bash
# postgres(TimescaleDB) + EMQX만 실행
docker compose up -d postgres emqx

# 상태 확인 (healthy 될 때까지 대기)
docker compose ps
```

### 1-2. 앱 실행 (IntelliJ)

1. `NookApiApplication.kt` 우클릭 → Run
2. Active Profile: `dev` (application.yaml에 기본값 설정됨)
3. 기동 확인: `http://localhost:8080/actuator/health` → `{"status":"UP"}`

### 1-3. 앱 실행 (터미널)

```bash
# Windows PowerShell (JDK 21 필요)
$env:JAVA_HOME = "C:\Users\eswin\.jdks\temurin-21.0.11"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat bootRun
```

---

## 2. 전체 Docker 실행 (프로덕션 환경과 동일)

### 2-1. .env 파일 생성

`.env.example`을 복사해서 `.env`를 만든다. `.env`는 git에 커밋되지 않는다.

```bash
# Windows PowerShell
Copy-Item .env.example .env

# 그 후 .env 파일을 열어 JWT_SECRET 값을 변경
# JWT_SECRET=your-actual-random-32-chars-secret-key
```

> **역할 구분:**
> - `.env.example` → GitHub 커밋 O (키 이름만, 값은 placeholder)
> - `.env` → GitHub 커밋 X (실제 비밀값)
> - `application-dev.yaml` → GitHub 커밋 O (로컬 직접 실행용, 민감 prod 값 없음)
> - `application-prod.yaml` → GitHub 커밋 O (값 없음, `${ENV_VAR}` 참조만)
>
> **언제 .env가 필요한가:**
> - `docker compose up` 실행 시 — docker-compose.yml의 `${JWT_SECRET}` 등을 여기서 읽음
> - `./gradlew bootRun` 실행 시 — `application-dev.yaml`을 직접 읽으므로 `.env` 불필요

### 2-2. 빌드 + 실행

```bash
# 1. JAR 빌드
.\gradlew.bat build -x test

# 2. Docker 이미지 빌드 + 전체 서비스 시작
docker compose up -d --build

# 3. 로그 확인
docker compose logs -f nook-api
```

### 2-3. 상태 확인

```bash
# 헬스체크
curl http://localhost:8080/actuator/health

# Swagger UI (dev/local 환경에서만 활성화 — prod 프로파일에서는 비활성화됨)
# 브라우저: http://localhost:8080/swagger-ui.html
```

---

## 3. 테스트 실행

### 3-1. 전체 테스트

```bash
# Windows PowerShell
$env:JAVA_HOME = "C:\Users\eswin\.jdks\temurin-21.0.11"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat test

# 결과 리포트 (브라우저)
start build\reports\tests\test\index.html
```

### 3-2. 특정 테스트만

```bash
# 단위 테스트만
.\gradlew.bat test --tests "*.AuthServiceTest"

# 통합 테스트만
.\gradlew.bat test --tests "*.AuthControllerIntegrationTest"
```

### 3-3. 테스트 구성

| 테스트 클래스 | 종류 | 개수 |
|--------------|------|------|
| `JwtTokenProviderTest` | 단위 | 5 |
| `AuthServiceTest` | 단위 | 7 |
| `DeviceServiceTest` | 단위 | 4 |
| `DeviceSettingServiceTest` | 단위 | 5 |
| `SensorServiceTest` | 단위 | 4 |
| `NookApiApplicationTests` | 앱 컨텍스트 로드 | 1 |
| `AuthControllerIntegrationTest` | 통합(MockMvc) | 10 |
| `DeviceControllerIntegrationTest` | 통합(MockMvc) | 8 |
| `DeviceSettingControllerIntegrationTest` | 통합(MockMvc) | 5 |
| **합계** | | **49** |

> 통합 테스트는 TestContainers로 실제 TimescaleDB 컨테이너를 사용합니다.
> Docker가 실행 중이어야 합니다.

---

## 4. API 직접 테스트 (curl)

### 4-1. 회원가입

```bash
curl -X POST http://localhost:8080/api/v1/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"email":"test@nook.com","password":"test1234"}'
```

응답:
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJ...",
    "refreshToken": "eyJhbGciOiJ..."
  }
}
```

### 4-2. 로그인

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"test@nook.com","password":"test1234"}'
```

### 4-3. 기기 등록 (accessToken 필요)

```bash
ACCESS_TOKEN="위에서 받은 accessToken"

curl -X POST http://localhost:8080/api/v1/devices \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"name":"베란다 1번 기기"}'
```

응답 (device_key는 이 응답에서만 전체 노출):
```json
{
  "success": true,
  "data": {
    "id": "uuid...",
    "name": "베란다 1번 기기",
    "deviceKey": "a1b2c3d4e5f6...(32자)",
    "status": "OFFLINE",
    "lastSeenAt": null,
    "createdAt": "2026-06-17T..."
  }
}
```

### 4-4. 기기 목록 조회

```bash
curl http://localhost:8080/api/v1/devices \
  -H "Authorization: Bearer $ACCESS_TOKEN"
```

### 4-5. 기기 설정 저장 (급수 스케줄)

```bash
DEVICE_ID="위에서 받은 device id"

curl -X PUT "http://localhost:8080/api/v1/devices/$DEVICE_ID/settings" \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "cropType": "상추",
    "waterIntervalMin": 60,
    "waterDurationSec": 5,
    "isActive": true
  }'
```

### 4-6. 기기 제어 명령 (수동 급수)

```bash
curl -X POST "http://localhost:8080/api/v1/devices/$DEVICE_ID/command" \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"action":"water","duration":5}'
```

### 4-7. 센서 데이터 조회

```bash
curl "http://localhost:8080/api/v1/devices/$DEVICE_ID/sensor?from=2026-06-17T00:00:00%2B09:00&to=2026-06-17T23:59:59%2B09:00" \
  -H "Authorization: Bearer $ACCESS_TOKEN"
```

### 4-8. 토큰 갱신

```bash
REFRESH_TOKEN="위에서 받은 refreshToken"

curl -X POST http://localhost:8080/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"$REFRESH_TOKEN\"}"
```

---

## 5. ESP32 기기 인증 테스트

`X-Device-Key` 헤더로 기기 인증을 시뮬레이션합니다.

```bash
DEVICE_KEY="기기 등록 응답에서 받은 deviceKey(전체 32자)"

# 센서 데이터 업로드 (ROLE_DEVICE 권한으로 /sensor 경로 허용)
curl -X POST http://localhost:8080/api/v1/sensor/data \
  -H "X-Device-Key: $DEVICE_KEY" \
  -H "Content-Type: application/json" \
  -d '{"temperature":25.5,"humidity":60.0}'
```

---

## 6. MQTT 직접 테스트

### 6-1. EMQX 관리 콘솔

- URL: `http://localhost:18083`
- 기본 계정: `admin` / `public`
- **⚠️ 운영 배포 전 반드시 비밀번호 변경 필요**

### 6-2. MQTT 클라이언트 (mosquitto)

```bash
# 설치 (Windows: chocolatey)
choco install mosquitto

# 센서 데이터 발행 (앱이 구독 중이면 자동 처리됨)
DEVICE_UUID="등록된 기기의 UUID"

mosquitto_pub -h localhost -p 1883 \
  -t "nook/$DEVICE_UUID/sensor" \
  -m '{"temperature":25.5,"humidity":65.0,"co2":400}'

# 기기 상태 변경
mosquitto_pub -h localhost -p 1883 \
  -t "nook/$DEVICE_UUID/status" \
  -m "online"

# 제어 명령 구독 (앱이 발행하는 명령 수신 확인)
mosquitto_sub -h localhost -p 1883 \
  -t "nook/$DEVICE_UUID/command"
```

---

## 7. Flyway 마이그레이션 확인

```bash
# 마이그레이션 상태 확인
.\gradlew.bat flywayInfo

# PostgreSQL 직접 접속
docker exec -it nook-postgres psql -U nook -d nook

# 테이블 목록 확인
\dt

# 마이그레이션 이력 확인
SELECT * FROM flyway_schema_history ORDER BY installed_rank;

# 센서 데이터 하이퍼테이블 확인
SELECT * FROM timescaledb_information.hypertables;
```

---

## 8. 자주 쓰는 Docker 명령

```bash
# 전체 서비스 시작
docker compose up -d

# 특정 서비스 재시작
docker compose restart nook-api

# 로그 확인 (실시간)
docker compose logs -f nook-api

# 서비스 중지 (데이터 유지)
docker compose down

# 서비스 중지 + 볼륨 삭제 (DB 초기화)
docker compose down -v

# 이미지 재빌드 후 재시작
docker compose up -d --build nook-api
```

---

## 9. 트러블슈팅

### 앱 기동 시 "Flyway migration failed"

```bash
# DB 연결 확인
docker compose ps postgres  # State가 healthy인지 확인
docker exec -it nook-postgres psql -U nook -d nook -c "SELECT 1"

# Flyway 수동 복구
.\gradlew.bat flywayRepair
```

### 포트 충돌 (5432, 1883, 8080)

```bash
# Windows — 포트 사용 프로세스 확인
netstat -ano | findstr :5432
taskkill /PID <PID> /F
```

### JWT 토큰 만료 오류

- Access Token: 30분 만료 → `/api/v1/auth/refresh`로 갱신
- Refresh Token: 7일 만료 → 재로그인 필요

### MQTT 연결 실패

- `docker compose ps emqx` 상태 확인
- EMQX 관리 콘솔(`http://localhost:18083`)에서 클라이언트 연결 상태 확인
- `application-dev.yaml`의 `mqtt.enabled: true` 여부 확인

---

## 10. 현재 API 엔드포인트 목록

| Method | Path | 설명 | 인증 |
|--------|------|------|------|
| POST | `/api/v1/auth/signup` | 회원가입 | 불필요 |
| POST | `/api/v1/auth/login` | 로그인 | 불필요 |
| POST | `/api/v1/auth/refresh` | 토큰 갱신 | 불필요 |
| GET | `/api/v1/devices` | 기기 목록 | JWT |
| POST | `/api/v1/devices` | 기기 등록 | JWT |
| GET | `/api/v1/devices/{id}` | 기기 단건 조회 | JWT |
| DELETE | `/api/v1/devices/{id}` | 기기 삭제 | JWT |
| POST | `/api/v1/devices/{id}/command` | 기기 제어 명령 | JWT |
| GET | `/api/v1/devices/{id}/settings` | 기기 설정 조회 | JWT |
| PUT | `/api/v1/devices/{id}/settings` | 기기 설정 저장 | JWT |
| GET | `/api/v1/devices/{id}/sensor` | 센서 데이터 조회 | JWT |
| GET | `/actuator/health` | 헬스체크 | 불필요 |

> 전체 Swagger UI: `http://localhost:8080/swagger-ui.html` (dev/local 환경에서만)
