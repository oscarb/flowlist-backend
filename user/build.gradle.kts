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
}

tasks.test {
    useJUnitPlatform()
}