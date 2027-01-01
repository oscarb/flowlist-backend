plugins {
    id("java-library")
    id("flowlist.spring-boot-service")
    kotlin("plugin.jpa")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    implementation(projects.common)

    // Queues with events from other modules
    implementation(libs.spring.boot.starter.rabbitmq)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}