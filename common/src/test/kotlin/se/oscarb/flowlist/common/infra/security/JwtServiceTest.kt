package se.oscarb.flowlist.common.infra.security

import org.junit.jupiter.api.assertThrows
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import se.oscarb.flowlist.common.domain.UserId
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class JwtServiceTest {

    private val properties = JwtProperties(secret = "ab".repeat(32), accessTokenLifetime = Duration.ofMinutes(15))
    private val service = JwtService(properties)
    private val userId = UserId(UUID.randomUUID())

    @Test
    fun `reads back the user a token was created for`() {
        assertEquals(userId, service.userIdFrom(service.createAccessToken(userId)))
    }

    @Test
    fun `holds only the user id and the times`() {
        val payload = decodePayload(service.createAccessToken(userId))

        val names = Regex(""""(\w+)":""").findAll(payload).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("sub", "iat", "exp"), names)
        val [issuedAt, expiresAt] = listOf("iat", "exp").map { name ->
            assertNotNull(Regex(""""$name":(\d+)""").find(payload)).groupValues[1].toLong()
        }
        assertEquals(15 * 60, expiresAt - issuedAt)
    }

    @Test
    fun `rejects a token as soon as it has expired`() {
        val now = Instant.now()

        // Less than Spring's default 60 seconds of leeway
        assertNull(service.userIdFrom(sign { issuedAt(now.minusSeconds(60)).expiresAt(now.minusSeconds(5)) }))
        // The same token with time left works, so it's the expiry that's rejected
        assertEquals(userId, service.userIdFrom(sign { issuedAt(now).expiresAt(now.plusSeconds(60)) }))
    }

    @Test
    fun `rejects a token that never expires`() {
        assertNull(service.userIdFrom(sign { issuedAt(Instant.now()) }))
    }

    @Test
    fun `rejects a token whose user was changed`() {
        val [header, payload, signature] = service.createAccessToken(userId).split(".")
        val changed = String(Base64.getUrlDecoder().decode(payload))
            .replace(userId.value.toString(), UUID.randomUUID().toString())

        assertNull(service.userIdFrom("$header.${encode(changed)}.$signature"))
    }

    @Test
    fun `rejects a token signed with another secret`() {
        val other = JwtService(JwtProperties("cd".repeat(32), Duration.ofMinutes(15)))

        assertNull(service.userIdFrom(other.createAccessToken(userId)))
    }

    @Test
    fun `rejects an unsigned token`() {
        val payload = service.createAccessToken(userId).split(".")[1]

        assertNull(service.userIdFrom("${encode("""{"alg":"none"}""")}.$payload."))
    }

    @Test
    fun `rejects a signed token without a valid user id`() {
        val expiry = Instant.now().plusSeconds(60)

        assertNull(service.userIdFrom(sign { subject("not-a-uuid").expiresAt(expiry) }))
        assertNull(service.userIdFrom(sign { claims { it.remove("sub") }.expiresAt(expiry) }))
    }

    @Test
    fun `rejects text that is not a token`() {
        for (text in listOf("", " ", "abc", "a.b.c", "Bearer ${service.createAccessToken(userId)}")) {
            assertNull(service.userIdFrom(text), "Accepted '$text'")
        }
    }

    @Test
    fun `refuses a missing or weak secret without printing it`() {
        // What Spring passes on when JWT_SECRET isn't set
        val unset = $$"${JWT_SECRET}"
        for (secret in listOf(unset, "", "xyz".repeat(30), "ab".repeat(31))) {
            val error = assertThrows<IllegalArgumentException> { JwtProperties(secret, Duration.ofMinutes(15)) }
            if (secret.isNotEmpty()) assertFalse(secret in error.stackTraceToString())
        }
    }

    /** Signs with the service's own key, to test claims the service itself never creates. */
    private fun sign(claims: JwtClaimsSet.Builder.() -> Unit): String {
        val encoder = NimbusJwtEncoder.withSecretKey(properties.key).algorithm(MacAlgorithm.HS256).build()
        val claimsSet = JwtClaimsSet.builder().subject(userId.value.toString()).apply(claims).build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return encoder.encode(JwtEncoderParameters.from(header, claimsSet)).tokenValue
    }

    private fun decodePayload(token: String) = String(Base64.getUrlDecoder().decode(token.split(".")[1]))

    private fun encode(json: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
}
