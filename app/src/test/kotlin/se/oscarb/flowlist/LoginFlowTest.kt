package se.oscarb.flowlist

import com.jayway.jsonpath.JsonPath
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import se.oscarb.flowlist.common.infra.security.JwtService
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/**
 * Sign up, log in, refresh and log out through the whole app, from JSON to Postgres. The codes
 * arrive by email in Mailpit, which is also how you log in during local development.
 */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class LoginFlowTest(
    @Autowired context: WebApplicationContext,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val redis: StringRedisTemplate,
    @Autowired private val jwtService: JwtService,
    @Autowired private val mailpit: MailpitContainer,
) {

    // Built by hand: @AutoConfigureMockMvc would start another context, with its own containers
    private val mvc: MockMvc = MockMvcBuilders.webAppContextSetup(context)
        // Without this, MockMvc skips the security filters
        .apply<DefaultMockMvcBuilder>(springSecurity())
        .build()

    @AfterEach
    fun deleteUsersCodesAndCounters() {
        jdbc.update("DELETE FROM user_service.users")
        jdbc.update("DELETE FROM user_service.login_codes")
        redis.delete(redis.keys("rate-limit:*"))
    }

    @Test
    fun `a new user signs up with a code and a name, then logs in with a new code`() {
        val code = requestCode("Anna@Example.com")
        val [withoutNameStatus, withoutNameBody] = login("anna@example.com", code)
        val [signUpStatus, signUpBody] = login("anna@example.com", code, displayName = "Anna")
        val [loginStatus, loginBody] = login("anna@example.com", requestCode("anna@example.com"))

        assertEquals(422, withoutNameStatus)
        assertContains(withoutNameBody, "DISPLAY_NAME_REQUIRED")
        assertEquals(200, signUpStatus)
        assertEquals(200, loginStatus)
        val userId = assertNotNull(jwtService.userIdFrom(JsonPath.read(signUpBody, "$.accessToken")))
        assertEquals(userId.value.toString(), JsonPath.read(loginBody, "$.user.id"))
        assertEquals("Anna", JsonPath.read(loginBody, "$.user.displayName"))
        assertEquals(2, sessionCount())
    }

    @Test
    fun `a wrong code, a used code and an email without a code get the same answer`() {
        val code = requestCode("anna@example.com")
        val wrong = login("anna@example.com", if (code == "000000") "000001" else "000000", "Anna")
        login("anna@example.com", code, "Anna")
        val used = login("anna@example.com", code)
        val neverRequested = login("nobody@example.com", code)

        assertEquals(401, wrong.first)
        assertEquals(wrong, used)
        assertEquals(wrong, neverRequested)
        assertEquals(1, sessionCount())
    }

    @Test
    fun `the sixth code in an hour gets the same 429 with and without an account`() {
        login("anna@example.com", requestCode("anna@example.com"), "Anna")
        repeat(4) { requestCode("Anna@Example.com") }
        repeat(5) { requestCode("nobody@example.com") }

        val withAccount = post("/api/auth/code", """{"email":"anna@example.com"}""")
        val withoutAccount = post("/api/auth/code", """{"email":"nobody@example.com"}""")

        assertEquals(429, withAccount.first)
        assertEquals(withAccount, withoutAccount)
    }

    @Test
    fun `an address that guesses too much is stopped, and its blocked guesses don't count`() {
        val code = requestCode("anna@example.com")
        val wrong = if (code == "000000") "000001" else "000000"
        // Spread over many emails, so the limit of five guesses per code never applies
        repeat(50) { assertEquals(401, login("user$it@example.com", wrong, ip = "203.0.113.7").first) }

        repeat(5) { assertEquals(429, login("anna@example.com", wrong, ip = "203.0.113.7").first) }

        assertEquals(200, login("anna@example.com", code, "Anna", ip = "203.0.113.8").first)
    }

    @Test
    fun `an address can't request codes for endless emails`() {
        val statuses = List(21) { post("/api/auth/code", """{"email":"user$it@example.com"}""", "203.0.113.7").first }

        assertEquals(List(20) { 202 } + 429, statuses)
    }

    @Test
    fun `a session can be refreshed until the user logs out`() {
        val [_, loginBody] = login("anna@example.com", requestCode("anna@example.com"), "Anna")
        val first: String = JsonPath.read(loginBody, "$.refreshToken")

        val [refreshStatus, body] = post("/api/auth/refresh", """{"refreshToken":"$first"}""")
        val second: String = JsonPath.read(body, "$.refreshToken")
        val [logoutStatus, _] = post("/api/auth/logout", """{"refreshToken":"$second"}""")
        val [afterLogoutStatus, _] = post("/api/auth/refresh", """{"refreshToken":"$second"}""")

        assertEquals(200, refreshStatus)
        assertEquals(204, logoutStatus)
        assertEquals(401, afterLogoutStatus)
    }

    @Test
    fun `the access token gives users their own details until the account is gone`() {
        val [_, annaBody] = login("anna@example.com", requestCode("anna@example.com"), "Anna")
        val [_, bobBody] = login("bob@example.com", requestCode("bob@example.com"), "Bob")
        val token: String = JsonPath.read(annaBody, "$.accessToken")

        val [status, body] = getMe(token)
        val [_, bobsDetails] = getMe(JsonPath.read(bobBody, "$.accessToken"))
        jdbc.update("DELETE FROM user_service.users WHERE email = 'anna@example.com'")
        val [deletedStatus, deletedBody] = getMe(token)

        assertEquals(200, status)
        assertEquals(JsonPath.read<Map<String, String>>(annaBody, "$.user"), JsonPath.read(body, "$"))
        assertEquals("Bob", JsonPath.read(bobsDetails, "$.displayName"))
        assertEquals(401, deletedStatus)
        assertContains(deletedBody, "INVALID_ACCESS_TOKEN")
    }

    @Test
    fun `a mail server that hangs gives 503 instead of a request that never ends`() {
        val docker = mailpit.dockerClient

        // Pausing freezes the process, but connections still open
        docker.pauseContainerCmd(mailpit.containerId).exec()
        val [response, elapsed] = try {
            measureTimedValue { post("/api/auth/code", """{"email":"anna@example.com"}""") }
        } finally {
            // Other tests share this container
            docker.unpauseContainerCmd(mailpit.containerId).exec()
        }

        assertEquals(503, response.first)
        assertContains(response.second, "LOGIN_CODES_UNAVAILABLE")
        assertTrue(elapsed < 10.seconds, "took $elapsed")
    }

    /** Asks for a code and reads it from the email. */
    private fun requestCode(email: String): String {
        assertEquals(202 to "", post("/api/auth/code", """{"email":"$email"}"""))
        return assertNotNull(Regex("\\b[0-9]{6}\\b").find(mailpit.latestTextTo(email.lowercase()))).value
    }

    private fun sessionCount(): Int? =
        jdbc.queryForObject("SELECT count(*) FROM user_service.sessions", Int::class.java)

    private fun login(
        email: String,
        code: String,
        displayName: String? = null,
        ip: String = "127.0.0.1",
    ): Pair<Int, String> {
        val name = displayName?.let { ""","displayName":"$it"""" }.orEmpty()
        return post("/api/auth/login", """{"email":"$email","code":"$code"$name}""", ip)
    }

    private fun getMe(accessToken: String): Pair<Int, String> {
        val response = mvc.get("/api/users/me") {
            header("Authorization", "Bearer $accessToken")
        }.andReturn().response
        return response.status to response.contentAsString
    }

    /** 127.0.0.1 has no IP limit. */
    private fun post(path: String, json: String, ip: String = "127.0.0.1"): Pair<Int, String> {
        val response = mvc.post(path) {
            contentType = MediaType.APPLICATION_JSON
            content = json
            with { it.apply { remoteAddr = ip } }
        }.andReturn().response
        return response.status to response.contentAsString
    }
}
