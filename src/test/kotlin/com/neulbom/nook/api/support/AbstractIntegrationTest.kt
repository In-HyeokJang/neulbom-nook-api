package com.neulbom.nook.api.support

import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * 통합 테스트 공통 기반.
 *
 * ## 왜 격리가 필요한가
 *
 * Postgres 컨테이너는 전체 실행에서 하나이고 Spring 컨텍스트도 캐시돼 재사용된다. 즉 아무것도
 * 안 하면 앞선 테스트가 만든 행이 다음 테스트에 그대로 남는다. 이 저장소의 통합 테스트는
 * 대부분 `@BeforeEach`에서 **고정 이메일**로 사용자를 만들기 때문에(`self-admin@nook.com` 등),
 * 같은 클래스의 두 번째 테스트가 unique 위반으로 죽는다. 여러 클래스가 같은 이메일을 쓰는
 * 경우도 있어 실행 순서에 따라 결과가 달라진다.
 *
 * 코드가 아니라 순서 때문에 빨개지는 스위트는 배포 게이트로 쓸 수 없다. 그래서 지금
 * `deploy.yml`에 `-x test`가 붙어 있고, 이 클래스는 그걸 떼기 위한 전제다.
 *
 * ## 두 가지 격리 모드
 *
 * - **기본 — 테스트마다 전체 truncate.** 각 테스트가 자기 픽스처를 처음부터 만든다.
 * - **[ScenarioIsolation] 표시 — 클래스마다 1회.** `@TestMethodOrder`로 흐름을 쓰는
 *   클래스용이다(가입 → 기기 등록 → 목록 확인). 매번 지우면 시나리오가 성립하지 않는다.
 *
 * 두 모드 모두 **클래스 진입 시 한 번**은 반드시 비운다. 하위 클래스가 `@BeforeAll`에서
 * 픽스처를 심는 경우가 있는데(가입 후 토큰 확보), JUnit이 상위 `@BeforeAll`을 먼저 돌리므로
 * 그 픽스처는 깨끗한 DB 위에 놓인다. 순서를 반대로 하면 심자마자 지우게 된다.
 *
 * `@TestInstance(PER_CLASS)`는 위 `@BeforeAll`이 Spring 주입을 받은 인스턴스 메서드여야 해서
 * 필요하다(static이면 `JdbcTemplate`을 못 받는다). 이 애노테이션은 상속되므로 하위 클래스는
 * 따로 선언하지 않아도 된다.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AbstractIntegrationTest {

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    /** 클래스 진입 시 1회. 하위 클래스의 `@BeforeAll` 픽스처보다 먼저 돈다. */
    @BeforeAll
    fun truncateBeforeClass() = truncateAllTables()

    /** 시나리오 클래스가 아니면 테스트마다 비운다. */
    @BeforeEach
    fun truncateBeforeEachUnlessScenario() {
        if (!javaClass.isAnnotationPresent(ScenarioIsolation::class.java)) truncateAllTables()
    }

    /**
     * `public` 스키마의 모든 테이블을 비운다.
     *
     * 목록을 코드에 적지 않고 카탈로그에서 읽는다 — 새 마이그레이션이 테이블을 추가할 때마다
     * 여기를 고쳐야 한다면 언젠가 빠뜨리고, 그 순간 다시 순서 의존 스위트로 돌아간다.
     *
     * 한 문장에 전부 넣는 이유는 외래키다. Postgres는 참조하는 테이블이 같은 TRUNCATE 목록에
     * 없으면 거부한다(대상이 비어 있어도 마찬가지다). `sensor_data`는 하이퍼테이블이지만
     * TimescaleDB 2.x에서 TRUNCATE가 지원된다.
     *
     * `flyway_schema_history`만 남긴다. 이걸 지우면 다음 컨텍스트에서 마이그레이션이 처음부터
     * 다시 돌아 스키마가 통째로 뒤집힌다.
     */
    private fun truncateAllTables() {
        val tables = jdbcTemplate.queryForList(
            "SELECT quote_ident(tablename) FROM pg_tables WHERE schemaname = 'public' AND tablename <> ?",
            String::class.java,
            FLYWAY_HISTORY,
        )
        if (tables.isEmpty()) return
        jdbcTemplate.execute("TRUNCATE TABLE ${tables.joinToString(", ")} CASCADE")
    }

    companion object {

        /** Flyway 자신의 이력 테이블. 유일한 예외다. */
        private const val FLYWAY_HISTORY = "flyway_schema_history"

        // timescaledb is PostgreSQL-compatible — must declare substitute for TestContainers 1.16+
        private val TIMESCALE_IMAGE = DockerImageName
            .parse("timescale/timescaledb:2.16.1-pg16")
            .asCompatibleSubstituteFor("postgres")

        @JvmStatic
        private val postgres = PostgreSQLContainer<Nothing>(TIMESCALE_IMAGE).apply {
            withDatabaseName("nook_test")
            withUsername("nook")
            withPassword("nook")
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun overrideDataSource(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { postgres.jdbcUrl }
            registry.add("spring.datasource.username") { postgres.username }
            registry.add("spring.datasource.password") { postgres.password }
        }
    }
}
