plugins {
    id("java-library")
    id("flowlist.spring-boot-service")
    kotlin("plugin.jpa")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    implementation(project(":common"))

    implementation(libs.spring.boot.starter.validation)
    // Lets Jackson build Kotlin classes and reject JSON where a non-null field is missing
    runtimeOnly(libs.jackson.kotlin)

    implementation(libs.spring.boot.starter.data.jpa)
    runtimeOnly(libs.postgresql)
    // Login codes by email
    implementation(libs.spring.boot.starter.mail)
    // Rate limit counters
    implementation(libs.spring.boot.starter.data.redis)

    testImplementation(kotlin("test"))
    testImplementation(testFixtures(projects.common))
    testImplementation(libs.spring.boot.starter.data.jpa.test)
    testImplementation(libs.spring.boot.starter.data.redis.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.testcontainers.redis)
    testImplementation(libs.mockk)
}

tasks.test {
    useJUnitPlatform()
}