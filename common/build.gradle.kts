plugins {
    id("java-library")
    // src/testFixtures: test helpers other modules use with testFixtures(projects.common); not in the app jar
    id("java-test-fixtures")
    id("flowlist.kotlin-common")
}

group = "se.oscarb"
version = "unspecified"

dependencies {
    // For the exception handler every module's controllers share
    implementation(libs.spring.boot.starter.web)

    // For JwtService and @CurrentUserId
    implementation(libs.spring.security.oauth2.jose)

    // Events between modules: the exchanges and their JSON
    implementation(libs.spring.boot.starter.rabbitmq)
    implementation(libs.jackson.kotlin)
    // The outbox table, where events wait until RabbitMQ has them
    implementation(libs.spring.jdbc)

    testImplementation(kotlin("test"))
    // EventMessageConverterTest finds every event class with it
    testImplementation(libs.kotlin.reflect)

    // Doesn't extend implementation, so it needs the BOMs itself
    testFixturesImplementation(platform(libs.spring.boot.bom))
    testFixturesImplementation(platform(libs.jackson.bom))
    testFixturesImplementation(libs.spring.boot.starter.test)
    testFixturesImplementation(libs.spring.boot.testcontainers)
    testFixturesImplementation(libs.testcontainers.postgresql)
    testFixturesImplementation(libs.testcontainers.redis)
    // Runs the migrations on the test's classpath, like the app does at startup
    testFixturesRuntimeOnly(libs.spring.boot.starter.flyway)
    testFixturesRuntimeOnly(libs.flyway.database.postgresql)
}

tasks.test {
    useJUnitPlatform()
}