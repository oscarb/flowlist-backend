package se.oscarb.flowlist.common.testing

import org.testcontainers.utility.DockerImageName

/**
 * The image that stage and prod run. Tags come from deploy/compose.yml, passed in as
 * system properties by the flowlist.spring-boot-service convention plugin.
 */
fun composeImage(name: String): DockerImageName =
    DockerImageName.parse(
        requireNotNull(System.getProperty("image.$name")) { "image.$name not set; run tests through Gradle" },
    )
