// Repositories, the HTTP client and DataError (ADR 2). No UI.
plugins {
    id("recipecatalog.app-library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(project(":app:platform"))
            implementation(libs.koin.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.clientCore)
            implementation(libs.ktor.clientContentNegotiation)
            implementation(libs.ktor.serializationKotlinxJson)
            implementation(libs.androidx.datastore.preferencesCore)
            implementation(libs.coil.core)
            implementation(libs.coil.networkKtor)
        }
        androidMain.dependencies {
            implementation(libs.ktor.clientOkhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.clientDarwin)
        }
        commonTest.dependencies {
            implementation(project(":app:testing"))
            implementation(libs.ktor.clientMock)
            implementation(libs.okio.fakefilesystem)
        }
    }
}
