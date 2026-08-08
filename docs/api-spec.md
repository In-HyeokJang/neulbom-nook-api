# Nook API 명세서

**버전**: v1  
**Base URL**: `https://api.nook.io/api/v1` (운영) / `http://localhost:8080/api/v1` (로컬)  
**Swagger UI**: `http://localhost:8080/swagger-ui.html` (dev 프로파일만)  
**OpenAPI JSON**: `http://localhost:8080/v3/api-docs`

---

## 인증 방식

### 사용자 인증 (JWT Bearer)
```
Authorization: Bearer {accessToken}
```
- `POST /auth/signup` 또는 `POST /auth/login` 응답의 `data.accessToken`을 사용
- 만료 시간: **30분**
- 만료 후 `POST /auth/refresh`로 갱신

### 기기 인증 (Device Key)
```
X-Device-Key: {deviceKey}
```
- ESP32 기기 등록 시 발급되는 고유 키
- `/api/v1/sensor/**` 경로에서 `ROLE_DEVICE` 권한 부여

---

## 공통 응답 형식

### 성공
```json
{
  "success": true,
  "data": { }
}
```

### 실패
```json
{
  "success": false,
  "error": {
    "code": "ERROR_CODE",
    "message": "에러 설명 (한국어)"
  }
}
```

---

## 에러 코드 목록

| 코드 | HTTP | 설명 |
|------|------|------|
| `EMAIL_DUPLICATE` | 400 | 이미 사용 중인 이메일 |
| `VALIDATION_ERROR` | 400 | 요청 유효성 검증 실패 |
| `DATA_CONFLICT` | 400 | 데이터 충돌 (DB 무결성 위반) |
| `INVALID_CREDENTIALS` | 401 | 이메일 또는 비밀번호 불일치 |
| `INVALID_TOKEN` | 401 | 유효하지 않은 Refresh 토큰 |
| `TOKEN_EXPIRED` | 401 | 만료된 Refresh 토큰 |
| `RATE_LIMIT_EXCEEDED` | 429 | IP 기준 요청 횟수 초과 (아래 *레이트리밋* 표 참고) |
| `DEVICE_NOT_FOUND` | 404 | 기기를 찾을 수 없거나 권한 없음 |
| `SETTING_NOT_FOUND` | 404 | 기기 설정을 찾을 수 없음 |
| `USER_NOT_FOUND` | 404 | 사용자를 찾을 수 없음 |
| `MQTT_DISABLED` | 503 | MQTT 서비스 비활성화 상태 |
| `MQTT_PUBLISH_FAILED` | 503 | 브로커까지 명령을 넘기지 못함 |
| `MAIL_DELIVERY_FAILED` | 502 | 메일 발송 실패 (관리자 강제 초기화 경로만 — 공개 재설정 요청은 계정 존재 노출 방지로 항상 성공 응답) |
| `WATERING_COOLDOWN` | 429 | 수동 급수 쿨다운(10분) 중 |
| `WATERING_DAILY_LIMIT` | 429 | 수동 급수 24시간 상한(180초 / 10회) 초과 |
| `MALFORMED_REQUEST` | 400 | 요청 본문을 읽을 수 없음 (깨진 JSON·잘못된 인코딩·빈 본문·타입 불일치) |
| `INVALID_PARAMETER` | 400 | 경로/쿼리 파라미터 타입 불일치 |
| `MISSING_PARAMETER` | 400 | 필수 쿼리 파라미터 누락 |
| `INVALID_TIME_RANGE` | 400 | 조회 시작이 종료보다 뒤 |
| `TIME_RANGE_TOO_WIDE` | 400 | 조회 범위 초과 (raw 24시간 / 이력 366일) |
| `INTERNAL_ERROR` | 500 | 서버 내부 오류 |

---

## API 엔드포인트

### Auth (인증)

---

#### `POST /api/v1/auth/signup` — 회원가입

인증 불필요.

**요청**
```json
{
  "email": "user@example.com",
  "password": "password123",
  "nickname": "내닉네임"
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `email` | string | NotBlank, 이메일 형식 | 로그인 이메일 |
| `password` | string | NotBlank, 최소 8자 | 비밀번호 |
| `nickname` | string | optional, 2~20자 | 표시 이름 (미입력 시 이메일 앞부분 자동 설정) |

**응답 201 Created**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzUxMiJ9...",
    "refreshToken": "eyJhbGciOiJIUzUxMiJ9..."
  }
}
```

---

#### `POST /api/v1/auth/login` — 로그인

인증 불필요.  
⚠️ IP 기준 **15분 내 5회** 초과 시 `429 RATE_LIMIT_EXCEEDED` 반환.

### 레이트리밋

