package se.oscarb.flowlist.user.api.controllers

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import se.oscarb.flowlist.common.api.CurrentUserId
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.api.dto.UserDto
import se.oscarb.flowlist.user.api.mappers.toUserDto
import se.oscarb.flowlist.user.service.UserService

/** Only the user's own account: there's no way to look up other users (ADR-014). */
@RestController
@RequestMapping("/api/users")
class UserController(private val userService: UserService) {

    @GetMapping("/me")
    fun me(@CurrentUserId userId: UserId): UserDto = userService.currentUser(userId).toUserDto()
}
