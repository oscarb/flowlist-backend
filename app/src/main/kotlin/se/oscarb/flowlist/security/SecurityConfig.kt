package se.oscarb.flowlist.security

import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.AuthenticationManagerResolver
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.config.annotation.web.HttpSecurityDsl
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher
import se.oscarb.flowlist.common.infra.security.JwtService

/**
 * Who can call what. Everything needs an access token unless it's listed here as public.
 *
 * A request goes through the first chain that matches its path, and only that one.
 */
@Configuration
class SecurityConfig(
    private val jwtService: JwtService,
    private val unauthorized: ProblemDetailEntryPoint,
) {

    /**
     * Login and refresh. Never reads the Authorization header: apps often add their token to every
     * request, and an expired one would otherwise stop them from refreshing it.
     */
    @Bean
    @Order(1)
    fun authFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            securityMatcher("/api/auth/**")
            stateless()
            authorizeHttpRequests { authorize(anyRequest, permitAll) }
        }
        return http.build()
    }

    @Bean
    @Order(2)
    fun apiFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            stateless()
            authorizeHttpRequests {
                // After a crash, Tomcat sends the request through here again to build the error response.
                // Without this, every 500 would become a 401.
                authorize(DispatcherTypeRequestMatcher(DispatcherType.ERROR), permitAll)
                // Called by Docker and the deploy pipeline
                authorize("/actuator/health/**", permitAll)
                authorize("/actuator/info", permitAll)
                authorize(anyRequest, authenticated)
            }
            oauth2ResourceServer {
                authenticationManagerResolver = AuthenticationManagerResolver { accessTokens }
                // A token that doesn't work
                authenticationEntryPoint = unauthorized
            }
            // No token at all
            exceptionHandling { authenticationEntryPoint = unauthorized }
        }
        return http.build()
    }

    /** Every request proves who sent it with its own token, so there are no sessions on the server. */
    private fun HttpSecurityDsl.stateless() {
        sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
        // CSRF abuses cookies, which browsers send by themselves. Revisit when the website gets its refresh cookie
        csrf { disable() }
        // Spring's own /logout page. Ours is /api/auth/logout
        logout { disable() }
    }

    /** Spring's filter finds the token in the request, and this decides whose it is. */
    private val accessTokens = AuthenticationManager { authentication ->
        val token = (authentication as BearerTokenAuthenticationToken).token
        val userId = jwtService.userIdFrom(token) ?: throw InvalidBearerTokenException("Invalid access token")
        // The plain UUID, because that's what a UserId parameter is to Spring (see @CurrentUserId)
        UsernamePasswordAuthenticationToken.authenticated(userId.value, null, emptyList())
    }
}
