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
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.post
import se.oscarb.flowlist.common.api.ApiExceptionHandler
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.DisplayNameRequiredException
import se.oscarb.flowlist.user.domain.InvalidLoginCodeException
import se.oscarb.flowlist.user.domain.InvalidRefreshTokenException
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import se.oscarb.flowlist.user.domain.TooManyRequestsException
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.ratelimit.IpRateLimiter
import se.oscarb.flowlist.user.service.LoginService
import se.oscarb.flowlist.user.service.SessionService
import java.time.Duration
import java.util.UUID
import kotlin.test.assertFalse

/** HTTP mapping only: the services are mocks, so no database. */
@WebMvcTest(AuthController::class)
@Import(ApiExceptionHandler::class)
@ExtendWith(OutputCaptureExtension::class)
class AuthControllerTest(
    @Autowired private val mvc: MockMvc,
    @Autowired private val loginService: LoginService,
    @Autowired private val sessionService: SessionService,
    @Autowired private val ipRateLimiter: IpRateLimiter,
) {

    @TestConfiguration(proxyBeanMethods = false)
    class Mocks {
        @Bean
        fun loginService() = mockk<LoginService>(relaxUnitFun = true)

        @Bean
        fun sessionService() = mockk<SessionService>(relaxUnitFun = true)

        @Bean
        fun ipRateLimiter() = mockk<IpRateLimiter>(relaxUnitFun = true)
    }

    @BeforeEach
    fun resetMocks() {
        // Keeps the relaxed answers; the tests stub the others themselves
        clearMocks(loginService, sessionService, ipRateLimiter, answers = false)
        // Except these, because some tests make them throw
        every { loginService.requestCode(any()) } returns Unit
        every { ipRateLimiter.count(any(), any(), any(), any()) } returns Unit
    }

    @Test
    fun `asking for a code gives 202 without a body`() {
        post("code", """{"email":"anna@example.com"}""").andExpect {
            status { isAccepted() }
            content { string("") }
        }

        verify(exactly = 1) { loginService.requestCode("anna@example.com") }
    }

    @Test
    fun `asking for a code with a malformed email gives 400`() {
        for (email in listOf("", " ", "anna", "anna@", " anna@example.com")) {
            post("code", """{"email":"$email"}""").andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors[0].field") { value("email") }
            }
        }

        verify(exactly = 0) { loginService.requestCode(any()) }
    }

    @Test
    fun `too many codes gives 429 with the seconds to wait`() {
        every { loginService.requestCode(any()) } throws TooManyLoginCodesException(Duration.ofMinutes(2))

        post("code", """{"email":"anna@example.com"}""").andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "120") }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(429) }
            jsonPath("$.code") { value("TOO_MANY_LOGIN_CODES") }
        }
    }

    @Test
    fun `too many requests from one address gives 429 before anything else happens`() {
        every { ipRateLimiter.count(any(), any(), any(), any()) } throws TooManyRequestsException(Duration.ofMinutes(2))

        for (endpoint in listOf("code", "login")) {
            // Not even valid: the limit comes before the body is read
            post(endpoint, "{}").andExpect {
                status { isTooManyRequests() }
                header { string("Retry-After", "120") }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
            }
        }

        verify(exactly = 0) { loginService.requestCode(any()) }
        verify(exactly = 0) { loginService.login(any(), any(), any()) }
    }

    @Test
    fun `refresh and logout have no IP limit`() {
        post("refresh", "{}")
        post("logout", "{}")

        verify(exactly = 0) { ipRateLimiter.count(any(), any(), any(), any()) }
    }

    @Test
    fun `codes that can't be counted or sent give 503 without details`() {
        every { loginService.requestCode(any()) } throws LoginCodesUnavailableException("counting failed: redis:6379")

        val body = post("code", """{"email":"anna@example.com"}""").andExpect {
            status { isServiceUnavailable() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("LOGIN_CODES_UNAVAILABLE") }
        }.andReturn().response.contentAsString

        assertFalse("redis" in body)
    }

    @Test
    fun `a login gives 200 with the tokens and the user`() {
        val id = UUID.randomUUID()
        val user = User(UserId(id), displayName = "Anna", email = "anna@example.com")
        every { loginService.login("anna@example.com", "012345", null) } returns
            AuthenticatedUser(user, accessToken = "access", refreshToken = "refresh")

        login().andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { value("access") }
            jsonPath("$.refreshToken") { value("refresh") }
            jsonPath("$.user.id") { value(id.toString()) }
            jsonPath("$.user.email") { value("anna@example.com") }
        }
    }

    @Test
    fun `an invalid code gives 401 as Problem Details`() {
        every { loginService.login(any(), any(), any()) } throws InvalidLoginCodeException()

        login().andExpect {
            status { isUnauthorized() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(401) }
            jsonPath("$.code") { value("INVALID_LOGIN_CODE") }
        }
    }

    @Test
    fun `a new account without a name gives 422 as Problem Details`() {
        every { loginService.login(any(), any(), any()) } throws DisplayNameRequiredException()

        login().andExpect {
            status { isUnprocessableContent() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("DISPLAY_NAME_REQUIRED") }
        }
    }

    @Test
    fun `invalid login input gives 400 and doesn't use up a guess`() {
        for ([field, response] in listOf(
            "email" to login(email = "anna@example.com "),
            "code" to login(code = "12345"),
            "code" to login(code = "1234567"),
            "code" to login(code = "12345a"),
            "displayName" to login(displayName = ""),
            "displayName" to login(displayName = "   "),
            "displayName" to login(displayName = "a".repeat(51)),
            // JSON escapes for NUL and a line break
            "displayName" to login(displayName = "An\\u0000na"),
            "displayName" to login(displayName = "An\\nna"),
        )) {
            response.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors.length()") { value(1) }
                jsonPath("$.errors[0].field") { value(field) }
            }
        }

        verify(exactly = 0) { loginService.login(any(), any(), any()) }
    }

    @Test
    fun `a display name can have other alphabets and emoji`() {
        val user = User(UserId(UUID.randomUUID()), "Åsa 😀 李", "anna@example.com")
        every { loginService.login(any(), any(), "Åsa 😀 李") } returns AuthenticatedUser(user, "access", "refresh")

        login(displayName = "Åsa 😀 李").andExpect { status { isOk() } }
    }

    @Test
    fun `a rejected code is not in the response or the logs`(output: CapturedOutput) {
        val body = login(code = "9876543")
            .andExpect { status { isBadRequest() } }
            .andReturn().response.contentAsString

        assertFalse("9876543" in body)
        assertFalse("9876543" in output)
    }

    @Test
    fun `a missing field and broken JSON give 400 without parser details`() {
        for (body in listOf("""{"email":"anna@example.com"}""", """{"email":""")) {
            post("login", body).andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("MALFORMED_REQUEST") }
                jsonPath("$.detail") { value("Failed to read request") }
            }
        }
    }

    @Test
    fun `a refresh gives 200 with the new tokens and the user`() {
        val user = User(UserId(UUID.randomUUID()), "Anna", "anna@example.com")
        every { sessionService.refresh("old") } returns
            AuthenticatedUser(user, accessToken = "access", refreshToken = "new")

        postToken("refresh", "old").andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { value("access") }
            jsonPath("$.refreshToken") { value("new") }
            jsonPath("$.user.email") { value("anna@example.com") }
        }
    }

    @Test
    fun `a failed refresh gives 401 as Problem Details`() {
        every { sessionService.refresh(any()) } throws InvalidRefreshTokenException()

        postToken("refresh", "old").andExpect {
            status { isUnauthorized() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_REFRESH_TOKEN") }
        }
    }

    @Test
    fun `a logout gives 204 without a body`() {
        postToken("logout", "token").andExpect {
            status { isNoContent() }
            content { string("") }
        }

        verify(exactly = 1) { sessionService.logout("token") }
    }

    @Test
    fun `a refresh or logout with a blank token gives 400`() {
        for (endpoint in listOf("refresh", "logout")) {
            postToken(endpoint, " ").andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors[0].field") { value("refreshToken") }
            }
        }
    }

    private fun postToken(endpoint: String, refreshToken: String) =
        post(endpoint, """{"refreshToken":"$refreshToken"}""")

    private fun login(
        email: String = "anna@example.com",
        code: String = "012345",
        displayName: String? = null,
    ): ResultActionsDsl {
        val name = displayName?.let { ""","displayName":"$it"""" }.orEmpty()
        return post("login", """{"email":"$email","code":"$code"$name}""")
    }

    private fun post(endpoint: String, json: String) = mvc.post("/api/auth/$endpoint") {
        contentType = MediaType.APPLICATION_JSON
        content = json
    }
}
