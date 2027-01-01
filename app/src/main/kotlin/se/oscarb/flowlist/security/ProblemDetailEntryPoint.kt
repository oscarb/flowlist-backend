package se.oscarb.flowlist.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerExceptionResolver
import se.oscarb.flowlist.common.domain.InvalidAccessTokenException

/**
 * Answers requests that are stopped by the security filters. They run before Spring MVC, so exceptions
 * there don't reach `ApiExceptionHandler` by themselves. This passes one on, so that every error looks the same.
 */
@Component
class ProblemDetailEntryPoint(
    @Qualifier("handlerExceptionResolver") private val exceptions: HandlerExceptionResolver,
) : AuthenticationEntryPoint {

    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        val handled = exceptions.resolveException(request, response, null, InvalidAccessTokenException())
        // Never let an unhandled one end as an empty 200
        if (handled == null) response.sendError(HttpServletResponse.SC_UNAUTHORIZED)
    }
}
