package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.JpaRepository
import se.oscarb.flowlist.user.infra.database.entities.SessionEntity
import java.util.UUID

interface SessionRepository : JpaRepository<SessionEntity, UUID>
