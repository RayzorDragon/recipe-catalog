// The theme and the components features share (ADR 3).
plugins {
    id("recipecatalog.app-compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":app:platform"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.core)
        }
        commonTest.dependencies {
            implementation(project(":core"))
        }
    }
}

compose.resources {
    // Feature tests find shared components, such as the Back button, by their text.
    publicResClass = true
}

// LaunchBackgroundTest reads the apps' launch screen colors and SharedPageColorsTest the web page's, which Gradle doesn't see as inputs.
tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.fileTree("app") {
            include("androidApp/src/main/res/values*/launch_colors.xml")
            include("iosApp/iosApp/Assets.xcassets/LaunchBackground.colorset/Contents.json")
        },
        rootProject.file("server/src/main/resources/web/shared-recipe.css"),
    ).withPropertyName("launchColors").withPathSensitivity(PathSensitivity.RELATIVE)
}
