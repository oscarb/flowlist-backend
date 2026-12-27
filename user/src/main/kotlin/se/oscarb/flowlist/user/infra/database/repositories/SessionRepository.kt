package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import java.time.Instant
import java.util.UUID

interface SessionRepository : JpaRepository<SessionEntity, UUID> {

    /**
     * Does nothing if the session is already revoked, so the first time is kept. Needs a
     * transaction, and doesn't update entities that are already loaded.
     */
    @Modifying
    @Query("UPDATE SessionEntity s SET s.revokedAt = :now WHERE s.id = :id AND s.revokedAt IS NULL")
    fun revoke(id: UUID, now: Instant): Int
}
