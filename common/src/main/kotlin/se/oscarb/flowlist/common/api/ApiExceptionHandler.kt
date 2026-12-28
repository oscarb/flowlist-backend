package se.oscarb.flowlist.common.api

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatusCode
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * Turns Spring MVC's own exceptions into Problem Details (RFC 9457) for every module's controllers.
 * The parent class covers the rest, such as 404, 405 and 415.
 *
 * It also keeps login codes and tokens out of the logs: without it, Spring logs the rejected values of an
 * invalid request.
 */
@RestControllerAdvice
class ApiExceptionHandler : ResponseEntityExceptionHandler() {

    /** The JSON was read, but breaks a validation rule. */
    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problem = ex.body
        problem.setProperty("code", "VALIDATION_ERROR")
        // Never add rejectedValue: it can be a login code
        problem.setProperty("errors", ex.bindingResult.fieldErrors.map { InvalidField(it.field, it.defaultMessage) })
        return handleExceptionInternal(ex, problem, headers, status, request)
    }

    /** Broken JSON, a missing field or a wrong type. The parser's message stays out of the response. */
    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problem = createProblemDetail(ex, status, "Failed to read request", null, null, request)
        problem.setProperty("code", "MALFORMED_REQUEST")
        return handleExceptionInternal(ex, problem, headers, status, request)
    }

    private data class InvalidField(val field: String, val message: String?)
}
