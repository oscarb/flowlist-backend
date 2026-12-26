package se.oscarb.flowlist.user.api.controllers

import io.mockk.clearMocks
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import se.oscarb.flowlist.common.api.ApiExceptionHandler
import se.oscarb.flowlist.user.service.RegistrationService
import kotlin.test.assertFalse

/** HTTP mapping only: the service is a mock, so no database. */
@WebMvcTest(AuthController::class)
@Import(ApiExceptionHandler::class)
@ExtendWith(OutputCaptureExtension::class)
class AuthControllerTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val service: RegistrationService,
) {

    @TestConfiguration(proxyBeanMethods = false)
    class Mocks {
        @Bean
        fun registrationService() = mockk<RegistrationService>(relaxUnitFun = true)
    }

    @BeforeEach
    fun forgetCalls() = clearMocks(service, answers = false)

    @Test
    fun `a valid registration gives 202 without a body`() {
        register("""{"email":"anna@example.com","displayName":"Anna","password":"correct horse battery"}""")
            .andExpect {
                status { isAccepted() }
                content { string("") }
            }

        verify(exactly = 1) { service.register("anna@example.com", "Anna", "correct horse battery") }
    }

    @Test
    fun `invalid input gives 400 with an error per field`() {
        register("""{"email":"anna","displayName":"Anna","password":"too-short"}""")
            .andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.status") { value(400) }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors.length()") { value(2) }
                jsonPath("$.errors[?(@.field == 'email')]") { isNotEmpty() }
                jsonPath("$.errors[?(@.field == 'password')].message") {
                    value("must be between 15 and 128 characters")
                }
            }

        verify(exactly = 0) { service.register(any(), any(), any()) }
    }

    @Test
    fun `a rejected password is not in the response or the logs`(output: CapturedOutput) {
        val body = register("""{"email":"anna@example.com","displayName":"Anna","password":"too-short"}""")
            .andExpect { status { isBadRequest() } }
            .andReturn().response.contentAsString

        assertFalse("too-short" in body)
        assertFalse("too-short" in output)
    }

    @Test
    fun `a missing field and broken JSON give 400 without parser details`() {
        val missingPassword = """{"email":"anna@example.com","displayName":"Anna"}"""
        val brokenJson = """{"email":"""

        for (body in listOf(missingPassword, brokenJson)) {
            register(body).andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("MALFORMED_REQUEST") }
                jsonPath("$.detail") { value("Failed to read request") }
            }
        }
    }

    private fun register(json: String) = mvc.post("/api/auth/register") {
        contentType = MediaType.APPLICATION_JSON
        content = json
    }
}
