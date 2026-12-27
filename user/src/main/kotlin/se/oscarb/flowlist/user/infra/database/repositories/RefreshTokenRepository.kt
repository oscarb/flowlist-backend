package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import se.oscarb.flowlist.user.infra.database.entities.RefreshTokenEntity
import java.time.Instant
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {

    /**
     * Also finds used and expired tokens, and tokens of revoked sessions: the caller must check.
     * Loads the session in the same query, because that check always needs it.
     */
    @EntityGraph(attributePaths = ["session"])
    fun findByHashedToken(hashedToken: ByteArray): RefreshTokenEntity?

    /**
     * Returns 1 if this call used the token, 0 if it was already used. Check and write are one
     * statement, so only one of several simultaneous calls gets a 1. Needs a transaction, and
     * doesn't update entities that are already loaded.
     */
    @Modifying
    @Query("UPDATE RefreshTokenEntity t SET t.usedAt = :now WHERE t.id = :id AND t.usedAt IS NULL")
    fun markAsUsed(id: UUID, now: Instant): Int
}
