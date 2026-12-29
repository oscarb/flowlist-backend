package se.oscarb.flowlist.common.testing

import com.redis.testcontainers.RedisContainer
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean

/** Real Redis for tests in any module: `@Import(RedisTestConfiguration::class)`. */
@TestConfiguration(proxyBeanMethods = false)
class RedisTestConfiguration {

    @Bean
    @ServiceConnection
    fun redisContainer() = RedisContainer(composeImage("redis"))
}
