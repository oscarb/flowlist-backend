package se.oscarb.flowlist

import org.junit.jupiter.api.AfterEach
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
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** Registration through the whole app, from JSON to Postgres. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class RegistrationFlowTest(
    @Autowired context: WebApplicationContext,
    @Autowired private val jdbc: JdbcTemplate,
) {

    // Built by hand: @AutoConfigureMockMvc would start another context, with its own containers
    private val mvc: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    @AfterEach
    fun deleteUsers() {
        jdbc.update("DELETE FROM user_service.users")
    }

    @Test
    fun `a new and a taken email get the same answer`() {
        val new = register("anna@example.com", "Anna")
        val taken = register("Anna@Example.com", "Mallory")

        assertEquals(202 to "", new)
        assertEquals(new, taken)
        assertEquals(listOf("Anna"), displayNames())
    }

    @Test
    fun `invalid input gives 400 and creates no account`() {
        // The JSON escape for NUL, which Postgres can't store
        val [status, body] = register("anna@example.com", "An\\u0000na")

        assertEquals(400, status)
        // Also shows that the app picks up the shared exception handler
        assertContains(body, "VALIDATION_ERROR")
        assertEquals(emptyList(), displayNames())
    }

    private fun register(email: String, displayName: String): Pair<Int, String> {
        val response = mvc.post("/api/auth/register") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"email":"$email","displayName":"$displayName","password":"correct horse battery"}"""
        }.andReturn().response
        return response.status to response.contentAsString
    }

    private fun displayNames(): List<String?> =
        jdbc.queryForList("SELECT display_name FROM user_service.users", String::class.java)
}
