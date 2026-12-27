package se.oscarb.flowlist

import com.jayway.jsonpath.JsonPath
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import se.oscarb.flowlist.common.infra.security.JwtService
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Register, verify, log in, refresh and log out through the whole app, from JSON to Postgres. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class LoginFlowTest(
    @Autowired context: WebApplicationContext,
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val jwtService: JwtService,
) {

    // Built by hand: @AutoConfigureMockMvc would start another context, with its own containers
    private val mvc: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    @BeforeEach
    fun registerAnna() {
        val [status, _] = post(
            "/api/auth/register",
            """{"email":"anna@example.com","displayName":"Anna","password":"$PASSWORD"}""",
        )
        assertEquals(202, status)
    }

    @AfterEach
    fun deleteUsers() {
        jdbc.update("DELETE FROM user_service.users")
    }

    @Test
    fun `a verified user can log in`() {
        verifyEmails()

        val [status, body] = login("Anna@Example.com", PASSWORD)

        assertEquals(200, status)
        val userId = assertNotNull(jwtService.userIdFrom(JsonPath.read(body, "$.accessToken")))
        assertEquals(userId.value.toString(), JsonPath.read(body, "$.user.id"))
        assertEquals(1, sessionCount())
    }

    @Test
    fun `an unverified email, a wrong password and an unknown email get the same answer`() {
        val unverified = login("anna@example.com", PASSWORD)
        verifyEmails()
        val wrongPassword = login("anna@example.com", "wrong")
        val unknownEmail = login("nobody@example.com", PASSWORD)

        assertEquals(401, unverified.first)
        assertEquals(unverified, wrongPassword)
        assertEquals(unverified, unknownEmail)
        assertEquals(0, sessionCount())
    }

    @Test
    fun `a session can be refreshed until the user logs out`() {
        verifyEmails()
        val first: String = JsonPath.read(login("anna@example.com", PASSWORD).second, "$.refreshToken")

        val [refreshStatus, body] = post("/api/auth/refresh", """{"refreshToken":"$first"}""")
        val second: String = JsonPath.read(body, "$.refreshToken")
        val [logoutStatus, _] = post("/api/auth/logout", """{"refreshToken":"$second"}""")
        val [afterLogoutStatus, _] = post("/api/auth/refresh", """{"refreshToken":"$second"}""")

        assertEquals(200, refreshStatus)
        assertEquals(204, logoutStatus)
        assertEquals(401, afterLogoutStatus)
    }

    /** There's no endpoint for it until lesson 3.14. */
    private fun verifyEmails() = jdbc.update("UPDATE user_service.users SET has_email_verified = true")

    private fun sessionCount(): Int? =
        jdbc.queryForObject("SELECT count(*) FROM user_service.sessions", Int::class.java)

    private fun login(email: String, password: String) =
        post("/api/auth/login", """{"email":"$email","password":"$password"}""")

    private fun post(path: String, json: String): Pair<Int, String> {
        val response = mvc.post(path) {
            contentType = MediaType.APPLICATION_JSON
            content = json
        }.andReturn().response
        return response.status to response.contentAsString
    }

    private companion object {
        const val PASSWORD = "correct horse battery"
    }
}
