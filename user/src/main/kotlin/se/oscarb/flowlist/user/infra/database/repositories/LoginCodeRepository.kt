package se.oscarb.flowlist.user.infra.database.repositories

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.transaction.annotation.Transactional
import se.oscarb.flowlist.user.infra.database.entities.LoginCodeEntity
import java.time.Instant

/** Extends the empty [Repository] and not JpaRepository, so there's no `save()` that could undo a counted attempt. */
interface LoginCodeRepository : Repository<LoginCodeEntity, String> {

    fun findByEmail(email: String): LoginCodeEntity?

    /** Stores a new code. An earlier one for the same [email] stops working. */
    @Transactional
    @Modifying
    @Query(
        nativeQuery = true,
        value = """
            INSERT INTO user_service.login_codes (email, hashed_code, attempts_left, expires_at)
            VALUES (:email, :hashedCode, :attempts, :expiresAt)
            ON CONFLICT (email) DO UPDATE
            SET hashed_code = excluded.hashed_code,
                attempts_left = excluded.attempts_left,
                expires_at = excluded.expires_at
        """,
    )
    fun replace(email: String, hashedCode: ByteArray, attempts: Int, expiresAt: Instant)

    /**
     * Returns 1 if the email has a code that may still be guessed, and counts this guess. Otherwise 0.
     * Also locks the row until the transaction ends, so logins for the same email run one at a time.
     */
    @Modifying
    @Query(
        """
        UPDATE LoginCodeEntity c SET c.attemptsLeft = c.attemptsLeft - 1
        WHERE c.email = :email AND c.attemptsLeft > 0 AND c.expiresAt > :now
        """,
    )
    fun useAttempt(email: String, now: Instant): Int

    @Modifying
    @Query("DELETE FROM LoginCodeEntity c WHERE c.email = :email")
    fun delete(email: String): Int

    @Transactional
    @Modifying
    @Query("DELETE FROM LoginCodeEntity c WHERE c.expiresAt <= :now")
    fun deleteExpired(now: Instant): Int
}
