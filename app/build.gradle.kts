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
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.amqp)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.data.redis)
    implementation(libs.spring.boot.starter.mail)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.thymeleaf)
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.websocket)

    implementation(libs.jackson.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.thymeleaf.extras.springsecurity6)

    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.spring.rabbit.test)
    testImplementation(libs.spring.security.test)
    testRuntimeOnly(libs.junit.platform.launcher)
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
