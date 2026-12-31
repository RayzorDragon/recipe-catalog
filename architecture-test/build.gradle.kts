// Architecture tests: check the whole repository's source against the rules
// in docs/architecture.md. Konsist reads the source files, so this module
// depends on no other module and has no main code.
plugins {
    alias(libs.plugins.kotlinJvm)
}

dependencies {
    testImplementation(libs.konsist)
    testImplementation(libs.kotlin.testJunit)
}

tasks.test {
    // Konsist reads source files, which Gradle doesn't see as task inputs.
    // Declare them so the tests rerun when any source changes, and are
    // up to date (and cacheable) when none has.
    inputs.files(
        rootProject.fileTree(rootDir) {
            include("**/src/**/*.kt")
            include("app/**/build.gradle.kts", "build-logic/src/**/*.gradle.kts", "core/build.gradle.kts")
            include("**/composeResources/**/*.xml")
            include("app/androidApp/src/*/res/values*/*.xml")
            include("app/androidApp/src/main/res/xml/locales_config.xml")
            include("app/iosApp/iosApp/Info.plist", "app/iosApp/iosApp/iosApp.entitlements")
            include("app/androidApp/src/*/AndroidManifest.xml", "app/**/src/*/res/xml/*.xml")
            include("app/iosApp/iosApp.xcodeproj/project.pbxproj", "app/iosApp/Configuration/Config.xcconfig", "gradle.properties")
            include("app/iosApp/**/*.swift")
            include("app/iosApp/**/*.colorset/Contents.json")
            exclude("**/build/**", "architecture-test/**")
        },
    ).withPropertyName("checkedSources").withPathSensitivity(PathSensitivity.RELATIVE)

    // LocalizationTest writes the missing-translations report and its GitHub
    // warning lines here; CI prints both. Declared as an output so a cached
    // run restores them.
    val translationReportDir = layout.buildDirectory.dir("reports/translations")
    outputs.dir(translationReportDir).withPropertyName("translationReportDir")
    systemProperty("translationReportDir", translationReportDir.get().asFile.absolutePath)
}
