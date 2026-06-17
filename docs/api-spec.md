# Nook API 명세서

**버전**: v1  
**Base URL**: `https://api.nook.io/api/v1` (운영) / `http://localhost:8080/api/v1` (로컬)  
**Swagger UI**: `http://localhost:8080/swagger-ui.html`  
**OpenAPI JSON**: `http://localhost:8080/v3/api-docs`

---

## 인증 방식

### 사용자 인증 (JWT Bearer)
```
Authorization: Bearer {accessToken}
```
- `POST /auth/signup` 또는 `POST /auth/login` 응답의 `data.accessToken`을 사용
- 만료 시간: **30분** (운영), 1시간 (개발)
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
| `DEVICE_NOT_FOUND` | 404 | 기기를 찾을 수 없거나 권한 없음 |
| `SETTING_NOT_FOUND` | 404 | 기기 설정을 찾을 수 없음 |
| `USER_NOT_FOUND` | 404 | 사용자를 찾을 수 없음 |
| `MQTT_DISABLED` | 503 | MQTT 서비스 비활성화 상태 |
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
  "password": "password123"
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `email` | string | NotBlank, 이메일 형식 | 로그인 이메일 |
| `password` | string | NotBlank, 최소 8자 | 비밀번호 |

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

**응답 200 OK** — 새 토큰 쌍 반환

---

### Device (기기) — Phase 3~4 구현 완료

---

#### `POST /api/v1/devices` — 기기 등록

**인증**: `Authorization: Bearer {accessToken}`

`device_key`는 서버에서 UUID 기반 32자리 16진수로 자동 생성됩니다.
**⚠️ device_key는 이 응답에서만 전체 값이 노출됩니다. 이후 조회 시 마스킹 처리됩니다.**

