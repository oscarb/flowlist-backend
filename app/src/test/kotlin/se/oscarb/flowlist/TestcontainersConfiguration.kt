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
 * Keep the image versions in step with compose.yml and deploy/compose.yml.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun postgresContainer() = PostgreSQLContainer(DockerImageName.parse("postgres:19.0"))

    @Bean
    @ServiceConnection
    fun redisContainer() = RedisContainer(DockerImageName.parse("redis:8.12.2"))

    @Bean
    @ServiceConnection
    fun rabbitMqContainer() = RabbitMQContainer(DockerImageName.parse("rabbitmq:4.4.2"))
}
