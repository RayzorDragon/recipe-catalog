import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    // Reads google-services.json (git-ignored; see docs/sign-in-setup.md) into
    // resources such as default_web_client_id.
    alias(libs.plugins.googleServices)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":app:shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(project.dependencies.platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    constraints {
        implementation(libs.androidx.fragment) {
            because("Firebase Messaging asks for 1.1.0, too old for registerForActivityResult; Koin brings this one at run time")
        }
    }

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

// Public HTTPS address of the deployed server (gradle.properties).
val releaseApiBaseUrl = providers.gradleProperty("recipeCatalog.releaseApiBaseUrl").get()

// Where shared recipe links lead (RC-44). The app opens links to this host itself.
val shareBaseUrl = providers.gradleProperty("recipeCatalog.shareBaseUrl").get()

// A developer's own server for debug builds, such as this computer as a real phone reaches it
// (docs/push-notifications-setup.md). From local.properties, which is git-ignored.
val debugServer: String? = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) }.getProperty("recipeCatalog.debugApiBaseUrl") }
    ?.trim()?.ifEmpty { null }

android {
    namespace = "io.github.rayzordragon.recipecatalog"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.rayzordragon.recipecatalog"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        manifestPlaceholders["shareHost"] = URI(shareBaseUrl).host
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            // The emulator reaches the host machine's dev server at 10.0.2.2.
            buildConfigField("String", "API_BASE_URL", "\"${debugServer ?: "http://10.0.2.2:8080"}\"")
            // The local server has the web pages of its own recipes.
            buildConfigField("String", "SHARE_BASE_URL", "\"${debugServer ?: "http://10.0.2.2:8080"}\"")
            // Plain HTTP only to the emulator's host, unless a developer named their own server.
            manifestPlaceholders["networkSecurityConfig"] =
                if (debugServer == null) "@xml/network_security_config" else "@xml/network_security_config_own_server"
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiBaseUrl\"")
            buildConfigField("String", "SHARE_BASE_URL", "\"$shareBaseUrl\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
