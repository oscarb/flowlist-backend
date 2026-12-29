package se.oscarb.flowlist.user.api.ratelimit

/**
 * Limits how often one IP address can call this controller method. Many people can share an address
 * (offices, mobile networks), so be generous.
 *
 * @property name part of the Redis key. Each name has its own counters.
 */
@Target(AnnotationTarget.FUNCTION)
annotation class IpRateLimit(val name: String, val perHour: Int, val perDay: Int)
