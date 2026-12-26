plugins {
    id("flowlist.kotlin-common")
}

// Load the Java agents of Mockito and MockK (Byte Buddy) at JVM start instead of letting them
// self-attach, which JDK 21+ warns about and a future JDK will block (JEP 451).
val mockAgents = configurations.create("mockAgents")

dependencies {
    "implementation"(libraries.findLibrary("kotlin-reflect").get())
    "implementation"(libraries.findLibrary("kotlin-stdlib").get())
    "implementation"(libraries.findLibrary("spring-boot-starter-web").get())

    "testImplementation"(libraries.findLibrary("spring-boot-starter-test").get())
    "testImplementation"(libraries.findLibrary("kotlin-test-junit5").get())
    "testImplementation"(libraries.findLibrary("junit-platform-launcher").get())

    // Doesn't extend implementation, so it needs the BOM itself
    "mockAgents"(platform(libraries.findLibrary("spring-boot-bom").get()))
    "mockAgents"(libraries.findLibrary("mockito-core").get()) { isTransitive = false }
    "mockAgents"(libraries.findLibrary("byte-buddy-agent").get())
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(CommandLineArgumentProvider { mockAgents.map { "-javaagent:$it" } })
    // Mockito's agent extends the bootstrap classpath, which disables CDS for app classes and
    // prints a VM warning. Tests don't benefit from CDS, so switch it off.
    jvmArgs("-Xshare:off")

    // deploy/compose.yml is the source of truth for image tags: it's what runs on stage and prod.
    // Testcontainers gets the same tags (see composeImage() in common's test fixtures).
    val deployCompose = rootProject.file("deploy/compose.yml")
    // Declared as an input so editing the file re-runs the tests
    inputs.file(deployCompose).withPropertyName("deployCompose")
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
