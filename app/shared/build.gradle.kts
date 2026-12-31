// The umbrella over the app's modules (ADR 3): `App`, navigation between the
// features, and the one iOS framework.
plugins {
    id("recipecatalog.app-compose")
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
            // Its own id, so it isn't guessed from the modules' packages.
            binaryOption("bundleId", "io.github.rayzordragon.recipecatalog.shared")
            // Swift implements and calls these, by their own names.
            export(project(":app:platform"))
        }
    }
    sourceSets {
        commonMain.dependencies {
            // Each platform's entry point passes its services to `App`.
            api(project(":app:platform"))
            implementation(project(":core"))
            implementation(project(":app:data"))
            implementation(project(":app:designsystem"))
            implementation(project(":app:feature:account"))
            implementation(project(":app:feature:recipes"))
            implementation(project(":app:feature:settings"))
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.lifecycle.viewmodelNavigation3)
            implementation(libs.navigation3.ui)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.coil.compose)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.koin.test)
            implementation(libs.ktor.clientCore)
        }
    }
}
