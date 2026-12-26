package se.oscarb.flowlist.user.api.dto

import jakarta.validation.Validation
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Runs the validator and JSON mapper directly, without a Spring context. */
class RegisterRequestTest {

    private val validator = Validation.buildDefaultValidatorFactory().validator

    // Finds the Kotlin module on the classpath, like Spring Boot does
    private val json = JsonMapper.builder().findAndAddModules().build()

    @Test
    fun `a valid request has no errors`() {
        assertEquals(emptySet(), invalidFields(request()))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", " ", "anna", "anna@", "@example.com", " anna@example.com"])
    fun `a blank or malformed email is rejected`(email: String) {
        assertEquals(setOf("email"), invalidFields(request(email = email)))
    }

    @Test
    fun `a display name is 1 to 50 characters and not blank`() {
        assertEquals(setOf("displayName"), invalidFields(request(displayName = "")))
        assertEquals(setOf("displayName"), invalidFields(request(displayName = "   ")))
        assertEquals(emptySet(), invalidFields(request(displayName = "a")))
        assertEquals(emptySet(), invalidFields(request(displayName = "a".repeat(50))))
        assertEquals(setOf("displayName"), invalidFields(request(displayName = "a".repeat(51))))
    }

    @Test
    fun `a display name has no control characters`() {
        assertEquals(setOf("displayName"), invalidFields(request(displayName = "An\u0000na")))
        assertEquals(setOf("displayName"), invalidFields(request(displayName = "An\nna")))
        assertEquals(emptySet(), invalidFields(request(displayName = "Åsa 😀 李")))
    }

    @Test
    fun `a password is 15 to 128 characters`() {
        assertEquals(setOf("password"), invalidFields(request(password = "a".repeat(14))))
        assertEquals(emptySet(), invalidFields(request(password = "a".repeat(15))))
        assertEquals(emptySet(), invalidFields(request(password = "a".repeat(128))))
        assertEquals(setOf("password"), invalidFields(request(password = "a".repeat(129))))
    }

    @Test
    fun `an emoji in a password counts as one character`() {
        assertEquals(setOf("password"), invalidFields(request(password = "😀".repeat(14))))
        assertEquals(emptySet(), invalidFields(request(password = "😀".repeat(128))))
    }

    @Test
    fun `the password is not in toString or the error message`() {
        val request = request(password = "too-short")

        assertFalse("too-short" in request.toString())
        assertEquals(
            listOf("must be between 15 and 128 characters"),
            validator.validate(request).map { it.message },
        )
    }

    @Test
    fun `JSON maps to a request`() {
        val body = """{"email":"anna@example.com","displayName":"Anna","password":"correct horse battery"}"""

        assertEquals(request(), json.readValue(body, RegisterRequest::class.java))
    }

    @Test
    fun `JSON without a required field is rejected`() {
        val body = """{"email":"anna@example.com","displayName":"Anna"}"""

        assertThrows<JacksonException> { json.readValue(body, RegisterRequest::class.java) }
    }

    private fun invalidFields(request: RegisterRequest): Set<String> =
        validator.validate(request).map { it.propertyPath.toString() }.toSet()

    private fun request(
        email: String = "anna@example.com",
        displayName: String = "Anna",
        password: String = "correct horse battery",
    ) = RegisterRequest(email, displayName, password)
}
