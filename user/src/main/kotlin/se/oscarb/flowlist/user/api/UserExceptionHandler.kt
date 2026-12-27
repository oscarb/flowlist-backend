package se.oscarb.flowlist.user.api

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import se.oscarb.flowlist.user.domain.InvalidCredentialsException

/** Turns this module's own exceptions into Problem Details. `ApiExceptionHandler` in `common` covers Spring's. */
@RestControllerAdvice
class UserExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException::class)
    fun handleInvalidCredentials(): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNAUTHORIZED,
            // Names every possible reason, because the response can't say which one it was
            "Wrong email or password, or the email isn't verified yet",
        ).apply { setProperty("code", "INVALID_CREDENTIALS") }
}
