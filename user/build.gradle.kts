plugins {
    id("java-library")
    id("flowlist.spring-boot-service")
    kotlin("plugin.jpa")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    implementation(project(":common"))

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}