plugins {
    id("java-library")
    id("flowlist.spring-boot-service")
    kotlin("plugin.jpa")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    implementation(project(":common"))

    implementation(libs.spring.boot.starter.data.jpa)
    runtimeOnly(libs.postgresql)

    testImplementation(kotlin("test"))
    testImplementation(testFixtures(projects.common))
    testImplementation(libs.spring.boot.starter.data.jpa.test)
}

tasks.test {
    useJUnitPlatform()
}