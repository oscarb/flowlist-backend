package se.oscarb.flowlist

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import se.oscarb.flowlist.common.api.ApiExceptionHandler
import se.oscarb.flowlist.common.api.CurrentUserId
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.common.infra.security.JwtProperties
import se.oscarb.flowlist.common.infra.security.JwtService
import se.oscarb.flowlist.security.ProblemDetailEntryPoint
import se.oscarb.flowlist.security.SecurityConfig
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Which requests get in, and as whom. Over real HTTP, because the error response after a crash is a second
 * pass through the filters, which MockMvc doesn't do. Starts only the web server, no database.
 */
@SpringBootTest(
    classes = [
        SecurityConfigTest.TestController::class,
        SecurityConfig::class,
        ProblemDetailEntryPoint::class,
        ApiExceptionHandler::class,
        JwtService::class,
    ],
    webEnvironment = WebEnvironment.RANDOM_PORT,
)
@ImportAutoConfiguration(
    TomcatServletWebServerAutoConfiguration::class,
    DispatcherServletAutoConfiguration::class,
    WebMvcAutoConfiguration::class,
    ErrorMvcAutoConfiguration::class,
    JacksonAutoConfiguration::class,
    HttpMessageConvertersAutoConfiguration::class,
    SecurityAutoConfiguration::class,
    ServletWebSecurityAutoConfiguration::class,
    SecurityFilterAutoConfiguration::class,
)
class SecurityConfigTest(
    @LocalServerPort private val port: Int,
    @Autowired private val jwtService: JwtService,
    @Autowired private val jwtProperties: JwtProperties,
) {
    private val userId = UserId(UUID.randomUUID())

    @Test
    fun `a controller gets the id of the user the token belongs to`() {
        val response = get("/api/test/whoami", jwtService.createAccessToken(userId))

        assertEquals(200, response.statusCode())
        assertEquals(userId.value.toString(), response.body())
    }

    @Test
    fun `a missing, expired, forged or malformed token gets the same 401`() {
        val forged = JwtService(JwtProperties("cd".repeat(32), Duration.ofMinutes(15))).createAccessToken(userId)
        val missing = get("/api/test/whoami")

        assertEquals(401, missing.statusCode())
        assertContains(missing.body(), "INVALID_ACCESS_TOKEN")
        assertEquals("application/problem+json", missing.headers().firstValue("Content-Type").get())
        assertEquals("Bearer", missing.headers().firstValue("WWW-Authenticate").get())
        for (token in listOf(expiredToken(), forged, "abc", "not a token")) {
            val response = get("/api/test/whoami", token)
            assertEquals(401, response.statusCode(), token)
            assertEquals(missing.body(), response.body(), token)
        }
    }

    @Test
    fun `login endpoints ignore the token, so an app with an expired one can refresh it`() {
        assertEquals(200, get("/api/auth/test").statusCode())
        assertEquals(200, get("/api/auth/test", expiredToken()).statusCode())
    }

    @ParameterizedTest
    @ValueSource(strings = ["/", "/api/unknown", "/actuator", "/actuator/env", "/error", "/logout", "/login"])
    fun `a path that isn't listed as public needs a token`(path: String) {
        assertEquals(401, get(path).statusCode())
    }

    @Test
    fun `a crash is a 500, not a 401`() {
        assertEquals(500, get("/api/auth/crash").statusCode())
        assertEquals(500, get("/api/test/crash", jwtService.createAccessToken(userId)).statusCode())
    }

    @Test
    fun `no session cookie is set`() {
        assertFalse(get("/api/test/whoami").headers().map().containsKey("set-cookie"))
        assertFalse(
            get("/api/test/whoami", jwtService.createAccessToken(userId)).headers().map().containsKey("set-cookie"),
        )
    }

    private fun expiredToken(): String {
        val service = JwtService(
            // The app's own key, so only the time is wrong
            JwtProperties(jwtProperties.key.encoded.toHexString(), Duration.ofMillis(1)),
        )
        // The expiry is stored in whole seconds, so this one is already in the past
        return service.createAccessToken(userId).also { Thread.sleep(5) }
    }

    private fun get(path: String, token: String? = null): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path"))
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    /** Test code only: the real app has no endpoints like these. */
    @RestController
    class TestController {

        @GetMapping("/api/test/whoami")
        fun whoAmI(@CurrentUserId userId: UserId): String = userId.value.toString()

        @GetMapping("/api/auth/test")
        fun public(): String = "ok"

        @GetMapping("/api/test/crash", "/api/auth/crash")
        fun crash(): String = error("Crashed on purpose")
    }

    private companion object {
        val client: HttpClient = HttpClient.newHttpClient()
    }
}
