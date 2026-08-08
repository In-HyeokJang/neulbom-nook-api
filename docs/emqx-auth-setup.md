# EMQX 인증/인가 설정 런북 (익명 차단 + HTTP 인증위임 + ACL)

> **먼저 확인하세요.** 아래 절차는 **EMQX 5.x** 대시보드 기준입니다. 적용 전 대시보드
> (`http://<ec2>:18083`) 좌측 하단 또는 About/System 정보에서 브로커 버전을 확인하세요.
> 브로커가 **4.x**라면 화면 구성, HTTP 인증 응답 매핑(4.x는 HTTP 상태 코드 200/0/1
> 기반 판정 등 5.x와 다름), ACL 규칙 문법(4.x `acl.conf` 라인 기반 문법)이 이 문서와
> 다릅니다. 그 경우 EMQX 4.x 공식 문서의 "HTTP 인증(authentication)"과 "ACL"
> 섹션을 참고해 아래 내용을 상응하는 4.x 개념으로 바꿔 적용하세요.
>
> 이 문서는 EMQX 5.x를 기준으로 작성되었으며, 실제 브로커에 적용/검증하는 것은
> 운영자(타스님) 몫입니다. 이 문서 자체는 설정을 적용하지 않습니다.

## 목적

- **익명 접속 차단**: 자격증명 없이 브로커에 붙는 클라이언트를 막는다.
- **device_key 기반 인증(백엔드 위임)**: 기기가 보내는 `username`(= device.id)과
  `password`(= device_key)를 nook-api 백엔드가 검증하고, EMQX는 그 결과만 신뢰한다.
- **기기별 토픽 격리(ACL)**: 각 기기는 자신의 토픽(`nook/<자기 device.id>/#`)만
  publish/subscribe할 수 있고, 다른 기기의 토픽에는 접근할 수 없다.

## 대상 환경

- EC2에서 실행 중인 EMQX 5.x
- 대시보드: `http://<ec2>:18083`
- 연동 대상 백엔드(nook-api): `POST https://54.180.153.37.nip.io/internal/mqtt/auth`
  - 헤더: `X-Internal-Token: <INTERNAL_MQTT_TOKEN과 동일 값>`, `Content-Type: application/json`
  - 이 엔드포인트는 EMQX 전용이며 JWT 인증 없이 열려 있고, 대신 `X-Internal-Token`
    헤더 값이 백엔드의 `INTERNAL_MQTT_TOKEN` 환경변수 값과 일치해야만 응답한다.
    불일치 시 401을 반환하므로 EMQX 쪽 헤더 설정에 반드시 같은 값을 넣어야 한다.
- 기기(펌웨어) 접속 방식: MQTT CONNECT 시 `username = <device.id>`,
  `password = <device_key>`

실제 토큰/비밀번호 값은 이 문서에 적지 않는다. EMQX 설정 화면에 입력할 때는
백엔드 배포 환경의 `INTERNAL_MQTT_TOKEN` 값을 그대로 복사해 사용한다.

---

## 1) 익명 접속 차단

EMQX 5.x 대시보드 좌측 메뉴 **Access Control > Authentication** 으로 이동한다.

- 이 페이지 상단(또는 설정)에 전역 **"Allow Anonymous Connections"** (익명 접속 허용)
  스위치가 있다. 이를 **꺼짐(Disable)**으로 설정한다.
- 설정 파일(`emqx.conf` 등)로 관리하는 경우 상당 항목은 `allow_anonymous = false` 이다.
- 주의: 이 스위치를 끄기 **전에** 2번(HTTP 인증)과 4번(백엔드 계정)을 먼저 구성해
  두는 것을 권장한다. 순서를 반대로 하면 인증 소스가 없는 상태에서 모든 연결이
  끊길 수 있다.

## 2) HTTP 인증(Authentication) 추가 — 백엔드 위임

**Access Control > Authentication > Create(우측 상단 "+")** 에서 인증 소스 종류로
**HTTP Server**를 선택한다.

설정 값:

| 항목 | 값 |
|---|---|
| Mechanism | Password-Based |
| Backend | HTTP Server |
| Method | POST |
| URL | `https://54.180.153.37.nip.io/internal/mqtt/auth` |
| Headers | `X-Internal-Token: <INTERNAL_MQTT_TOKEN과 동일 값>`, `Content-Type: application/json` |
| Body 형식 | JSON |
| Body 내용 | `{ "clientid": "${clientid}", "username": "${username}", "password": "${password}" }` |