**요청**
```json
{
  "name": "베란다 기기"
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `name` | string | NotBlank, 최대 100자 | 사용자 지정 기기명 |

**응답 201 Created**
```json
{
  "success": true,
  "data": {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "name": "베란다 기기",
    "deviceKey": "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4",
    "status": "OFFLINE",
    "lastSeenAt": null,
    "createdAt": "2026-06-16T12:00:00+09:00"
  }
}
```

---

#### `GET /api/v1/devices` — 기기 목록 조회

**인증**: `Authorization: Bearer {accessToken}`

소프트 삭제된 기기(`isActive=false`)는 목록에서 제외됩니다. `deviceKey`는 마스킹 처리됩니다.

**응답 200 OK**
```json
{
  "success": true,
  "data": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "name": "베란다 기기",
      "deviceKey": "a1b2c3...c3d4",
      "status": "ONLINE",
      "lastSeenAt": "2026-06-16T12:30:00+09:00",
      "createdAt": "2026-06-16T12:00:00+09:00"
    }
  ]
}
```

---

#### `GET /api/v1/devices/{id}` — 기기 단건 조회

**인증**: `Authorization: Bearer {accessToken}`

**경로 파라미터**: `id` — 기기 UUID

**응답 200 OK** — `deviceKey`는 마스킹 처리 (`a1b2c3d4...c3d4`)

**오류 응답 404** — `DEVICE_NOT_FOUND`

---

#### `DELETE /api/v1/devices/{id}` — 기기 삭제 (소프트 삭제)

**인증**: `Authorization: Bearer {accessToken}`

기기를 비활성화(`isActive=false`)합니다. 연결된 급수 스케줄도 자동 취소됩니다.

**응답 204 No Content**

**오류 응답 404** — `DEVICE_NOT_FOUND`

---

#### `POST /api/v1/devices/{id}/command` — 기기 제어 명령

**인증**: `Authorization: Bearer {accessToken}`

MQTT `nook/{deviceId}/command` 토픽으로 ESP32에 제어 명령을 발행합니다.

**요청**
```json
{
  "action": "water",
  "duration": 5
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `action` | string | NotBlank, 최대 50자 | 명령 종류 (`water`, `light_on`, `light_off` 등) |
| `duration` | integer | nullable | 명령 지속 시간 (초) |

**응답 200 OK**

**오류 응답**
- `404 DEVICE_NOT_FOUND` — 기기 없음
- `503 MQTT_DISABLED` — MQTT 서비스 비활성화 상태

---

### Sensor (센서 데이터) — Phase 3 구현 완료

---

#### `GET /api/v1/devices/{deviceId}/sensor` — 센서 데이터 조회

**인증**: `Authorization: Bearer {accessToken}`

**경로 파라미터**: `deviceId` — 기기 UUID

**쿼리 파라미터**:

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| `from` | string (ISO-8601) | O | 조회 시작 일시 (예: `2026-06-16T00:00:00+09:00`) |
| `to` | string (ISO-8601) | O | 조회 종료 일시 |

**응답 200 OK** (최신순 정렬)
```json
{
  "success": true,
  "data": [
    {
      "time": "2026-06-16T12:30:00+09:00",
      "temperature": 25.50,
      "humidity": 60.00,
      "co2": 400.00
    }
  ]
}
```

---

### DeviceSetting (기기 설정) — Phase 4 구현 완료

---

#### `GET /api/v1/devices/{deviceId}/settings` — 기기 설정 조회

**인증**: `Authorization: Bearer {accessToken}`

**응답 200 OK**
```json
{
  "success": true,
  "data": {
    "id": "550e8400-0000-0000-0000-000000000001",
    "deviceId": "550e8400-e29b-41d4-a716-446655440000",
    "cropType": "상추",
    "waterIntervalMin": 60,
    "waterDurationSec": 5,
    "isActive": true,
    "updatedAt": "2026-06-17T09:00:00+09:00"
  }
}
```

**오류 응답**
- `404 DEVICE_NOT_FOUND` — 기기 없음
- `404 SETTING_NOT_FOUND` — 설정 미존재

---

#### `PUT /api/v1/devices/{deviceId}/settings` — 기기 설정 저장/수정

**인증**: `Authorization: Bearer {accessToken}`

기기 설정을 저장하거나 수정합니다 (Upsert). 설정 저장과 동시에 급수 스케줄러가 자동으로 등록/변경됩니다.
`isActive=false`로 설정하면 급수 스케줄러가 취소됩니다.

**요청**
```json
{
  "cropType": "상추",
  "waterIntervalMin": 60,
  "waterDurationSec": 5,
  "isActive": true
}
```

| 필드 | 타입 | 제약 | 설명 |
|------|------|------|------|
| `cropType` | string | NotBlank, 최대 50자 | 작물 종류 |
| `waterIntervalMin` | integer | Min(1) | 급수 간격 (분) |
| `waterDurationSec` | integer | Min(1) | 급수 지속 시간 (초) |
| `isActive` | boolean | — | 스케줄러 활성화 여부 (기본값: true) |

**응답 200 OK** — 저장된 설정 정보 반환

**오류 응답**
- `400 VALIDATION_ERROR` — 유효성 오류
- `404 DEVICE_NOT_FOUND` — 기기 없음

---

### MQTT 토픽 (내부 통신)

| 토픽 | 방향 | 발행자 | 설명 |
|------|------|--------|------|
| `nook/{deviceId}/sensor` | ESP32 → API | ESP32 | 센서 데이터 (JSON) |
| `nook/{deviceId}/status` | ESP32 → API | ESP32 | `"online"` / `"offline"` |
| `nook/{deviceId}/command` | API → ESP32 | nook-api | 제어 명령 (JSON) |

**sensor 페이로드 예시:**
```json
{"temperature": 25.5, "humidity": 60.0, "co2": 400.0}
```

**command 페이로드 예시 (수동 명령):**
```json
{"action": "water", "duration": 5}
```

**command 페이로드 예시 (자동 급수 스케줄):**
```json
{"action": "water", "duration": 5}
```

---

## JWT 토큰 구조

```
Header: { "alg": "HS512" }
Payload: {
  "jti": "UUID (토큰 고유 ID)",
  "sub": "userId (UUID)",
  "iat": 발급시각 (epoch seconds),
  "exp": 만료시각 (epoch seconds)
}
```

알고리즘: HMAC-SHA512 (`HS512`)

---

## Phase 5 예정 API (미구현)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| `GET` | `/api/v1/users/me` | 내 프로필 조회 | Bearer |
| `PUT` | `/api/v1/users/me` | 프로필 수정 | Bearer |
| `DELETE` | `/api/v1/auth/logout` | 로그아웃 (Refresh 토큰 폐기) | Bearer |
| `GET` | `/api/v1/subscriptions` | 구독 정보 조회 | Bearer |
