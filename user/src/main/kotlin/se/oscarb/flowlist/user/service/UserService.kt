package se.oscarb.flowlist.user.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import se.oscarb.flowlist.common.domain.InvalidAccessTokenException
import se.oscarb.flowlist.common.domain.UserId
import se.oscarb.flowlist.user.domain.User
import se.oscarb.flowlist.user.infra.database.mappers.toUser
import se.oscarb.flowlist.user.infra.database.repositories.UserRepository

@Service
class UserService(private val users: UserRepository) {

    /**
     * The logged-in user's own account.
     *
     * @throws InvalidAccessTokenException if the account is deleted: its token works until it expires (ADR-021)
     */
    fun currentUser(id: UserId): User =
        users.findByIdOrNull(id.value)?.toUser() ?: throw InvalidAccessTokenException()
}
