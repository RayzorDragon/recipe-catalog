// An app module with Compose UI, and Compose resources of its own.
plugins {
    id("recipecatalog.app-library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(lib("compose.runtime"))
            implementation(lib("compose.foundation"))
            implementation(lib("compose.material3"))
            implementation(lib("compose.ui"))
            implementation(lib("compose.components.resources"))
        }
        commonTest.dependencies {
            implementation(project(":app:testing"))
        }
    }
}
