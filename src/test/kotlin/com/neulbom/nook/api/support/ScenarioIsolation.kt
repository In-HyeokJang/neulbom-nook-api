package com.neulbom.nook.api.support

/**
 * "이 클래스의 테스트들은 하나의 시나리오다" 표시.
 *
 * [AbstractIntegrationTest]는 기본적으로 **테스트마다** DB를 비운다. 대부분의 통합 테스트가
 * `@BeforeEach`에서 고정 이메일로 사용자를 만들기 때문이다 — 안 지우면 두 번째 테스트가
 * unique 위반으로 죽는다.
 *
 * 그런데 일부 클래스는 `@TestMethodOrder`로 흐름을 쓴다. 1번에서 가입해 토큰을 얻고,
 * 2번에서 기기를 등록하고, 3번에서 목록에 그 기기가 있는지 본다. 여기서 매번 지우면
 * 시나리오 자체가 없어진다. 그런 클래스에 이 애노테이션을 달면 **클래스 진입 시 한 번만**
 * 비우고, 그 뒤로는 메서드 사이 상태를 그대로 둔다.
 *
 * 새 테스트를 쓸 때 기본값(테스트마다 초기화)을 먼저 시도할 것. 이 애노테이션은 순서에
 * 의존하는 테스트를 만든다는 뜻이고, 그런 테스트는 하나가 깨지면 뒤가 줄줄이 깨진다.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class ScenarioIsolation
