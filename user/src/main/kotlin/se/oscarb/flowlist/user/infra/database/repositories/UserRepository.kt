package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.JpaRepository
import se.oscarb.flowlist.user.infra.database.entities.UserEntity
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {

    /** Expects a lowercase [email], the only form that is stored. */
    fun findByEmail(email: String): UserEntity?
}
