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
