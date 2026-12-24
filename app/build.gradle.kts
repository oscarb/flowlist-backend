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
    // Runs the SQL files in each module's src/main/resources/db/migration at startup
    implementation(libs.spring.boot.starter.flyway)
    runtimeOnly(libs.flyway.database.postgresql)

    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.rabbitmq)
    testImplementation(libs.testcontainers.redis)
}

tasks.test {
    // deploy/compose.yml is the source of truth for image tags: it's what runs on stage and prod.
    // Testcontainers gets the same tags; ComposeImageVersionsTest checks the local compose.yml.
    val deployCompose = rootProject.file("deploy/compose.yml")
    val localCompose = rootProject.file("compose.yml")
    // Declared as inputs so editing either file re-runs the tests
    inputs.files(deployCompose, localCompose).withPropertyName("composeFiles")
    systemProperty("compose.local", localCompose.absolutePath)
    // Read when the tests run, not when Gradle configures the build
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        val text = deployCompose.readText()
        listOf("postgres", "redis", "rabbitmq").map { name ->
            val tag = Regex("""^\s*image:\s*["']?$name:([^\s"'-]+)""", RegexOption.MULTILINE)
                .find(text)?.groupValues?.get(1)
                ?: error("No $name image in ${deployCompose.path}")
            "-Dimage.$name=$name:$tag"
        }
    })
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