IP 기준 슬라이딩 윈도우다. 규칙마다 통이 따로라 한쪽이 막혀도 다른 쪽은 영향을 받지 않는다.
실제 IP는 `X-Forwarded-For`의 **마지막** 값에서 얻는다 — 앞쪽 값은 요청자가 위조할 수 있다.

| 규칙 | 대상 | 상한 |
|---|---|---|
| login | `POST /auth/login` | 15분 5회 |
| verify-password | `POST /auth/verify-password` | 15분 5회 |
| find-email | `POST /auth/find-email` | 15분 5회 |
| reset-request | `POST /auth/password/reset-request` | 15분 5회 |
| password-reset | `POST /auth/password/reset` | 15분 10회 |
| claim | `POST /devices/claim` | 15분 10회 |
| availability | `GET /auth/check-email`, `GET /auth/check-nickname` | 15분 40회 |
| command | `POST /devices/{id}/command` | 15분 60회 |

> 급수(`water`) 명령에는 이와 별개로 기기 단위 상한이 걸린다 — 쿨다운 10분,
> 직전 24시간 누적 180초·10회. 근거는 `WateringLimits` 참고.

**요청**
```json
{
  "email": "user@example.com",
  "password": "password123"
}
```

**응답 200 OK**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzUxMiJ9...",
    "refreshToken": "eyJhbGciOiJIUzUxMiJ9..."
  }
}
```

---

#### `POST /api/v1/auth/refresh` — 토큰 갱신

인증 불필요. 사용된 Refresh 토큰은 즉시 폐기됩니다.

**요청**
```json
{ "refreshToken": "eyJhbGciOiJIUzUxMiJ9..." }
```

**응답 200 OK** — 새 토큰 쌍 반환

---

#### `DELETE /api/v1/auth/logout` — 로그아웃

**인증**: `Authorization: Bearer {accessToken}`

현재 사용자의 모든 Refresh 토큰을 폐기합니다.

**응답 204 No Content**

---

### User (사용자 프로필)

---

#### `GET /api/v1/users/me` — 내 프로필 조회

**인증**: `Authorization: Bearer {accessToken}`

**응답 200 OK**
```json
{
  "success": true,
  "data": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "email": "user@example.com",
    "nickname": "내닉네임",
    "role": "USER",
    "createdAt": "2026-06-17T09:00:00+09:00"
  }
}
```

---

#### `PUT /api/v1/users/me` — 프로필 수정

**인증**: `Authorization: Bearer {accessToken}`

**요청**
```json
{ "nickname": "새닉네임" }
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `nickname` | string | NotBlank, 2~20자 | 변경할 닉네임 |

**응답 200 OK** — 수정된 프로필 반환

**오류 응답** — `400 VALIDATION_ERROR`

---

### Subscription (구독)

---

#### `GET /api/v1/subscriptions/me` — 내 구독 정보 조회

**인증**: `Authorization: Bearer {accessToken}`

구독 이력이 없으면 기본 FREE 플랜으로 응답합니다.

**응답 200 OK**
```json
{
  "success": true,
  "data": {
    "planType": "FREE",
    "status": "ACTIVE",
    "startedAt": null,
    "expiredAt": null
  }
}
```

| `planType` 값 | 설명 |
|--------------|------|
| `FREE` | 무료 플랜 |
| `BASIC` | 베이직 구독 |
| `PRO` | 프로 구독 |

---

### Device (기기)

---

#### `POST /api/v1/devices` — 기기 등록

**인증**: `Authorization: Bearer {accessToken}`

`device_key`는 서버에서 자동 생성됩니다.  
**⚠️ device_key는 이 응답에서만 전체 값이 노출됩니다. ESP32에 저장해두세요.**

