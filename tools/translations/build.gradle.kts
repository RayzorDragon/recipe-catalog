// Developer tool that drafts the app's translations with Claude Code and
// moves them to and from friends who review them. See translations/README.md.
// Nothing in the app or the server depends on it.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    application
}

application {
    mainClass = "io.github.rayzordragon.recipecatalog.translations.MainKt"
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.testJunit)
}

// The tool takes and prints paths as seen from the repository root.
tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

tasks.test {
    // ProjectTranslationsTest reads these files, which Gradle doesn't see as inputs.
    workingDir = rootDir
    inputs.files(
        rootProject.fileTree(rootDir) {
            include("app/**/composeResources/**/*.xml", "translations/*.json")
            include("app/platform/src/commonMain/**/AppLanguage.kt")
            exclude("**/build/**")
        },
    ).withPropertyName("translations").withPathSensitivity(PathSensitivity.RELATIVE)
}
