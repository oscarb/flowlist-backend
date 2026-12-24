package se.oscarb.flowlist

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import kotlin.test.assertEquals

/** Starting the app against an empty Postgres must build the whole schema from the SQL files. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
class SchemaMigrationTest(
    @Autowired private val jdbc: JdbcTemplate,
    @Autowired private val flyway: Flyway,
) {

    @Test
    fun `every feature module has its own schema`() {
        val schemas = jdbc.queryForList(
            "SELECT schema_name FROM information_schema.schemata WHERE schema_name LIKE '%\\_service'",
            String::class.java,
        )

        assertEquals(
            setOf("user_service", "link_service", "conversation_service", "notification_service"),
            schemas.toSet(),
        )
    }

    @Test
    fun `migrating again applies nothing`() {
        assertEquals(0, flyway.migrate().migrationsExecuted)
    }
}