**요청**
```json
{
  "name": "베란다 기기",
  "zone": "베란다1"
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `name` | string | NotBlank, 최대 100자 | 사용자 지정 기기명 |
| `zone` | string | optional, 최대 50자 | 설치 구역 |

**응답 201 Created**
```json
{
  "success": true,
  "data": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "name": "베란다 기기",
    "zone": "베란다1",
    "deviceKey": "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4",
    "status": "OFFLINE",
    "createdAt": "2026-06-17T09:00:00+09:00"
  }
}
```

> `deviceKey` 원본은 **이 응답에서만** 나갑니다. 이후 어떤 조회에도 실리지 않으므로
> (마스킹된 형태로도) 여기서 받아 두지 않으면 관리자 재발급 외에는 되찾을 수 없습니다.

---

#### `GET /api/v1/devices` — 기기 목록 조회

**인증**: `Authorization: Bearer {accessToken}`

소프트 삭제된 기기는 제외됩니다. `deviceKey`는 **응답에 포함되지 않습니다** — 마스킹된
값도 나가지 않습니다. 이 값은 MQTT 인증 자격증명이고, 화면은 기기를 `id`로 다룹니다.

**응답 200 OK**
```json
{
  "success": true,
  "data": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "name": "베란다 기기",
      "zone": "베란다1",
      "status": "ONLINE",
      "lastSeenAt": "2026-06-17T09:30:00+09:00",
      "createdAt": "2026-06-17T09:00:00+09:00"
    }
  ]
}
```

---

#### `GET /api/v1/devices/{id}` — 기기 단건 조회

**인증**: `Authorization: Bearer {accessToken}`

**오류**: `404 DEVICE_NOT_FOUND`

---

#### `DELETE /api/v1/devices/{id}` — 기기 삭제 (소프트 삭제)

**인증**: `Authorization: Bearer {accessToken}`

**응답 204 No Content**

---

#### `POST /api/v1/devices/{id}/command` — 기기 제어 명령

**인증**: `Authorization: Bearer {accessToken}`

MQTT `nook/{deviceId}/command` 토픽으로 ESP32에 명령을 발행합니다.

**요청**
```json
{
  "action": "water",
  "duration": 5
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `action` | string | 영문자·숫자·`_`만 허용 | 명령 종류 (`water`, `light_on` 등) |
| `duration` | integer | nullable | 명령 지속 시간 (초) |

**오류**: `404 DEVICE_NOT_FOUND`, `503 MQTT_DISABLED`

---

### DeviceSetting (기기 설정 / 급수 스케줄)

---

#### `GET /api/v1/devices/{deviceId}/settings` — 기기 설정 조회

**인증**: `Authorization: Bearer {accessToken}`

**응답 200 OK**
```json
{
  "success": true,
  "data": {
    "id": "...",
    "deviceId": "...",
    "cropType": "상추",
    "waterIntervalMin": 60,
    "waterDurationSec": 5,
    "isActive": true,
    "updatedAt": "2026-06-17T09:00:00+09:00"
  }
}
```

**오류**: `404 DEVICE_NOT_FOUND`, `404 SETTING_NOT_FOUND`

---

#### `PUT /api/v1/devices/{deviceId}/settings` — 기기 설정 저장/수정

**인증**: `Authorization: Bearer {accessToken}`

저장과 동시에 급수 스케줄러가 자동 등록/변경됩니다.  
`isActive=false`로 설정 시 스케줄러가 취소됩니다.

**요청**
```json
{
  "cropType": "상추",
  "waterIntervalMin": 60,
  "waterDurationSec": 5,
  "isActive": true
}
```

**응답 200 OK** — 저장된 설정 반환

---

### Sensor (센서 데이터)

---

#### `GET /api/v1/devices/{deviceId}/sensor` — 센서 데이터 조회

**인증**: `Authorization: Bearer {accessToken}`

**쿼리 파라미터**

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| `from` | ISO-8601 | O | 시작 일시 (`2026-06-17T00:00:00+09:00`) |
| `to` | ISO-8601 | O | 종료 일시 |

> **범위 상한 24시간.** 원본 데이터는 기기당 30초에 한 건씩 쌓이므로, 상한이 없으면
> 날짜 하나를 잘못 적는 것만으로 수백만 행이 응답에 실린다. 더 긴 기간은
> `/sensor/history` 가 시간별로 집계해서 준다(최대 366일).
>
> **오류**: `400 INVALID_TIME_RANGE`(시작이 종료보다 뒤), `400 TIME_RANGE_TOO_WIDE`(범위 초과)

**응답 200 OK** (최신순 정렬)
```json
{
  "success": true,
  "data": [
    {
      "time": "2026-06-17T09:30:00+09:00",
      "temperature": 25.50,
      "humidity": 60.00,
      "co2": 400.00
    }
  ]
}
```

---

### MQTT 토픽 (내부 통신)

| 토픽 | 방향 | 발행자 | 설명 |
|------|------|--------|------|
| `nook/{deviceId}/sensor` | ESP32 → API | ESP32 | 센서 데이터 JSON |
| `nook/{deviceId}/status` | ESP32 → API | ESP32 | `"online"` / `"offline"` |
| `nook/{deviceId}/command` | API → ESP32 | nook-api | 제어 명령 JSON |

---

## JWT 토큰 구조

```
Header: { "alg": "HS512" }
Payload: {
  "jti": "UUID (토큰 고유 ID)",
  "sub": "userId (UUID)",
  "iat": 발급 epoch,
  "exp": 만료 epoch
}
```

알고리즘: HMAC-SHA512 (`HS512`) / 만료: Access 30분, Refresh 7일
