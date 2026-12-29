package se.oscarb.flowlist.user.infra.ratelimit

import com.redis.testcontainers.RedisContainer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import se.oscarb.flowlist.common.testing.RedisTestConfiguration
import se.oscarb.flowlist.user.domain.TooManyRequestsException
import java.time.Duration
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The limits against real Redis. Deleting a counter stands in for waiting until its window ends. */
@DataRedisTest(properties = ["spring.data.redis.timeout=1s"])
@Import(RedisTestConfiguration::class, IpRateLimiter::class)
@ExtendWith(OutputCaptureExtension::class)
class IpRateLimiterTest(
    @Autowired private val limiter: IpRateLimiter,
    @Autowired private val redis: StringRedisTemplate,
    @Autowired private val container: RedisContainer,
) {

    @AfterEach
    fun deleteCounters() {
        redis.delete(redis.keys("rate-limit:*"))
    }

    @Test
    fun `an address is limited per hour and per day`() {
        repeat(2) { count("203.0.113.7") }
        val hour = assertBlocked("203.0.113.7")
        redis.delete("rate-limit:ip:login:hour:203.0.113.7")
        count("203.0.113.7")
        val day = assertBlocked("203.0.113.7")

        assertTrue(hour in Duration.ofMinutes(59)..Duration.ofHours(1), "wait $hour")
        assertTrue(day in Duration.ofHours(23)..Duration.ofDays(1), "wait $day")
    }

    @Test
    fun `each address and endpoint has its own counters`() {
        repeat(2) { count("203.0.113.7") }
        assertBlocked("203.0.113.7")

        count("203.0.113.8")
        count("203.0.113.7", endpoint = "code")
    }

    @Test
    fun `IPv6 addresses in the same 64-bit network share a counter`() {
        count("2001:db8:1:2::1")
        count("2001:db8:1:2:ffff:ffff:ffff:ffff")

        assertBlocked("2001:db8:1:2:3:4:5:6")
        count("2001:db8:1:3::1")
    }

    @Test
    fun `loopback has no limit and logs nothing`(output: CapturedOutput) {
        for (address in listOf("127.0.0.1", "::1")) repeat(5) { count(address) }

        assertNoCounters()
        assertFalse("no IP limit" in output.all)
    }

    @Test
    fun `private addresses have no limit but log a warning`(output: CapturedOutput) {
        for (address in listOf("10.0.0.1", "172.18.0.1", "192.168.1.1", "169.254.0.1", "fd00::1", "fe80::1")) {
            repeat(5) { count(address) }
            assertContains(output.all, "The client IP is private ($address)")
        }

        assertNoCounters()
    }

    @Test
    fun `something that isn't an address has no limit but logs a warning`(output: CapturedOutput) {
        for (address in listOf("", "example.com", "203.0.113.7, 198.51.100.1")) repeat(5) { count(address) }

        assertNoCounters()
        assertContains(output.all, "The client IP isn't an IP address")
    }

    @Test
    fun `no limit while Redis hangs`(output: CapturedOutput) {
        repeat(2) { count("203.0.113.7") }
        val docker = container.dockerClient
        docker.pauseContainerCmd(container.containerId).exec()
        try {
            count("203.0.113.7")
        } finally {
            docker.unpauseContainerCmd(container.containerId).exec()
        }

        assertContains(output.all, "Requests can't be counted")
        assertFalse("203.0.113.7" in output.all)
    }

    private fun count(address: String, endpoint: String = "login") =
        limiter.count(endpoint, address, perHour = 2, perDay = 3)

    private fun assertBlocked(address: String): Duration =
        assertThrows<TooManyRequestsException> { count(address) }.retryAfter

    private fun assertNoCounters() = assertEquals(emptySet(), redis.keys("rate-limit:*"))
}