`${clientid}`, `${username}`, `${password}`는 EMQX가 CONNECT 패킷 값으로 치환하는
플레이스홀더이며, 그대로 문자열로 입력한다(백엔드 `MqttAuthRequest`의 필드명과
동일하게 매핑되어야 한다).

**EMQX 5.x가 기대하는 응답 판정 규약**:

- HTTP 상태 코드는 `200`이어야 한다.
- 응답 바디는 JSON이며 `result` 필드로 판정한다.
  - `{"result": "allow"}` → 인증 성공(연결 허용)
  - `{"result": "deny"}` → 인증 거부(연결 거부)
  - (참고: EMQX 5.x는 `"ignore"`도 지원해 다음 인증 소스로 넘기지만, 이 구성은
    HTTP 인증 소스 하나만 쓰므로 `ignore`는 사용하지 않는다.)
- nook-api의 `POST /internal/mqtt/auth`는 정확히 이 규약(`{"result":"allow"|"deny"}`,
  HTTP 200)으로 응답하도록 구현되어 있으므로 별도 응답 매핑 설정 없이 그대로
  연동하면 된다.
- `X-Internal-Token` 값이 백엔드의 `INTERNAL_MQTT_TOKEN`과 다르면 백엔드가 401을
  반환한다. 이 경우 EMQX 쪽에서는 인증 실패로 처리되어 모든 연결이 거부되니,
  대시보드에서 저장 직후 테스트 커넥션(또는 3번 항목의 mosquitto 검증)으로
  반드시 확인한다.

저장 후 Authentication 목록에 이 HTTP 소스가 활성 상태로 보이는지 확인한다.

## 3) 인가(Authorization / ACL) — 기기별 토픽 격리

**Access Control > Authorization** 으로 이동한다. 두 가지 방법 중 하나를 쓴다.
운영 편의상 **A안(Built-in Database, 플레이스홀더 규칙)**을 권장한다.

### A안: Built-in Database에 플레이스홀더 규칙 추가

**Access Control > Authorization > Sources**에서 **Built-in Database**를 인가 소스로
추가(없다면 Create)한다. 그 안의 **Permissions**(또는 규칙 목록)에 아래 규칙을
클라이언트 단위가 아니라 **전역 매치 규칙**으로 추가한다:

- Permission: `Allow`
- Action: `Publish` 및 `Subscribe` (또는 `All`)
- Topic: `nook/${username}/#`

이 규칙은 `${username}`이 실제로 연결한 클라이언트의 username(= device.id)으로
치환되어 평가되므로, 각 기기는 자신의 device.id가 들어간 토픽 트리만 접근할 수
있다. 이 규칙 아래(우선순위상 나중)에 기본값(default action)을 `Deny`로 둔다
(Authorization 설정 화면 상단의 "Deny" 기본 동작을 그대로 두면 된다 — 명시적으로
허용되지 않은 나머지는 전부 거부).

### B안: authorization 설정 파일에 규칙 작성(참고)

대시보드 대신 설정으로 관리하는 경우 개념적으로는 다음과 같은 규칙이다(정확한
키/문법은 실제 배포 버전의 EMQX 5.x 문서에서 재확인):

```
{allow, all, publish,   ["nook/${username}/#"]}.
{allow, all, subscribe, ["nook/${username}/#"]}.
{deny,  all, all,       ["#"]}.
```

### 순서 주의

- 규칙 목록에서 이 device 규칙이 4번(백엔드 계정 `nook/#` 전체 허용) 규칙보다
  **아래**에 있으면 안 된다 — EMQX 인가는 규칙을 순서대로 평가해 먼저 매치되는
  것을 적용하므로, 백엔드 계정처럼 넓은 권한이 필요한 규칙과 기기별 좁은 권한
  규칙이 서로 충돌하지 않게 순서를 확인한다(구체적으로는 4번 계정은 username이
  device.id 형식이 아니므로 `nook/${username}/#` 패턴과 실제로 충돌하지 않지만,
  화면에서 규칙 순서를 눈으로 확인해 둔다).

## 4) 백엔드(nook-api) 자신의 접속 보전 — 중요

nook-api는 `MQTT_USERNAME` / `MQTT_PASSWORD` 환경변수로 브로커에 접속해
`nook/#` 전체를 구독하며 센서 데이터를 수신한다(`MQTT_CLIENT_ID`는 기본
`nook-api-prod`). 이 계정의 username은 device.id 형식이 아니므로:

