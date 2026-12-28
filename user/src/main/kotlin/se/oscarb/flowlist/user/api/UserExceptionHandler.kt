package se.oscarb.flowlist.user.api

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import se.oscarb.flowlist.user.domain.DisplayNameRequiredException
import se.oscarb.flowlist.user.domain.InvalidLoginCodeException
import se.oscarb.flowlist.user.domain.InvalidRefreshTokenException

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
}
