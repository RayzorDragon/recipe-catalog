package io.github.rayzordragon.recipecatalog.routes

import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwk.SigningKeyNotFoundException
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64
import java.util.Date

/**
 * Stands in for Google's Firebase signing keys: one RSA key made for the
 * tests, published under [KEY_ID], that [token] signs with.
 */
class FakeFirebaseKeys : JwkProvider {
    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val publicKey = keyPair.public as RSAPublicKey
    private val privateKey = keyPair.private as RSAPrivateKey

    override fun get(keyId: String?): Jwk {
        if (keyId != KEY_ID) throw SigningKeyNotFoundException("No key $keyId", null)
        val base64 = Base64.getUrlEncoder().withoutPadding()
        return Jwk.fromValues(
            mapOf(
                "kid" to KEY_ID,
                "kty" to "RSA",
                "alg" to "RS256",
                "use" to "sig",
                "n" to base64.encodeToString(publicKey.modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()),
                "e" to base64.encodeToString(publicKey.publicExponent.toByteArray()),
            ),
        )
    }

    /** A Firebase-shaped ID token; each argument can be changed to make a bad one. */
    fun token(
        uid: String? = "user-1",
        projectId: String = PROJECT_ID,
        issuer: String = "https://securetoken.google.com/$projectId",
        expiresAt: Instant = Instant.now().plusSeconds(3600),
        keyId: String = KEY_ID,
        signWith: Algorithm = Algorithm.RSA256(publicKey, privateKey),
        email: String? = null,
        emailVerified: Boolean = true,
    ): String = JWT.create()
        .withKeyId(keyId)
        .withIssuer(issuer)
        .withAudience(projectId)
        .apply { if (uid != null) withSubject(uid) }
        .apply { if (email != null) withClaim("email", email).withClaim("email_verified", emailVerified) }
        .withIssuedAt(Date.from(expiresAt.minusSeconds(3600)))
        .withExpiresAt(Date.from(expiresAt))
        .sign(signWith)

    /** An unsigned token like the Firebase Auth Emulator's (`alg: none`, no `kid`). */
    fun emulatorToken(uid: String = "test-cook-1", projectId: String = PROJECT_ID): String = JWT.create()
        .withIssuer("https://securetoken.google.com/$projectId")
        .withAudience(projectId)
        .withSubject(uid)
        .withIssuedAt(Date.from(Instant.now()))
        .withExpiresAt(Date.from(Instant.now().plusSeconds(3600)))
        .sign(Algorithm.none())

    companion object {
        const val PROJECT_ID = "recipe-catalog-test"
        const val KEY_ID = "test-key"
    }
}
