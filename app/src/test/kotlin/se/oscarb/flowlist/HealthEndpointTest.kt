package se.oscarb.flowlist

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.context.ActiveProfiles
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.assertEquals

@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    // Environment variables on the VM. Testcontainers replaces the connection settings, but not these.
    properties = [
        "APP_REVISION=abc123",
        "JWT_SECRET=0000000000000000000000000000000000000000000000000000000000000000",
        "MAIL_HOST=replaced-by-testcontainers",
        "MAIL_FROM=Flowlist stage <login@flowlist.example>",
    ],
)
@ActiveProfiles("stage")
@Import(TestcontainersConfiguration::class)
class HealthEndpointTest {

    @LocalServerPort
    private var port: Int = 0

    private val client = HttpClient.newHttpClient()

    private fun get(path: String, vararg headers: Pair<String, String>): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI.create("http://localhost:$port$path"))
                .apply { headers.forEach { [name, value] -> header(name, value) } }
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    @Test
    fun `health reports UP`() {
        val response = get("/actuator/health")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"status\":\"UP\"")
    }

    @Test
    fun `login codes only leave over TLS`(@Autowired mailSender: JavaMailSenderImpl) {
        // Off in the local profile, so check it where it matters
        assertEquals("true", mailSender.javaMailProperties.getProperty("mail.smtp.ssl.enable"))
    }

    @Test
    fun `info reports the active environment`() {
        val response = get("/actuator/info")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"environment\":\"stage\"")
    }

    @Test
    fun `accepts more than 10 Accept-Language locales`() {
        // Chrome on Android sends every system language; Tomcat's default limit is 10
        val locales = listOf("sv-SE", "sv", "en-US", "en", "de", "fr", "es", "it", "nb", "da", "fi", "nl")
            .mapIndexed { i, tag -> if (i == 0) tag else "$tag;q=0.${9 - i / 2}" }
            .joinToString(",")

        val response = get("/actuator/health", "Accept-Language" to locales)

        assertEquals(200, response.statusCode())
    }

    @Test
    fun `info reports the git revision`() {
        val response = get("/actuator/info")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"revision\":\"abc123\"")
    }
}
