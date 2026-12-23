package se.oscarb.flowlist

import com.redis.testcontainers.RedisContainer
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.rabbitmq.RabbitMQContainer
import org.testcontainers.utility.DockerImageName

/**
 * Real Postgres, Redis and RabbitMQ for tests that start the whole app.
 *
 * `@ServiceConnection` hands each container's host, port and credentials to Spring Boot,
 * so tests need no URLs in config and ignore whatever the active profile says.
 * The containers live as long as the Spring context; Spring caches contexts across test classes.
 * Image tags come from deploy/compose.yml, passed in as system properties by app/build.gradle.kts.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun postgresContainer() = PostgreSQLContainer(image("postgres"))

    @Bean
    @ServiceConnection
    fun redisContainer() = RedisContainer(image("redis"))

    @Bean
    @ServiceConnection
    fun rabbitMqContainer() = RabbitMQContainer(image("rabbitmq"))

    private fun image(name: String): DockerImageName =
        DockerImageName.parse(
            requireNotNull(System.getProperty("image.$name")) { "image.$name not set; run tests through Gradle" },
        )
}
