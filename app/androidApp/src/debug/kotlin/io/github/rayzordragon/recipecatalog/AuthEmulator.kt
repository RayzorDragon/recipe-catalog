package io.github.rayzordragon.recipecatalog

import android.content.Intent
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.FirebaseAuthService

/** The launch extra that turns the emulator on, e.g. `adb shell am start --ez authEmulator true …`. */
private const val AUTH_EMULATOR_EXTRA = "authEmulator"

/** The host machine as the Android emulator sees it, where `deploy/dev/auth-emulator.sh` listens. */
private const val AUTH_EMULATOR_HOST = "10.0.2.2"
private const val AUTH_EMULATOR_PORT = 9099

/**
 * Debug builds only (RC-122): when the app is launched with the
 * [AUTH_EMULATOR_EXTRA] extra set to true, signs in through the local Firebase
 * Auth Emulator and offers its test accounts. Maestro sets it with
 * `launchApp: arguments: { authEmulator: true }`. The release build's copy of
 * this file does nothing, and `ArchitectureTest` keeps `useEmulator` out of
 * every other file.
 */
fun useAuthEmulatorIfAsked(intent: Intent, authService: AuthService) {
    val asked = intent.extras?.getString(AUTH_EMULATOR_EXTRA) == "true" ||
        intent.getBooleanExtra(AUTH_EMULATOR_EXTRA, false)
    if (asked) (authService as? FirebaseAuthService)?.useEmulator(AUTH_EMULATOR_HOST, AUTH_EMULATOR_PORT)
}
