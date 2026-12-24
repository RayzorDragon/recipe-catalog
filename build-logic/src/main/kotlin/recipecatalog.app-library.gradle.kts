import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// An app module: Kotlin for Android and iOS, with tests that run on both.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    iosArm64()
    iosSimulatorArm64()
    android {
        // :app:feature:recipes → io.github.rayzordragon.recipecatalog.app.feature.recipes
        namespace = "io.github.rayzordragon.recipecatalog" + path.replace(':', '.')
        compileSdk {
            version = release(versionOf("android.compileSdk")) {
                minorApiLevel = versionOf("android.compileSdkMinor")
            }
        }
        minSdk = versionOf("android.minSdk")
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        commonTest.dependencies {
            implementation(lib("kotlin.test"))
            implementation(lib("kotlinx.coroutines.test"))
        }
    }
}
