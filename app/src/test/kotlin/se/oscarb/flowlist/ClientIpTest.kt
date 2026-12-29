package se.oscarb.flowlist

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration
import org.springframework.test.context.TestPropertySource
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals

/**
 * The server.tomcat.remoteip settings in application.yml. Over real HTTP, because Tomcat applies them
 * before Spring sees the request, so MockMvc would skip them. Starts only the web server, no database.
 */
@SpringBootTest(classes = [ClientIpTest.EchoController::class], webEnvironment = WebEnvironment.RANDOM_PORT)
@ImportAutoConfiguration(
    TomcatServletWebServerAutoConfiguration::class,
    DispatcherServletAutoConfiguration::class,
    WebMvcAutoConfiguration::class,
)
class ClientIpTest {

    /** The test connects from 127.0.0.1, which is trusted by default, like the Docker gateway on the VM. */
    @Nested
    inner class ThroughTheProxy(@LocalServerPort private val port: Int) {

        @Test
        fun `the client IP comes from Cloudflare's header`() {
            assertEquals("203.0.113.7", get(port, "ip", "CF-Connecting-IP" to "203.0.113.7"))
            assertEquals("2001:db8::7", get(port, "ip", "CF-Connecting-IP" to "2001:db8::7"))
        }

        @Test
        fun `a forged X-Forwarded-For changes nothing`() {
            val ip = get(
                port, "ip",
                "X-Forwarded-For" to "198.51.100.1, 203.0.113.7",
                "CF-Connecting-IP" to "203.0.113.7",
            )

            assertEquals("203.0.113.7", ip)
            assertEquals("127.0.0.1", get(port, "ip", "X-Forwarded-For" to "198.51.100.1"))
        }

        @Test
        fun `without the header it's the address of the connection`() {
            // Docker's health check calls the app directly
            assertEquals("127.0.0.1", get(port, "ip"))
        }

        @Test
        fun `the scheme is the one the client used`() {
            // The tunnel speaks plain HTTP to the app. Tomcat reads this header without any setting
            val url = get(port, "url", "CF-Connecting-IP" to "203.0.113.7", "X-Forwarded-Proto" to "https")

            assertEquals("https", URI.create(url).scheme)
        }

        @Test
        fun `a client can't choose the host name or port`() {
            val url = get(
                port, "url",
                "CF-Connecting-IP" to "203.0.113.7",
                // Tomcat only reads the port header for HTTPS requests
                "X-Forwarded-Proto" to "https",
                "X-Forwarded-Host" to "evil.example",
                "X-Forwarded-Port" to "1234",
            )

            assertEquals("https://127.0.0.1/url", url)
        }
    }

    /** 127.0.0.1 isn't trusted here, so the test is a stranger that reached the app directly. */
    @Nested
    @TestPropertySource(properties = ["server.tomcat.remoteip.internal-proxies=192.0.2.0/24"])
    inner class PastTheProxy(@LocalServerPort private val port: Int) {

        @Test
        fun `the header is ignored`() {
            assertEquals("127.0.0.1", get(port, "ip", "CF-Connecting-IP" to "203.0.113.7"))
        }
    }

    /** Shows what the app sees. Test code only: the real app has no endpoint like this. */
    @RestController
    class EchoController {

        @GetMapping("/ip")
        fun ip(request: HttpServletRequest): String = request.remoteAddr

        @GetMapping("/url")
        fun url(request: HttpServletRequest): String = request.requestURL.toString()
    }

    private companion object {
        val client: HttpClient = HttpClient.newHttpClient()

        fun get(port: Int, path: String, vararg headers: Pair<String, String>): String =
            client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port/$path"))
                    .apply { headers.forEach { [name, value] -> header(name, value) } }
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            ).body()
    }
}
