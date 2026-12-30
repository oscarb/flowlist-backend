package se.oscarb.flowlist

import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.DockerImageName
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/** A mail server that keeps every email and shows it over HTTP. Same image as the local compose.yml. */
class MailpitContainer : GenericContainer<MailpitContainer>(image()) {

    init {
        withExposedPorts(SMTP_PORT, HTTP_PORT)
        waitingFor(Wait.forHttp("/readyz").forPort(HTTP_PORT))
    }

    val smtpPort: Int get() = getMappedPort(SMTP_PORT)

    /** The text of the newest email to [recipient]. */
    fun latestTextTo(recipient: String): String {
        val query = URLEncoder.encode("to:\"$recipient\"", Charsets.UTF_8)
        val uri = URI.create("http://$host:${getMappedPort(HTTP_PORT)}/view/latest.txt?query=$query")
        val response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "No email to $recipient: ${response.statusCode()}" }
        return response.body()
    }

    private companion object {
        const val SMTP_PORT = 1025
        const val HTTP_PORT = 8025
        val client: HttpClient = HttpClient.newHttpClient()

        fun image(): DockerImageName {
            val compose = File(System.getProperty("compose.local")).readText()
            return DockerImageName.parse(checkNotNull(Regex("""axllent/mailpit:[^\s"']+""").find(compose)).value)
        }
    }
}
