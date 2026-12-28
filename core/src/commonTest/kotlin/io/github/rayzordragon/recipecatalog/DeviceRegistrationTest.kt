package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceRegistrationTest {

    @Test
    fun isDeviceToken_firebaseToken_isTrue() {
        val valid = isDeviceToken("dGVzdA:APA91b_x-Y9" + "a".repeat(140))

        assertTrue(valid)
    }

    @Test
    fun isDeviceToken_notATokensShape_isFalse() {
        val answers = listOf("", " ", "two words", "line\nbreak", "é", "a".repeat(MAX_DEVICE_TOKEN_LENGTH + 1)).map(::isDeviceToken)

        assertEquals(List(6) { false }, answers)
    }
}
