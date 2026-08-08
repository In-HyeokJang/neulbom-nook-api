package com.neulbom.nook.api.global.config

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * `@Scheduled` 활성화.
 *
 * 급수 스케줄은 `DynamicSchedulerService` 가 자체 `ThreadPoolTaskScheduler` 로 돌린다
 * (기기마다 주기가 다르고 런타임에 바뀌므로 애노테이션으로 표현할 수 없다).
 * 여기서 켜는 것은 주기가 고정된 관리 작업들이다 — 지금은 기기 오프라인 스캔 하나.
 */
@Configuration
@EnableScheduling
class SchedulingConfig
