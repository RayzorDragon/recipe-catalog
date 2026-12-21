package io.github.rayzordragon.recipecatalog.platform

/**
 * An account in the local Firebase Auth Emulator (RC-122), offered on the
 * Account screen of a debug build started with the emulator flag. Not a
 * secret: these accounts exist only in the emulator, never in Firebase.
 */
data class TestAccount(val name: String, val email: String, val password: String)

/**
 * The emulator's seeded accounts. Keep in step with
 * `deploy/dev/firebase/seed/auth_export/accounts.json`, where their user ids
 * are `test-cook-1` and `test-cook-2`.
 */
val TEST_ACCOUNTS: List<TestAccount> = listOf(
    TestAccount("Test cook 1", "test-cook-1@example.com", "test-password-1"),
    TestAccount("Test cook 2", "test-cook-2@example.com", "test-password-2"),
)
