plugins {
    id("flowlist.kotlin-common")
}

// Load Mockito's inline mock maker as a Java agent at JVM start instead of letting it
// self-attach, which JDK 21+ warns about and a future JDK will block (JEP 451).
val mockitoAgent = configurations.create("mockitoAgent")

dependencies {
    "implementation"(libraries.findLibrary("kotlin-reflect").get())
    "implementation"(libraries.findLibrary("kotlin-stdlib").get())
    "implementation"(libraries.findLibrary("spring-boot-starter-web").get())

    "testImplementation"(libraries.findLibrary("spring-boot-starter-test").get())
    "testImplementation"(libraries.findLibrary("kotlin-test-junit5").get())
    "testImplementation"(libraries.findLibrary("junit-platform-launcher").get())

    // Doesn't extend implementation, so it needs the BOM itself
    "mockitoAgent"(platform(libraries.findLibrary("spring-boot-bom").get()))
    "mockitoAgent"(libraries.findLibrary("mockito-core").get()) { isTransitive = false }
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-javaagent:${mockitoAgent.asPath}") })
    // The agent extends the bootstrap classpath, which disables CDS for app classes and
    // prints a VM warning. Tests don't benefit from CDS, so switch it off.
    jvmArgs("-Xshare:off")
}
