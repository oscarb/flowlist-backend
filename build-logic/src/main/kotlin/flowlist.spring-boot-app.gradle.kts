plugins {
    id("flowlist.spring-boot-service")
    id("org.springframework.boot")
    kotlin("plugin.jpa")
}

// The runnable app only ships the Boot fat jar; the extra "-plain" jar is unused
// and would make `*.jar` ambiguous in the Dockerfile.
tasks.named<Jar>("jar") {
    enabled = false
}

allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}
