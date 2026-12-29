package se.oscarb.flowlist.user.api.controllers

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import se.oscarb.flowlist.user.api.dto.AuthenticatedUserDto
import se.oscarb.flowlist.user.api.dto.LoginCodeRequest
import se.oscarb.flowlist.user.api.dto.LoginRequest
import se.oscarb.flowlist.user.api.dto.RefreshTokenRequest
import se.oscarb.flowlist.user.api.mappers.toAuthenticatedUserDto
import se.oscarb.flowlist.user.api.ratelimit.IpRateLimit
import se.oscarb.flowlist.user.service.LoginService
import se.oscarb.flowlist.user.service.SessionService

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val loginService: LoginService,
    private val sessionService: SessionService,
) {

    /** Sends a login code. Answers the same for every email, so nobody can find out who has an account. */
    @PostMapping("/code")
    @IpRateLimit(name = "code", perHour = 20, perDay = 50)
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun requestCode(@Valid @RequestBody request: LoginCodeRequest) {
        loginService.requestCode(request.email)
    }

    /** Also signs up: a new email gets a 422 first, and then sends the same code with a display name. */
    @PostMapping("/login")
    @IpRateLimit(name = "login", perHour = 50, perDay = 100)
    fun login(@Valid @RequestBody request: LoginRequest): AuthenticatedUserDto =
        loginService.login(request.email, request.code, request.displayName).toAuthenticatedUserDto()

    /**
     * Each refresh token works once. Using it again ends the session.
     *
     * No IP limit: the token is too long to guess, and apps behind a shared address refresh often.
     */
    @PostMapping("/refresh")
    fun refresh(@Valid @RequestBody request: RefreshTokenRequest): AuthenticatedUserDto =
        sessionService.refresh(request.refreshToken).toAuthenticatedUserDto()

    /** Needs no access token, because that has often expired. Also succeeds if there's nothing to end. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(@Valid @RequestBody request: RefreshTokenRequest) {
        sessionService.logout(request.refreshToken)
    }
}