- 2번의 HTTP 인증 위임(`/internal/mqtt/auth`)으로 보내면 백엔드가 `device.id`
  형식이 아닌 username을 찾지 못해 **deny**로 응답할 수 있다.
- 3번의 `nook/${username}/#` ACL 규칙만으로는 `nook/#` 전체 구독 권한을 주지
  못한다(자기 자신의 이름이 들어간 토픽만 허용되므로).

따라서 이 계정은 **별도의 built-in 계정 + 별도의 전체 허용 ACL 규칙**으로
처리한다.

1. **Access Control > Authentication**에서 HTTP 소스와 별개로(또는 같은 화면에서
   다중 인증 소스로) **Built-in Database** 인증 소스를 추가하고, 여기에
   nook-api가 실제로 접속에 쓰는 `MQTT_USERNAME` / `MQTT_PASSWORD` 값과 동일한
   계정을 하나 등록한다. (여러 인증 소스를 등록하면 EMQX는 순서대로 시도하며,
   Built-in Database에 등록된 계정이면 그 결과를 쓰고, 없으면 다음 소스인 HTTP로
   넘어간다 — 이 순서(Built-in Database가 HTTP보다 먼저 오도록)를
   Authentication 목록 화면에서 확인/조정한다.)
2. **Access Control > Authorization**의 Built-in Database 규칙에, 이 계정
   전용으로 `nook/#` 전체에 대한 `Allow`(Publish/Subscribe 또는 All) 규칙을
   3번의 기기용 규칙보다 **먼저(위)** 오도록 추가한다. 규칙은 클라이언트/사용자명
   기준으로 특정할 수 있으면(예: username이 nook-api 계정과 일치할 때만 적용)
   그렇게 좁혀서 등록한다.
3. 실제 값(비밀번호)은 이 문서에 적지 않는다 — 배포 환경의 `MQTT_USERNAME`,
   `MQTT_PASSWORD` 값을 그대로 옮겨 등록한다.

### 적용 후 확인

- 대시보드 **Clients** 메뉴에서 `nook-api-prod`(또는 배포된 `MQTT_CLIENT_ID` 값)
  클라이언트가 연결되어 남아있는지 확인한다.
- 해당 클라이언트의 Subscriptions에 `nook/#`이 보이는지 확인한다.
- 센서 데이터가 실제로 백엔드에 계속 수신되는지(로그 또는 DB) 확인한다.

이 단계를 건너뛰고 익명 차단 + ACL만 적용하면 백엔드 자신의 구독이 끊겨
센서 수신이 전면 중단될 수 있으니, 반드시 1)~4)를 모두 적용한 뒤 이 확인
단계까지 마친다.

## 5) 검증 (mosquitto 클라이언트)

아래 명령은 EC2에 mosquitto 클라이언트가 설치되어 있다고 가정한다
(`mosquitto_pub` / `mosquitto_sub`). `<ec2>`는 브로커 호스트, `<device.id>` /
`<device_key>`는 실제 등록된 기기의 자격증명으로 바꾼다.

```bash
# 정상: 유효한 자격증명으로 자기 토픽에 publish → 성공해야 함
mosquitto_pub -h <ec2> -p 1883 -u <device.id> -P <device_key> \
  -t "nook/<device.id>/sensor" -m '{"temperature":25}'

# 거부: 같은 자격증명으로 남의 토픽에 publish → ACL로 거부되어야 함
mosquitto_pub -h <ec2> -p 1883 -u <device.id> -P <device_key> \
  -t "nook/<다른-device.id>/sensor" -m 'x'

# 거부: 익명 접속 → 익명 차단으로 CONNECT 자체가 거부되어야 함
mosquitto_pub -h <ec2> -p 1883 -t "nook/x/sensor" -m 'x'
```

기대 결과:

- 첫 번째 명령은 별다른 오류 없이 종료(publish 성공).
- 두 번째 명령은 CONNACK은 성공하되 PUBLISH가 거부되거나(EMQX 로그에 ACL deny
  기록), publish 자체가 broker 쪽에서 끊기는 형태로 실패한다.
- 세 번째 명령은 CONNECT 단계에서 거부되어(`Connection Refused: not
  authorised` 류 오류) 접속 자체가 실패한다.

추가로 EMQX 대시보드의 **Monitoring/Logs**에서 각 시도에 대한 인증/인가 로그를
같이 확인하면 원인 파악이 쉽다.

---

