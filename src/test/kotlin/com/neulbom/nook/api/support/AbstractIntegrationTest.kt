package com.neulbom.nook.api.support

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

@SpringBootTest
@ActiveProfiles("test")
abstract class AbstractIntegrationTest {

    companion object {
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
