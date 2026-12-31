package io.github.rayzordragon.recipecatalog.architecture

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Checks that release builds of both apps can only talk HTTPS (RC-38). */
class HttpsOnlyTest {

    private fun read(path: String) = File(ArchitectureTest.projectRoot, path).readText()

    @Test
    fun androidManifest_mainSourceSet_refusesCleartext() {
        val manifest = read("app/androidApp/src/main/AndroidManifest.xml")

        // Android 7 and 8 allow cleartext unless the app says otherwise.
        assertContains(manifest, "android:usesCleartextTraffic=\"false\"")
        // On Android 7+ a config would take the attribute's place.
        assertFalse("networkSecurityConfig" in manifest, "Only the debug manifest may name a network security config")
    }

    @Test
    fun androidNetworkConfigs_wholeApp_areOnlyInDebug() {
        val outsideDebug = File(ArchitectureTest.projectRoot, "app").walk()
            .onEnter { it.name != "build" }
            .filter { it.extension == "xml" && "<network-security-config" in it.readText() }
            .map { it.relativeTo(ArchitectureTest.projectRoot).invariantSeparatorsPath }
            .filterNot { it.startsWith("app/androidApp/src/debug/") }
            .toList()

        assertEquals(emptyList(), outsideDebug, "Network security configs belong in src/debug only")
    }

    @Test
    fun iosApp_infoPlistAndProject_makeNoAtsException() {
        val files = listOf("app/iosApp/iosApp/Info.plist", "app/iosApp/iosApp.xcodeproj/project.pbxproj")

        // Without the key, App Transport Security refuses plain HTTP to any public address. Debug
        // builds don't need an exception: iOS lets local addresses through by itself.
        val exceptions = files.filter { "NSAppTransportSecurity" in read(it) }

        assertEquals(emptyList(), exceptions, "App Transport Security must have no exceptions")
    }

    @Test
    fun releaseServerAddress_bothPlatforms_isHttps() {
        val android = read("gradle.properties").lines().first { it.startsWith("recipeCatalog.releaseApiBaseUrl=") }
        val ios = read("app/iosApp/Configuration/Config.xcconfig").lines().first { it.startsWith("API_BASE_URL =") }

        assertTrue(android.substringAfter('=').trim().startsWith("https://"), android)
        // "//" starts a comment in xcconfig files, so the address splits it with $().
        assertTrue(ios.substringAfter('=').trim().startsWith("https:/$()/"), ios)
    }

    @Test
    fun sharedLinkAddress_bothPlatforms_isTheSameHttpsHost() {
        val android = read("gradle.properties").lines().first { it.startsWith("recipeCatalog.shareBaseUrl=") }
        val ios = read("app/iosApp/Configuration/Config.xcconfig").lines()

        val iosHost = ios.first { it.startsWith("SHARE_HOST =") }.substringAfter('=').trim()

        // Links are opened by the app only on the host named on each side (RC-44).
        assertEquals("https://$iosHost", android.substringAfter('=').trim())
        assertContains(ios, "SHARE_BASE_URL = https:/$()/$(SHARE_HOST)")
        assertContains(read("app/iosApp/iosApp/iosApp.entitlements"), "applinks:$(SHARE_HOST)")
    }
}
