// A feature module (ADR 3): screens, ViewModels and navigation. These are the
// only app modules a feature may depend on; ArchitectureTest checks that no
// feature adds another.
plugins {
    id("recipecatalog.app-compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(project(":app:data"))
            implementation(project(":app:designsystem"))
            implementation(project(":app:platform"))
            implementation(lib("androidx.lifecycle.viewmodelCompose"))
            implementation(lib("androidx.lifecycle.runtimeCompose"))
            implementation(lib("navigation3.ui"))
            implementation(lib("kotlinx.serialization.json"))
            implementation(lib("koin.core"))
            implementation(lib("koin.compose"))
            implementation(lib("koin.composeViewmodel"))
        }
    }
}
