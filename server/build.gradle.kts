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
    implementation(libs.exposed.json)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.hikaricp)
    implementation(libs.postgresql)
    implementation(libs.metadataExtractor)
    implementation(libs.google.auth)
    implementation(libs.anthropic)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.ktor.clientContentNegotiation)
    testImplementation(libs.kotlin.testJunit)
    testImplementation(libs.testcontainers.postgresql)
}

// Development commands talk to the local dev database from
// deploy/dev/docker-compose.yml unless DATABASE_URL and DATABASE_USER are set.
// That database accepts local connections without a password.
fun JavaExec.useDevDatabase() {
    environment(
        "DATABASE_URL",
        providers.environmentVariable("DATABASE_URL")
            .orElse("jdbc:postgresql://localhost:5432/recipe_catalog").get(),
    )
    environment(
        "DATABASE_USER",
        providers.environmentVariable("DATABASE_USER").orElse("recipe_catalog").get(),
    )
}

tasks.named<JavaExec>("run") {
    useDevDatabase()
    // Recipe photos (RC-29) go in a git-ignored folder.
    environment(
        "IMAGES_DIR",
        providers.environmentVariable("IMAGES_DIR")
            .orElse(rootProject.file("deploy/dev/images").path).get(),
    )
}

// Translates one local recipe with the real model (RC-77, docs/recipe-translations.md).
tasks.register<JavaExec>("translateRecipe") {
    group = "application"
    description = "Translates a local recipe with Claude: --args=\"<recipe id> <language tag>\""
    mainClass = "io.github.rayzordragon.recipecatalog.TranslateRecipeKt"
    classpath = sourceSets.main.get().runtimeClasspath
    useDevDatabase()
}

// Prints the AI credits used in a month and what they cost (RC-95, docs/recipe-translations.md).
tasks.register<JavaExec>("aiUsageReport") {
    group = "application"
    description = "Prints a month's AI usage per user: --args=\"<month>\", such as 2026-12"
    mainClass = "io.github.rayzordragon.recipecatalog.AiUsageReportKt"
    classpath = sourceSets.main.get().runtimeClasspath
    useDevDatabase()
}
