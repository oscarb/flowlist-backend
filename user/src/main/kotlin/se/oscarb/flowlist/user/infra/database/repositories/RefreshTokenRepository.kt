package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {

    /**
     * Also finds used and expired tokens, and tokens of revoked sessions: the caller must check.
     * Loads the session in the same query, because that check always needs it.
     */
    @EntityGraph(attributePaths = ["session"])
    fun findByHashedToken(hashedToken: ByteArray): RefreshTokenEntity?
}
