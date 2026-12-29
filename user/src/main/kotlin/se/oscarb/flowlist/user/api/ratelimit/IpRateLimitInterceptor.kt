package se.oscarb.flowlist.user.api.ratelimit

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import se.oscarb.flowlist.user.infra.ratelimit.IpRateLimiter

/** Applies [IpRateLimit]. Runs before the body is read, so invalid requests count too. */
@Component
class IpRateLimitInterceptor(private val rateLimiter: IpRateLimiter) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val limit = (handler as? HandlerMethod)?.getMethodAnnotation(IpRateLimit::class.java) ?: return true
        // remoteAddr is the caller's address, also behind Cloudflare (ADR-029).
        // Over the limit this throws, and UserExceptionHandler answers.
        rateLimiter.count(limit.name, request.remoteAddr, limit.perHour, limit.perDay)
        return true
    }
}

@Component
class IpRateLimitConfig(private val interceptor: IpRateLimitInterceptor) : WebMvcConfigurer {

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(interceptor)
    }
}
