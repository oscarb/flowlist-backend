plugins {
    id("java-library")
    id("flowlist.kotlin-common")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}