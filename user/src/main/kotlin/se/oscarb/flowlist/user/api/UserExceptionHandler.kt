package se.oscarb.flowlist.user.api

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import se.oscarb.flowlist.user.domain.DisplayNameRequiredException
import se.oscarb.flowlist.user.domain.InvalidLoginCodeException
import se.oscarb.flowlist.user.domain.InvalidRefreshTokenException
import se.oscarb.flowlist.user.domain.LoginCodesUnavailableException
import se.oscarb.flowlist.user.domain.TooManyLoginCodesException
import se.oscarb.flowlist.user.domain.TooManyRequestsException
import java.time.Duration

/** Turns this module's own exceptions into Problem Details. `ApiExceptionHandler` in `common` covers Spring's. */
@RestControllerAdvice
class UserExceptionHandler {

    @ExceptionHandler(InvalidLoginCodeException::class)
    fun handleInvalidLoginCode(): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNAUTHORIZED,
            // Names every possible reason, because the response doesn't say which one it was
            "The code is wrong or no longer works, check it or request a new one",
        ).apply { setProperty("code", "INVALID_LOGIN_CODE") }

    /** Only sent after a right code, so it tells nobody but the owner that the email has no account. */
    @ExceptionHandler(DisplayNameRequiredException::class)
    fun handleDisplayNameRequired(): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNPROCESSABLE_CONTENT,
            "This is a new account, send the same code again with a display name",
        ).apply { setProperty("code", "DISPLAY_NAME_REQUIRED") }

    @ExceptionHandler(InvalidRefreshTokenException::class)
    fun handleInvalidRefreshToken(): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNAUTHORIZED,
            "The session has ended, log in again",
        ).apply { setProperty("code", "INVALID_REFRESH_TOKEN") }

    @ExceptionHandler(TooManyLoginCodesException::class)
    fun handleTooManyLoginCodes(e: TooManyLoginCodesException): ResponseEntity<ProblemDetail> =
        tooManyRequests(
            "TOO_MANY_LOGIN_CODES",
            "Too many codes requested for this email, use the last one or try again later",
            e.retryAfter,
        )

    @ExceptionHandler(TooManyRequestsException::class)
    fun handleTooManyRequests(e: TooManyRequestsException): ResponseEntity<ProblemDetail> =
        tooManyRequests("TOO_MANY_REQUESTS", "Too many requests from your network, try again later", e.retryAfter)

    @ExceptionHandler(LoginCodesUnavailableException::class)
    fun handleLoginCodesUnavailable(e: LoginCodesUnavailableException): ProblemDetail {
        // Without the stack trace: this repeats for every request while Redis is down
        log.error("Login codes can't be counted, so none are sent: {}", e.cause.toString())
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Login codes can't be sent right now, try again soon",
        ).apply { setProperty("code", "LOGIN_CODES_UNAVAILABLE") }
    }

    private fun tooManyRequests(code: String, detail: String, retryAfter: Duration): ResponseEntity<ProblemDetail> =
        ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, retryAfter.toSeconds().toString())
            .body(
                ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, detail)
                    .apply { setProperty("code", code) },
            )

    private companion object {
        val log: Logger = LoggerFactory.getLogger(UserExceptionHandler::class.java)
    }
}
