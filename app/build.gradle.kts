plugins {
    id("flowlist.spring-boot-app")
}

group = "se.oscarb"
version = "0.0.1-SNAPSHOT"
description = "Flowlist Backend"

//tasks {
//    named<BootJar>("bootJar") {
//        from(project(":notification").projectDir.resolve("src/main/resources")) {
//            into("")
//        }
//        from(project(":user").projectDir.resolve("src/main/resources")) {
//            into("")
//        }
//    }
//}

dependencies {
    implementation(projects.common)
    implementation(projects.conversation)
    implementation(projects.link)
    implementation(projects.notification)
    implementation(projects.user)

    implementation(libs.spring.boot.starter.actuator)
    // In app for now (it owns the config); they move to the modules that use them from 3.3 on
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.boot.starter.rabbitmq)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.rabbitmq)
    testImplementation(libs.testcontainers.redis)
}

springBoot {
    // Writes META-INF/build-info.properties into the jar, so /actuator/info shows the version
    buildInfo()
}

//kotlin {
//	compilerOptions {
//		freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
//	}
//}
//
//allOpen {
//	annotation("jakarta.persistence.Entity")
//	annotation("jakarta.persistence.MappedSuperclass")
//	annotation("jakarta.persistence.Embeddable")
//}
//
//tasks.withType<Test> {
//	useJUnitPlatform()
//}
