// Services each platform provides (ADR 1, tier 1): sign-in, languages, number formats, photos, notifications.
plugins {
    id("recipecatalog.app-library")
    alias(libs.plugins.composeCompiler)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.runtime)
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core)
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.auth)
            implementation(libs.firebase.messaging)
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.playServicesAuth)
            implementation(libs.googleid)
            implementation(libs.kotlinx.coroutines.playServices)
        }
        iosMain.dependencies {
            implementation(libs.compose.ui)
        }
        commonTest.dependencies {
            implementation(project(":app:testing"))
        }
    }
}
