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

// This computer's own settings. The file is git-ignored.
val localProperties = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull
        ?.let { load(it.reader()) }
}

fun localProperty(name: String): String? = localProperties.getProperty(name)?.trim()?.ifEmpty { null }

// A developer's own server for debug builds, such as this computer as a real phone reaches it
// (docs/push-notifications-setup.md).
val debugServer: String? = localProperty("recipeCatalog.debugApiBaseUrl")

// The key that signs release builds (docs/release-builds.md), from the environment or
// local.properties, never from here. Without it, as in CI, release builds are unsigned.
val releaseKeystore: String? = providers.environmentVariable("RELEASE_KEYSTORE").orNull
    ?: localProperty("recipeCatalog.releaseKeystore")
val releaseKeystorePassword: String? = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
    ?: localProperty("recipeCatalog.releaseKeystorePassword")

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
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = requireNotNull(releaseKeystorePassword) {
                    "The release key has no password: set recipeCatalog.releaseKeystorePassword in " +
                        "local.properties or RELEASE_KEYSTORE_PASSWORD (docs/release-builds.md)"
                }
                keyAlias = "upload"
                // A PKCS12 keystore has one password for itself and its keys.
                keyPassword = releaseKeystorePassword
            }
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
            // Never the debug key: anyone can sign with that one. Null leaves the build unsigned.
            signingConfig = signingConfigs.findByName("release")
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
