package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.SHARED_RECIPE_PATH
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The iOS app as Apple knows it: the team's id, then the bundle id (Config.xcconfig). */
internal const val IOS_APP_ID = "Y5XFZAHW66.io.github.rayzordragon.recipecatalog.RecipeCatalog"

internal const val ANDROID_PACKAGE = "io.github.rayzordragon.recipecatalog"

private val FINGERPRINT = Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")

/**
 * Which builds of the Android app may open recipe links (RC-44).
 *
 * @param androidFingerprints the SHA-256 fingerprints of the keys that sign
 *   them, as `keytool` writes them. None: Android opens the web page instead.
 */
class AppLinksConfig(val androidFingerprints: List<String> = emptyList()) {
    init {
        androidFingerprints.forEach {
            require(FINGERPRINT.matches(it)) { "ANDROID_CERT_SHA256 must hold SHA-256 fingerprints like AB:CD:…, but has \"$it\"" }
        }
    }

    companion object {
        /** Reads `ANDROID_CERT_SHA256`: one fingerprint, or several with commas between them. */
        fun fromEnvironment(env: (String) -> String? = System::getenv) = AppLinksConfig(
            env("ANDROID_CERT_SHA256").orEmpty().split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() },
        )
    }
}

/**
 * The files Apple and Android read to check that this site lets the app open
 * its recipe links (RC-44): universal links and app links. Both must be
 * answered here, without a redirect.
 */
fun Route.appLinkRoutes(config: AppLinksConfig) {
    get("/.well-known/apple-app-site-association") {
        val file = buildJsonObject {
            putJsonObject("applinks") {
                putJsonArray("details") {
                    addJsonObject {
                        putJsonArray("appIDs") { add(IOS_APP_ID) }
                        putJsonArray("components") { addJsonObject { put("/", "$SHARED_RECIPE_PATH/*") } }
                    }
                }
            }
        }
        call.respondText(file.toString(), ContentType.Application.Json)
    }
    get("/.well-known/assetlinks.json") {
        if (config.androidFingerprints.isEmpty()) {
            call.respond(HttpStatusCode.NotFound)
            return@get
        }
        val file = buildJsonArray {
            addJsonObject {
                putJsonArray("relation") { add("delegate_permission/common.handle_all_urls") }
                putJsonObject("target") {
                    put("namespace", "android_app")
                    put("package_name", ANDROID_PACKAGE)
                    putJsonArray("sha256_cert_fingerprints") { config.androidFingerprints.forEach { add(it) } }
                }
            }
        }
        call.respondText(file.toString(), ContentType.Application.Json)
    }
}
