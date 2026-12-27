package se.oscarb.flowlist.user.api.controllers

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import se.oscarb.flowlist.user.api.dto.AuthenticatedUserDto
import se.oscarb.flowlist.user.api.dto.LoginRequest
import se.oscarb.flowlist.user.api.dto.RegisterRequest
import se.oscarb.flowlist.user.api.mappers.toAuthenticatedUserDto
import se.oscarb.flowlist.user.service.LoginService
import se.oscarb.flowlist.user.service.RegistrationService

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val registrationService: RegistrationService,
    private val loginService: LoginService,
) {

    /** Answers the same for a new and a taken email, so nobody can find out who has an account. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun register(@Valid @RequestBody request: RegisterRequest) {
        registrationService.register(request.email, request.displayName, request.password)
    }

    /** Answers the same 401 for an unknown email, a wrong password and an unverified email. */
    @PostMapping("/login")
    fun login(@Valid @RequestBody request: LoginRequest): AuthenticatedUserDto =
        loginService.login(request.email, request.password).toAuthenticatedUserDto()
}
