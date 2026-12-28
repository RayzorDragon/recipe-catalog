package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * A phone that wants "Recipe updates" notifications (RC-41). The app sends it
 * to `PUT /me/device` to get them for the signed-in user, and to
 * `POST /devices/unregister` to stop.
 *
 * @property token the phone's Firebase Cloud Messaging token. Whoever has it
 *   can only be sent notifications with this server's credential, but it still
 *   identifies a phone, so it's never logged or sent back.
 */
@Serializable
data class DeviceRegistration(val token: String)

/** Longer than any token Firebase gives out today; it promises no length. */
const val MAX_DEVICE_TOKEN_LENGTH = 4096

/** Whether [token] could be a Firebase Cloud Messaging token: visible ASCII, not empty, not huge. */
fun isDeviceToken(token: String): Boolean =
    token.length in 1..MAX_DEVICE_TOKEN_LENGTH && token.all { it in '!'..'~' }
