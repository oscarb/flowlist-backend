package se.oscarb.flowlist.user.api.controllers

import io.mockk.clearMocks
import io.mockk.every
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
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.InvalidCredentialsException
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.service.LoginService
import se.oscarb.flowlist.user.service.RegistrationService
import java.util.UUID
import kotlin.test.assertFalse

/** HTTP mapping only: the services are mocks, so no database. */
@WebMvcTest(AuthController::class)
@Import(ApiExceptionHandler::class)
@ExtendWith(OutputCaptureExtension::class)
class AuthControllerTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val service: RegistrationService,
    @Autowired private val loginService: LoginService,
) {

    @TestConfiguration(proxyBeanMethods = false)
    class Mocks {
        @Bean
        fun registrationService() = mockk<RegistrationService>(relaxUnitFun = true)

        @Bean
        fun loginService() = mockk<LoginService>()
    }

    @BeforeEach
    fun resetMocks() {
        clearMocks(service, answers = false)
        clearMocks(loginService)
    }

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

    @Test
    fun `a login gives 200 with the tokens and the user`() {
        val id = UUID.randomUUID()
        val user = User(UserId(id), displayName = "Anna", email = "anna@example.com", hasEmailVerified = true)
        every { loginService.login("anna@example.com", "correct horse battery") } returns
            AuthenticatedUser(user, accessToken = "access", refreshToken = "refresh")

        login("anna@example.com", "correct horse battery").andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { value("access") }
            jsonPath("$.refreshToken") { value("refresh") }
            jsonPath("$.user.id") { value(id.toString()) }
            jsonPath("$.user.email") { value("anna@example.com") }
        }
    }

    @Test
    fun `a failed login gives 401 as Problem Details`() {
        every { loginService.login(any(), any()) } throws InvalidCredentialsException()

        login("anna@example.com", "wrong").andExpect {
            status { isUnauthorized() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(401) }
            jsonPath("$.code") { value("INVALID_CREDENTIALS") }
        }
    }

    @Test
    fun `a login with a malformed email or an empty password gives 400`() {
        for ([email, password, field] in listOf(
            Triple("anna@example.com ", "correct horse battery", "email"),
            Triple("anna@example.com", "", "password"),
        )) {
            login(email, password).andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors[0].field") { value(field) }
            }
        }

        verify(exactly = 0) { loginService.login(any(), any()) }
    }

    private fun login(email: String, password: String) = mvc.post("/api/auth/login") {
        contentType = MediaType.APPLICATION_JSON
        content = """{"email":"$email","password":"$password"}"""
    }

    private fun register(json: String) = mvc.post("/api/auth/register") {
        contentType = MediaType.APPLICATION_JSON
        content = json
    }
}
