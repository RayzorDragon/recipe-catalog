plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ktor)
}

group = "io.github.rayzordragon.recipecatalog"
version = "1.0.0"
application {
    mainClass = "io.github.rayzordragon.recipecatalog.ApplicationKt"
}

dependencies {
    api(project(":core"))
    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    implementation(libs.ktor.serverContentNegotiation)
    implementation(libs.ktor.serverRateLimit)
    implementation(libs.ktor.serverStatusPages)
    implementation(libs.ktor.serverAuth)
    implementation(libs.ktor.serverAuthJwt)
    implementation(libs.ktor.serverCallLogging)
    implementation(libs.ktor.serializationKotlinxJson)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.hikaricp)
    implementation(libs.postgresql)
    implementation(libs.metadataExtractor)
    implementation(libs.google.auth)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.ktor.clientContentNegotiation)
    testImplementation(libs.kotlin.testJunit)
    testImplementation(libs.testcontainers.postgresql)
}

// `./gradlew :server:run` talks to the local dev database from
// deploy/dev/docker-compose.yml unless DATABASE_URL and DATABASE_USER are set.
// That database accepts local connections without a password.
tasks.named<JavaExec>("run") {
    environment(
        "DATABASE_URL",
        providers.environmentVariable("DATABASE_URL")
            .orElse("jdbc:postgresql://localhost:5432/recipe_catalog").get(),
    )
    environment(
        "DATABASE_USER",
        providers.environmentVariable("DATABASE_USER").orElse("recipe_catalog").get(),
    )
    // Recipe photos (RC-29) go in a git-ignored folder.
    environment(
        "IMAGES_DIR",
        providers.environmentVariable("IMAGES_DIR")
            .orElse(rootProject.file("deploy/dev/images").path).get(),
    )
}
