package com.neulbom.nook.api.global.mqtt

/**
 * MQTT 발행이 브로커까지 가지 못한 경우.
 *
 * 예전에는 [MqttPublisher]가 이 실패를 로그만 남기고 삼켰다. 그래서 EMQX가 죽어 있어도
 * 급수 요청은 200을 받았고, 화면에는 "명령을 보냈습니다"가 떴다. 사용자는 물이 안 나오는
 * 이유를 알 방법이 없었다 — 서버 로그를 볼 수 있는 사람만 아는 실패였다.
 *
 * **여기서 잡히는 것과 아닌 것.** 아웃바운드 핸들러는 `async = true`라, 이 예외는 발행을
 * 넘기는 그 순간의 실패(브로커 미접속, 전송 자체 실패)만 잡는다. 브로커까지는 갔지만
 * 기기가 못 받은 경우는 잡지 못한다. 그건 기기가 결과를 되돌려줘야(ACK) 알 수 있고,
 * 그 작업은 X-1이다. 즉 이 예외가 없다고 해서 급수가 성공했다는 뜻은 아니다.
 */
class MqttPublishException(
    val topic: String,
    cause: Throwable? = null,
) : RuntimeException("MQTT 발행 실패. topic=$topic", cause)
