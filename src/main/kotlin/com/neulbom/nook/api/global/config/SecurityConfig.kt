package com.neulbom.nook.api.global.config

import com.neulbom.nook.api.global.filter.DeviceKeyAuthenticationFilter
import com.neulbom.nook.api.global.jwt.JwtAuthenticationFilter
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val jwtAuthenticationFilter: JwtAuthenticationFilter,
    private val deviceKeyAuthenticationFilter: DeviceKeyAuthenticationFilter,
    @Value("\${cors.allowed-origin:http://localhost:3000}") private val corsAllowedOrigin: String,
    @Value("\${swagger.enabled:true}") private val swaggerEnabled: Boolean,
) {

    /**
     * Spring Security 필터 체인.
     * - Swagger UI는 `swagger.enabled` 환경변수로 prod에서 비활성화 가능
     * - CORS allowedMethods에 PATCH 포함 (수확 API 등 PATCH 엔드포인트 존재)
     *
     * @param http HttpSecurity 설정 DSL
     * @return 구성된 SecurityFilterChain
     */
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .cors { it.configurationSource(corsConfigurationSource()) }
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .exceptionHandling {
                it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
            }
            .authorizeHttpRequests { auth ->
                auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/signup").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh").permitAll()
                    // 계정 찾기 / 비밀번호 재설정 — 로그인하지 못하는 사용자가 쓰는 기능이므로 인증을 요구할 수 없다.
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/find-email").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/password/reset-request").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/password/reset").permitAll()
                    // 가입 화면 실시간 중복 확인 — 가입 전이라 토큰이 없다.
                    .requestMatchers(HttpMethod.GET, "/api/v1/auth/check-email").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/auth/check-nickname").permitAll()
                    .requestMatchers("/actuator/health", "/actuator/info").permitAll()

                // Swagger: prod 환경에서는 swagger.enabled=false 로 비활성화
                if (swaggerEnabled) {
                    auth.requestMatchers(
                        "/swagger-ui.html", "/swagger-ui/**",
                        "/v3/api-docs", "/v3/api-docs/**",
                    ).permitAll()
                }

                // 관리자 전용 — 기기 사전 발급(프로비저닝). anyRequest(USER)보다 먼저 매칭돼야 한다.
                auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                    .requestMatchers("/api/v1/sensor/**").hasAnyRole("USER", "DEVICE")
                    .anyRequest().hasRole("USER")
            }
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(deviceKeyAuthenticationFilter, JwtAuthenticationFilter::class.java)
        return http.build()
    }

    /**
     * CORS 설정.
     * 허용 Origin은 `cors.allowed-origin` 환경변수로 제어합니다.
     * PATCH 메서드 포함 — 작물 수확 API 등에서 사용.
     *
     * @return CorsConfigurationSource
     */
    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val config = CorsConfiguration().apply {
            allowedOrigins = listOf(corsAllowedOrigin)
            allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            allowedHeaders = listOf("*")
            allowCredentials = true
            maxAge = 3600L
        }
        return UrlBasedCorsConfigurationSource().also {
            it.registerCorsConfiguration("/api/**", config)
        }
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()
}

