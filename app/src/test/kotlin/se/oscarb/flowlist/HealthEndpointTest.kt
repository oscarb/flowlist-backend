package se.oscarb.flowlist

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.ActiveProfiles
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.assertEquals

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = ["APP_REVISION=abc123"])
@ActiveProfiles("stage")
class HealthEndpointTest {

    @LocalServerPort
    private var port: Int = 0

    private val client = HttpClient.newHttpClient()

    private fun get(path: String): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI.create("http://localhost:$port$path")).build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    @Test
    fun `health reports UP`() {
        val response = get("/actuator/health")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"status\":\"UP\"")
    }

    @Test
    fun `info reports the active environment`() {
        val response = get("/actuator/info")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"environment\":\"stage\"")
    }

    @Test
    fun `info reports the git revision`() {
        val response = get("/actuator/info")

        assertEquals(200, response.statusCode())
        assertContains(response.body(), "\"revision\":\"abc123\"")
    }
}
