package se.oscarb.flowlist.user.infra.ratelimit

import org.springframework.core.io.ClassPathResource
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import java.time.Duration

/** At most [limit] requests per [length]. Starts at the first request, not on the clock. */
internal class RateLimitWindow(val name: String, val limit: Int, val length: Duration)

/**
 * Counts one request in all [windows], unless one of them is full. The counters are named
 * `keyPrefix:window:subject`.
 *
 * @return null if the request was counted, otherwise how long to wait
 */
internal fun StringRedisTemplate.countRequest(
    keyPrefix: String,
    subject: String,
    windows: List<RateLimitWindow>,
): Duration? {
    val keys = windows.map { "$keyPrefix:${it.name}:$subject" }
    val args = windows.flatMap { listOf(it.limit.toString(), it.length.toSeconds().toString()) }
    val secondsToWait = execute(SCRIPT, keys, *args.toTypedArray())
    return if (secondsToWait > 0) Duration.ofSeconds(secondsToWait) else null
}

// javaObjectType: Spring needs java.lang.Long, not the primitive
private val SCRIPT: RedisScript<Long> =
    RedisScript.of(ClassPathResource("redis/rate_limit.lua"), Long::class.javaObjectType)
