package se.oscarb.flowlist.user.api.mappers

import se.oscarb.flowlist.user.api.dto.UserDto
import se.oscarb.flowlist.user.domain.User

fun User.toUserDto(): UserDto = UserDto(
    id = id.value,
    email = email,
    displayName = displayName,
    hasEmailVerified = hasEmailVerified,
)
