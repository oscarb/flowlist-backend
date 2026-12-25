package se.oscarb.flowlist

import com.redis.testcontainers.RedisContainer
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.testcontainers.rabbitmq.RabbitMQContainer
import se.oscarb.flowlist.common.testing.PostgresTestConfiguration
import se.oscarb.flowlist.common.testing.composeImage

/**
 * Real Postgres, Redis and RabbitMQ for tests that start the whole app.
 * Tests of a single module's database code only need [PostgresTestConfiguration].
 */
@TestConfiguration(proxyBeanMethods = false)
@Import(PostgresTestConfiguration::class)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun redisContainer() = RedisContainer(composeImage("redis"))

    @Bean
    @ServiceConnection
    fun rabbitMqContainer() = RabbitMQContainer(composeImage("rabbitmq"))
}
