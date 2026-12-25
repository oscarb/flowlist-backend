package se.oscarb.flowlist.user.infra.database.mappers

import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.entities.UserEntity

/** Only for saved users: the id is null until Hibernate has stored the row. */
fun UserEntity.toUser(): User = User(
    id = UserId(checkNotNull(id) { "UserEntity has no id; save it before mapping" }),
    displayName = displayName,
    email = email,
    hasEmailVerified = hasEmailVerified,
)
