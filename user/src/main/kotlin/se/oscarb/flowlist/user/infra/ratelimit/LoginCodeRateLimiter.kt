package se.oscarb.flowlist.user.infra.ratelimit

import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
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
        val wait = try {
            redis.countRequest(KEY_PREFIX, normalizedEmail, WINDOWS)
        } catch (e: DataAccessException) {
            throw LoginCodesUnavailableException("counting failed: $e", e)
        }

        if (wait != null) throw TooManyLoginCodesException(wait)
    }

    private companion object {
        const val KEY_PREFIX = "rate-limit:login-code"

        val WINDOWS = listOf(
            RateLimitWindow("hour", limit = 5, length = Duration.ofHours(1)),
            RateLimitWindow("day", limit = 10, length = Duration.ofDays(1)),
        )
    }
}