## 6) 설정 파일로 적용하기 (API-16)

위 1)~4)는 대시보드에서 사람이 클릭해 넣는 절차다. 그 설정은 레포에 남지 않아서,
서버를 새로 세우면 아무도 정확한 값을 기억하지 못하고 누가 언제 무엇을 바꿨는지도
알 수 없다. 그래서 같은 내용을 파일로 옮겨 뒀다.

| 파일 | 내용 |
|---|---|
| `deploy/emqx/emqx.conf` | 인증 소스(HTTP 위임) + 인가 소스(파일 ACL) + `no_match = deny` |
| `deploy/emqx/acl.conf` | nook-api 전체 허용 / 기기별 `nook/${username}/#` / 나머지 거부 |

### 달라진 점 — 백엔드 계정을 손으로 등록하지 않는다

4번에서 nook-api 자신의 계정을 EMQX Built-in Database 에 따로 등록하라고 했는데,
그 단계가 없어졌다. `POST /internal/mqtt/auth` 가 기기뿐 아니라 **백엔드 자신의
계정(`MQTT_USERNAME` / `MQTT_PASSWORD`)도 함께 인증**하도록 바뀌었다.

이 단계를 빠뜨린 채 익명 접속만 차단하면 백엔드 구독이 끊겨 센서 수신이 전면
중단되는데, 그 실수를 아예 할 수 없게 만든 것이다. Built-in Database 인증 소스는
이제 필요 없으므로, 이미 만들어 뒀다면 지워도 된다.

### 적용 전 채워 넣을 값

`emqx.conf` 안의 `REPLACE-WITH-...` 두 곳을 실제 값으로 바꾼다. 이 파일에 실제 값을
적어 커밋하지 않는다 — 서버에서 채워 넣거나 배포 시 주입한다.

| 자리 | 값 |
|---|---|
| `url` | `https://<api-host>/internal/mqtt/auth` |
| `X-Internal-Token` | 백엔드 `.env` 의 `INTERNAL_MQTT_TOKEN` 과 같은 값 |

`acl.conf` 의 `{username, "nook-api"}` 는 배포 환경의 `MQTT_USERNAME` 값이어야 한다.
다르면 백엔드가 `nook/#` 을 구독하지 못한다.

### 적용 순서

⚠️ **아직 `docker-compose.ec2.yml` 에 마운트돼 있지 않다.** 잘못된 설정 파일은 브로커를
아예 못 뜨게 만들고, 그러면 급수 명령과 센서 수신이 동시에 멈춘다. 반드시 아래 순서로.

```bash
# 1. 현재 설정을 먼저 백업한다 (되돌릴 수 있어야 시작할 수 있다)
docker compose exec emqx tar czf - /opt/emqx/etc > emqx-etc-backup-$(date +%F).tgz

# 2. 파일을 컨테이너 안에 올려 두고 문법만 먼저 검사한다 (아직 재시작하지 않는다)
docker compose cp deploy/emqx/emqx.conf emqx:/tmp/emqx.conf
docker compose cp deploy/emqx/acl.conf  emqx:/tmp/acl.conf
docker compose exec emqx emqx ctl conf load /tmp/emqx.conf

# 3. 문법이 통과하면 docker-compose.ec2.yml 의 emqx 서비스에 볼륨을 추가한다
#      - ./emqx/emqx.conf:/opt/emqx/etc/emqx.conf:ro
#      - ./emqx/acl.conf:/opt/emqx/etc/acl.conf:ro
#    (EC2의 배포 디렉터리 기준 상대경로다 — 파일을 그쪽으로 함께 복사할 것)

# 4. EMQX 만 재시작한다. API/DB 는 건드리지 않는다.
docker compose up -d --force-recreate emqx

# 5. 5)번 검증을 전부 다시 돌린다. 특히 백엔드 구독이 살아 있는지 먼저 본다.
docker compose logs --tail=50 nook-api | grep -i mqtt
```

5번에서 백엔드 구독이 끊겼거나 기기가 붙지 못하면, 볼륨 설정을 빼고 다시 재시작한 뒤
1번 백업으로 되돌린다.

### 남은 수동 단계

대시보드 관리자 비밀번호(`EMQX_DASHBOARD__DEFAULT_PASSWORD`)와 위 `REPLACE-WITH-...`
값은 여전히 사람이 넣는다. 비밀값은 레포에 두지 않는다는 원칙 때문이고, 이건 없앨 수
있는 수동 단계가 아니다.
