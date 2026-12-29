package se.oscarb.flowlist

import com.redis.testcontainers.RedisContainer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.QueryTimeoutException
import org.springframework.data.redis.core.StringRedisTemplate
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** The connection settings in application.yml, against a real Redis. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class RedisConnectionTest(
    @Autowired private val redis: StringRedisTemplate,
    @Autowired private val container: RedisContainer,
) {

    @AfterEach
    fun deleteCounter() {
        redis.delete(KEY)
    }

    @Test
    fun `a counter counts and expires`() {
        redis.opsForValue().increment(KEY)
        redis.expire(KEY, Duration.ofMinutes(1))

        assertEquals(2, redis.opsForValue().increment(KEY))
        // Incrementing keeps the expiry. -1 would mean that the key never expires
        assertTrue(redis.getExpire(KEY) in 1..60)
    }

    @Test
    fun `a command fails fast when Redis hangs`() {
        // Connect first: this is about an open connection that stops answering
        redis.opsForValue().increment(KEY)
        val docker = container.dockerClient

        // Pausing freezes the process but keeps its connections open
        docker.pauseContainerCmd(container.containerId).exec()
        val elapsed = try {
            measureTime {
                assertThrows<QueryTimeoutException> { redis.opsForValue().increment(KEY) }
            }
        } finally {
            // Other test classes share this container
            docker.unpauseContainerCmd(container.containerId).exec()
        }

        assertTrue(elapsed < 5.seconds, "took $elapsed")
    }

    private companion object {
        const val KEY = "test:redis-connection"
    }
}
