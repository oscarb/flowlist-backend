package se.oscarb.flowlist.link.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class UrlNormalizerTest {

    @ParameterizedTest
    @CsvSource(
        "HTTPS://Example.COM/a,                 https://example.com/a",
        "https://example.com/a#section,         https://example.com/a",
        "https://example.com/a?b=1#section,     https://example.com/a?b=1",
        "'  https://example.com/a  ',           https://example.com/a",
        "https://Example.com:8443/a,            https://example.com:8443/a",
        "https://User:Pass@Example.com/a,       https://User:Pass@example.com/a",
    )
    fun `normalizes the parts that don't affect which page opens`(raw: String, expected: String) {
        val normalized = normalizeUrl(raw)

        assertEquals(expected, normalized)
        assertEquals(normalized, normalizeUrl(normalized), "normalizing twice must change nothing")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://example.com",
            "https://example.com/",
            "https://example.com/Watch/dQw4w9WgXcQ",
            "https://example.com/a%2Fb/c%20d",
            "https://example.com/search?q=Kotlin%26Spring&Page=2",
            "https://example.com/a?",
        ],
    )
    fun `leaves path and query untouched`(url: String) {
        assertEquals(url, normalizeUrl(url))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "   ",
            "example.com/a",
            "/a/b",
            "ftp://example.com/a",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "https://",
            "https:///a",
            "https:example.com",
            "https://exa mple.com",
        ],
    )
    fun `rejects anything but absolute http and https URLs`(raw: String) {
        assertFailsWith<InvalidUrlException> { normalizeUrl(raw) }
    }

    @Test
    fun `error doesn't repeat the URL`() {
        val error = assertFailsWith<InvalidUrlException> { normalizeUrl("https://example.com/a b?token=secret") }

        assertFalse(error.stackTraceToString().contains("secret"))
    }
}
