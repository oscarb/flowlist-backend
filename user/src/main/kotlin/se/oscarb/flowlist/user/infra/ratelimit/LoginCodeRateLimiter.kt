package se.oscarb.flowlist.user.infra.ratelimit

import org.springframework.core.io.ClassPathResource
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import java.time.Duration

/**
 * Limits the login codes per email. Each code allows five guesses, so this is what limits guessing:
 * 50 a day, or just under a 2% chance to get into one account in a year of trying (ADR-026).
 */
@Component
class LoginCodeRateLimiter(private val redis: StringRedisTemplate) {

    /**
     * Counts one code for [normalizedEmail]. A successful login doesn't reset the counters: that
     * would give an attacker new guesses each time the owner logs in.
     *
     * @throws TooManyLoginCodesException if a limit is reached
     * @throws LoginCodesUnavailableException if Redis doesn't answer or is full
     */
    fun count(normalizedEmail: String) {
        val keys = WINDOWS.map { "$KEY_PREFIX:${it.name}:$normalizedEmail" }
        val args = WINDOWS.flatMap { listOf(it.limit.toString(), it.length.toSeconds().toString()) }

        val secondsToWait = try {
            redis.execute(SCRIPT, keys, *args.toTypedArray())
        } catch (e: DataAccessException) {
            throw LoginCodesUnavailableException(e)
        }

        if (secondsToWait > 0) throw TooManyLoginCodesException(Duration.ofSeconds(secondsToWait))
    }

    /** Starts at the first code, not on the clock. */
    private class Window(val name: String, val limit: Int, val length: Duration)

    private companion object {
        const val KEY_PREFIX = "rate-limit:login-code"

        val WINDOWS = listOf(
            Window("hour", limit = 5, length = Duration.ofHours(1)),
            Window("day", limit = 10, length = Duration.ofDays(1)),
        )

        // javaObjectType: Spring needs java.lang.Long, not the primitive
        val SCRIPT: RedisScript<Long> =
            RedisScript.of(ClassPathResource("redis/rate_limit.lua"), Long::class.javaObjectType)
    }
}
