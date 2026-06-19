package com.neulbom.nook.api.global.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

/**
 * OpenAPI(Swagger UI) 전역 설정.
 *
 * 접속 URL: GET /swagger-ui.html
 * JSON 스펙: GET /v3/api-docs
 *
 * 보안 스킴: BearerAuth (Authorization: Bearer {accessToken})
 *
 * [FIX] @Profile("!prod") — 프로덕션 환경에서 Swagger UI/API Docs 비활성화
 * API 명세 노출로 인한 정보 유출 및 공격 표면 방지
 */
@Profile("!prod")
@Configuration
class SwaggerConfig {

    @Bean
    fun openAPI(): OpenAPI = OpenAPI()
        .info(
            Info()
                .title("Nook API")
                .version("v1")
                .description(
                    """
                    **늘봄(Neulbom) Nook 스마트팜 플랫폼 API**

                    ## 인증 방식
                    - **사용자 인증**: `Authorization: Bearer {accessToken}` 헤더
                    - **기기 인증**: `X-Device-Key: {deviceKey}` 헤더 (ESP32)

                    ## 공통 응답 형식
                    ```json
                    { "success": true, "data": {} }
                    { "success": false, "error": { "code": "ERROR_CODE", "message": "설명" } }
                    ```
                    """.trimIndent(),
                ),
        )
        .components(
            Components().addSecuritySchemes(
                "BearerAuth",
                SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
                    .description("로그인 또는 회원가입 후 발급된 accessToken을 입력하세요."),
            ),
        )
        .addSecurityItem(SecurityRequirement().addList("BearerAuth"))
}
