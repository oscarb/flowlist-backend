package se.oscarb.flowlist

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * deploy/compose.yml decides the image tags (flowlist.spring-boot-service passes them in as system
 * properties, and the tests run against them). This keeps local dev on the same tags, so nothing runs locally
 * that stage and prod don't.
 */
class ComposeImageVersionsTest {

    private val localCompose = File(System.getProperty("compose.local"))

    @ParameterizedTest
    @ValueSource(strings = ["postgres", "redis", "rabbitmq"])
    fun `local compose uses the same image tag as deploy compose`(name: String) {
        val expected = System.getProperty("image.$name")
        // A variant suffix like rabbitmq:4.4.2-management is the same version
        val imageLine = Regex("""^\s*image:\s*["']?($name:[^\s"'-]+)""", RegexOption.MULTILINE)

        val found = imageLine.findAll(localCompose.readText()).map { it.groupValues[1] }.toList()
        assertTrue(found.isNotEmpty(), "No $name image in ${localCompose.path}")
        found.forEach { assertEquals(expected, it, "${localCompose.path} drifted from deploy/compose.yml") }
    }
}
