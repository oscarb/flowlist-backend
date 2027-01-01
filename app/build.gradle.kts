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
    implementation(libs.spring.boot.starter.security.oauth2.resource.server)
    // In app for now (it owns the config); it moves to the module that first uses it
    implementation(libs.spring.boot.starter.rabbitmq)
    // Runs the SQL files in each module's src/main/resources/db/migration at startup
    implementation(libs.spring.boot.starter.flyway)
    runtimeOnly(libs.flyway.database.postgresql)

    testImplementation(testFixtures(projects.common))
    testImplementation(libs.spring.boot.starter.data.jpa)
    testImplementation(libs.spring.boot.starter.data.redis)
    testImplementation(libs.spring.boot.starter.mail)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.spring.security.test)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.rabbitmq)
    testImplementation(libs.testcontainers.redis)
}

tasks.test {
    // ComposeImageVersionsTest checks that the local compose.yml has the same tags as deploy/compose.yml,
    // and MailpitContainer takes its image from it.
    // Declared as an input so editing the file re-runs the tests.
    val localCompose = rootProject.file("compose.yml")
    inputs.file(localCompose).withPropertyName("localCompose")
    systemProperty("compose.local", localCompose.absolutePath)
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
