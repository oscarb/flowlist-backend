package se.oscarb.flowlist.common.testing

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.postgresql.PostgreSQLContainer

/**
 * Real Postgres for database tests in any module: `@Import(PostgresTestConfiguration::class)`.
 * Flyway comes with it, so the schema is built from the migrations on the test's classpath.
 *
 * `@ServiceConnection` hands the container's host, port and credentials to Spring Boot,
 * so tests need no URLs in config and ignore whatever the active profile says.
 * The container lives as long as the Spring context; Spring caches contexts across test classes.
 */
@TestConfiguration(proxyBeanMethods = false)
class PostgresTestConfiguration {

    @Bean
    @ServiceConnection
    fun postgresContainer() = PostgreSQLContainer(composeImage("postgres"))
}
