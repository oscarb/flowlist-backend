package se.oscarb.flowlist.user.infra.ratelimit

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import se.oscarb.flowlist.user.domain.TooManyRequestsException
import java.net.Inet6Address
import java.net.InetAddress
import java.time.Duration

/**
 * Limits the requests per IP address and endpoint. A second layer on top of the limit per email, so
 * when it can't count, it lets the request through (ADR-027, ADR-030).
 */
@Component
class IpRateLimiter(private val redis: StringRedisTemplate) {

    /**
     * Counts one request to [endpoint] from [remoteAddress].
     *
     * @throws TooManyRequestsException if a limit is reached
     */
    fun count(endpoint: String, remoteAddress: String, perHour: Int, perDay: Int) {
        val network = networkToCount(remoteAddress) ?: return
        val windows = listOf(
            RateLimitWindow("hour", perHour, Duration.ofHours(1)),
            RateLimitWindow("day", perDay, Duration.ofDays(1)),
        )

        val wait = try {
            redis.countRequest("$KEY_PREFIX:$endpoint", network, windows)
        } catch (e: DataAccessException) {
            // Without the stack trace: this repeats for every request while Redis is down
            log.warn("Requests can't be counted, so there's no IP limit: {}", e.toString())
            null
        }

        if (wait != null) throw TooManyRequestsException(wait)
    }

    /** The address, or its /64 network for IPv6. Null if it isn't the address of one caller. */
    private fun networkToCount(remoteAddress: String): String? {
        val address = try {
            // Not getByName, which would look up anything that isn't an address in DNS
            InetAddress.ofLiteral(remoteAddress)
        } catch (_: IllegalArgumentException) {
            log.warn("The client IP isn't an IP address, so there's no IP limit")
            return null
        }

        return when {
            // Local development, and Docker's health check
            address.isLoopbackAddress -> null

            // The proxy's own address: everyone would share one counter
            address.isPrivate() -> {
                log.warn("The client IP is private ({}), so there's no IP limit. Is CF-Connecting-IP missing?", remoteAddress)
                null
            }

            // One home has at least a whole /64, so a limit per address would be easy to dodge
            address is Inet6Address ->
                InetAddress.getByAddress(address.address.copyOf(8).copyOf(16)).hostAddress + "/64"

            else -> address.hostAddress
        }
    }

    private fun InetAddress.isPrivate(): Boolean =
        isSiteLocalAddress || isLinkLocalAddress ||
            // fc00::/7, the private IPv6 range that Java has no method for
            (this is Inet6Address && (address[0].toInt() and 0xfe) == 0xfc)

    private companion object {
        const val KEY_PREFIX = "rate-limit:ip"
        val log: Logger = LoggerFactory.getLogger(IpRateLimiter::class.java)
    }
}
