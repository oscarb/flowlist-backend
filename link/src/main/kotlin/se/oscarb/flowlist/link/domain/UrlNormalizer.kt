package se.oscarb.flowlist.link.domain

import java.net.URI
import java.net.URISyntaxException

/**
 * Gives the same link the same text, so two people sharing it end up on the same row.
 *
 * Only changes parts that never affect which page opens: scheme and host are case-insensitive,
 * and the fragment isn't sent to the server. Path and query are kept exactly as given.
 *
 * @throws InvalidUrlException if [raw] isn't an absolute http or https URL with a host
 */
fun normalizeUrl(raw: String): String {
    val uri = try {
        URI(raw.trim())
    } catch (e: URISyntaxException) {
        // Not passed on as the cause: its message contains the whole URL
        throw InvalidUrlException("Malformed URL: ${e.reason}")
    }

    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") throw InvalidUrlException("URL must start with http:// or https://")
    val host = uri.host?.lowercase() ?: throw InvalidUrlException("URL has no valid host")

    // The raw* getters keep percent-encoding; the plain ones decode it, which can change the URL
    return buildString {
        append(scheme).append("://")
        uri.rawUserInfo?.let { append(it).append('@') }
        append(host)
        if (uri.port != -1) append(':').append(uri.port)
        append(uri.rawPath)
        uri.rawQuery?.let { append('?').append(it) }
    }
}
