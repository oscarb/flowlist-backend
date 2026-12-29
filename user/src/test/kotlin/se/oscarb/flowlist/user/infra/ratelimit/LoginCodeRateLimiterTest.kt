package se.oscarb.flowlist.user.infra.ratelimit

import com.redis.testcontainers.RedisContainer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import se.oscarb.flowlist.common.testing.RedisTestConfiguration
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The limits against real Redis. Deleting a counter stands in for waiting until its window ends. */
@DataRedisTest(properties = ["spring.data.redis.timeout=1s"])
@Import(RedisTestConfiguration::class, LoginCodeRateLimiter::class)
class LoginCodeRateLimiterTest(
    @Autowired private val limiter: LoginCodeRateLimiter,
    @Autowired private val redis: StringRedisTemplate,
    @Autowired private val container: RedisContainer,
) {

    @AfterEach
    fun deleteCounters() {
        redis.delete(redis.keys("rate-limit:*"))
    }

    @Test
    fun `an email gets 5 codes per hour`() {
        repeat(5) { limiter.count(ANNA) }

        val wait = assertBlocked()

        assertTrue(wait in Duration.ofMinutes(59)..Duration.ofHours(1), "wait $wait")
        // Another email has its own counters
        limiter.count("bob@example.com")
    }

    @Test
    fun `an email gets 10 codes per day`() {
        repeat(5) { limiter.count(ANNA) }
        endHour()
        repeat(5) { limiter.count(ANNA) }

        // Both windows are full, so the longer wait counts
        val wait = assertBlocked()
        assertTrue(wait in Duration.ofHours(23)..Duration.ofDays(1), "wait $wait")
        endHour()
        assertBlocked()

        redis.delete(DAY)
        limiter.count(ANNA)
    }

    @Test
    fun `blocked requests don't use up the day`() {
        repeat(5) { limiter.count(ANNA) }

        repeat(20) { assertBlocked() }

        assertEquals("5", redis.opsForValue().get(HOUR))
        assertEquals("5", redis.opsForValue().get(DAY))
    }

    @Test
    fun `later codes don't extend the windows`() {
        limiter.count(ANNA)
        redis.expire(HOUR, Duration.ofSeconds(100))
        redis.expire(DAY, Duration.ofSeconds(200))

        limiter.count(ANNA)

        assertTrue(redis.getExpire(HOUR) in 1..100)
        assertTrue(redis.getExpire(DAY) in 101..200)
    }

    @Test
    fun `simultaneous requests can't pass the limit together`() {
        val requests = 20
        val everyoneIsReady = CyclicBarrier(requests)

        val results = Executors.newFixedThreadPool(requests).use { executor ->
            val calls = List(requests) {
                Callable {
                    everyoneIsReady.await(30, TimeUnit.SECONDS)
                    runCatching { limiter.count(ANNA) }
                }
            }
            executor.invokeAll(calls).map { it.get() }
        }

        assertEquals(5, results.count { it.isSuccess })
        val failures = results.mapNotNull { it.exceptionOrNull() }
        assertTrue(failures.all { it is TooManyLoginCodesException }, "failed with $failures")
    }

    @Test
    fun `no codes while Redis hangs`() {
        val docker = container.dockerClient
        docker.pauseContainerCmd(container.containerId).exec()
        try {
            assertThrows<LoginCodesUnavailableException> { limiter.count(ANNA) }
        } finally {
            docker.unpauseContainerCmd(container.containerId).exec()
        }
    }

    @Test
    fun `no codes while Redis is full`() {
        redis.setMaxMemory("1")
        try {
            assertThrows<LoginCodesUnavailableException> { limiter.count(ANNA) }
        } finally {
            redis.setMaxMemory("0")
        }
    }

    private fun assertBlocked(): Duration =
        assertThrows<TooManyLoginCodesException> { limiter.count(ANNA) }.retryAfter

    private fun endHour() {
        redis.delete(HOUR)
    }

    private fun StringRedisTemplate.setMaxMemory(bytes: String) {
        execute { it.serverCommands().setConfig("maxmemory", bytes) }
    }

    private companion object {
        const val ANNA = "anna@example.com"
        const val HOUR = "rate-limit:login-code:hour:$ANNA"
        const val DAY = "rate-limit:login-code:day:$ANNA"
    }
}
