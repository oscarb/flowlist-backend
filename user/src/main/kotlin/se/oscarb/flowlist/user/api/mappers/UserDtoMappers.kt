package se.oscarb.flowlist.user.api.mappers

import se.oscarb.flowlist.user.api.dto.AuthenticatedUserDto
import se.oscarb.flowlist.user.api.dto.UserDto
import se.oscarb.flowlist.user.domain.AuthenticatedUser
import se.oscarb.flowlist.user.domain.User

fun User.toUserDto(): UserDto = UserDto(
    id = id.value,
    email = email,
    displayName = displayName,
    hasEmailVerified = hasEmailVerified,
)

fun AuthenticatedUser.toAuthenticatedUserDto(): AuthenticatedUserDto = AuthenticatedUserDto(
    user = user.toUserDto(),
    accessToken = accessToken,
    refreshToken = refreshToken,
)
