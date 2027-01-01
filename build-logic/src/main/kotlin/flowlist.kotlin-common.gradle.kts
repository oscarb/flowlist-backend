import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
}

dependencies {
    // Spring Boot's tested versions, as a Gradle platform: only for the configurations it's added to,
    // so it can't change the Kotlin compiler's own classpath. Test configurations inherit it.
    "implementation"(platform(libraries.findLibrary("spring-boot-bom").get()))
    // A newer Jackson than Spring Boot's. Gradle picks the highest version, so this can't hold it back later
    "implementation"(platform(libraries.findLibrary("jackson-bom").get()))
}

// The toolchain sets both the JDK used to compile/run and the JVM bytecode target,
// so the build behaves the same no matter which `java` is on your PATH.
configure<KotlinJvmProjectExtension> {
    jvmToolchain(libraries.findVersion("java").get().requiredVersion.toInt())
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
