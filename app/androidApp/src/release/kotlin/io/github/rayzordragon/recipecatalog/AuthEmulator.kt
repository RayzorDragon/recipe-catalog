package io.github.rayzordragon.recipecatalog

import android.content.Intent
import io.github.rayzordragon.recipecatalog.platform.AuthService

/** Release builds never use the Auth Emulator (RC-122); the debug copy of this file can. */
@Suppress("UNUSED_PARAMETER")
fun useAuthEmulatorIfAsked(intent: Intent, authService: AuthService) = Unit
