package com.neulbom.nook.api.global.exception

import com.neulbom.nook.api.domain.auth.MailDeliveryException
import com.neulbom.nook.api.global.mqtt.MqttPublishException
import com.neulbom.nook.api.global.response.ApiResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

@RestControllerAdvice
class GlobalExceptionHandler {

    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(BusinessException::class)
    fun handleBusinessException(e: BusinessException): ResponseEntity<ApiResponse<Nothing>> {
        // 비즈니스 예외는 예상 가능한 흐름이므로 WARN — 스택트레이스 없이 코드/상태만 기록해 traceId 로 추적
        log.warn("비즈니스 예외 [{}] {}: {}", e.errorCode, e.status, e.message)
        return ResponseEntity.status(e.status).body(ApiResponse.error(e.errorCode, e.message))
    }

    /**
     * MQTT 발행 실패 → 503.
     *
     * 이 경로가 없던 시절에는 발행 실패가 로그로만 남고 응답은 200이었다. 브로커가 죽어도
     * 화면에는 "명령을 보냈습니다"가 떴다는 뜻이다. 기기 제어는 지금 당장 안 되는 것이므로
     * 500(서버 잘못)이 아니라 503(지금은 못 함)이 맞다.
     *
     * 주의: 503이 아니라고 해서 기기가 명령을 받았다는 뜻은 아니다. 발행은 비동기라
     * 브로커까지 갔는지까지만 알 수 있다. 실제 실행 여부는 기기 ACK가 있어야 한다(X-1).
     */
    @ExceptionHandler(MqttPublishException::class)
    fun handleMqttPublishException(e: MqttPublishException): ResponseEntity<ApiResponse<Nothing>> {
        log.error("MQTT 발행 실패 — 503 반환. topic={}", e.topic, e)
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(
            ApiResponse.error(
                "MQTT_PUBLISH_FAILED",
                "명령을 기기로 보내지 못했습니다. 잠시 후 다시 시도해 주세요.",
            ),
        )
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationException(e: MethodArgumentNotValidException): ResponseEntity<ApiResponse<Nothing>> {
        val message = e.bindingResult.fieldErrors.firstOrNull()?.defaultMessage ?: "유효하지 않은 요청입니다."
        log.debug("검증 실패: {}", message)
        return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_ERROR", message))
    }

    /**
     * 메일 발송 실패 → 502.
     *
     * 관리자 강제 초기화에서만 여기까지 온다. 공개 재설정 요청은 계정 존재 노출을 막으려고
     * 실패를 삼키므로(성공/실패 응답이 같아야 한다) 이 경로를 타지 않는다.
     *
     * 502 인 이유: 우리 서버는 제 할 일을 했고 바깥(SMTP)이 응답하지 않은 것이다.
     * 관리자가 "서버가 고장났나"가 아니라 "메일 설정을 봐야겠다"로 읽어야 한다.
     */
    @ExceptionHandler(MailDeliveryException::class)
    fun handleMailDeliveryException(e: MailDeliveryException): ResponseEntity<ApiResponse<Nothing>> {
        log.error("메일 발송 실패 — 502 반환. to={}", e.recipient, e)
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(
            ApiResponse.error(
                "MAIL_DELIVERY_FAILED",
                "메일을 보내지 못했습니다. 재설정 링크는 발급되지 않았으니 잠시 후 다시 시도해 주세요.",
            ),
        )
    }

    /**
     * 읽을 수 없는 요청 본문 → 400.
     *
     * 깨진 JSON, 잘못된 인코딩(UTF-8 이 아닌 바이트), 타입이 안 맞는 필드(`"duration":"오초"`),
     * 아예 빈 본문이 여기로 온다. 핸들러가 없어서 지금까지는 전부 500 이었다.
     *
     * 500 은 "서버가 잘못했다"는 뜻이라 두 가지가 어긋난다. 클라이언트는 재시도하면
     * 될 것처럼 받아들이는데 같은 본문을 다시 보내면 영원히 같은 결과이고, 서버 쪽에서는
     * 남의 잘못이 에러 로그와 알림을 채워 진짜 장애를 가린다.
     *
     * 원인 메시지는 그대로 내보내지 않는다 — Jackson 예외 메시지에는 클래스 이름과
     * 필드 경로가 담겨 내부 구조가 새어 나간다. 상세는 로그에만 남긴다.
     */
    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadableBody(e: HttpMessageNotReadableException): ResponseEntity<ApiResponse<Nothing>> {
        log.warn("요청 본문을 읽을 수 없음: {}", e.mostSpecificCause.message)
        return ResponseEntity.badRequest().body(
            ApiResponse.error("MALFORMED_REQUEST", "요청 형식이 올바르지 않습니다."),
        )
    }

    /**
     * 경로/쿼리 파라미터 타입 불일치 → 400.
     *
     * `/devices/abc`(UUID 자리에 문자열), `?from=어제` 같은 요청이다. 같은 이유로 500 이었다.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleTypeMismatch(e: MethodArgumentTypeMismatchException): ResponseEntity<ApiResponse<Nothing>> {
        log.debug("파라미터 타입 불일치: name={}, value={}", e.name, e.value)
        return ResponseEntity.badRequest().body(
            ApiResponse.error("INVALID_PARAMETER", "'${e.name}' 값이 올바르지 않습니다."),
        )
    }

    /**
     * 필수 파라미터 누락 → 400.
     *
     * 센서 조회의 `from`/`to` 처럼 없으면 처리할 수 없는 값이 빠진 경우다.
     */
    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun handleMissingParameter(e: MissingServletRequestParameterException): ResponseEntity<ApiResponse<Nothing>> {
        log.debug("필수 파라미터 누락: {}", e.parameterName)
        return ResponseEntity.badRequest().body(
            ApiResponse.error("MISSING_PARAMETER", "'${e.parameterName}' 값이 필요합니다."),
        )
    }

    /**
     * JPA unique 제약 위반 등 DB 무결성 오류를 처리합니다.
     * 예: 이미 설정이 존재하는 기기에 중복 insert 시도
     */
    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrityViolation(e: DataIntegrityViolationException): ResponseEntity<ApiResponse<Nothing>> {
        log.warn("데이터 무결성 오류: {}", e.mostSpecificCause.message)
        return ResponseEntity.badRequest()
            .body(ApiResponse.error("DATA_CONFLICT", "데이터 충돌이 발생했습니다. 이미 존재하는 데이터일 수 있습니다."))
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ApiResponse<Nothing>> {
        log.error("Unhandled exception", e)
        return ResponseEntity.internalServerError()
            .body(ApiResponse.error("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다."))
    }
}
