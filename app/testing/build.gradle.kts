// Fakes and screen-test helpers the app's modules share. Only tests may depend
// on this module, so none of it ships; ArchitectureTest checks that.
plugins {
    id("recipecatalog.app-library")
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(project(":app:data"))
            implementation(project(":app:designsystem"))
            implementation(project(":app:platform"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlin.test)
            api(libs.compose.uiTest)
        }
        androidMain.dependencies {
            api(libs.androidx.testExtJunit)
            api(libs.robolectric)
            api(libs.androidx.compose.uiTestManifest)
        }
    }
}
