package de.chrgroth.familywall.adapter.`in`.web

import jakarta.enterprise.context.ApplicationScoped
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@ApplicationScoped
@Suppress("Unused")
class CsrfTokenService(
    @ConfigProperty(name = "app.csrf-hmac-key")
    hmacKeyBase64: String,
) {
    private val hmacKey = SecretKeySpec(Base64.getDecoder().decode(hmacKeyBase64), "HmacSHA256")

    fun tokenForNonce(nonce: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(hmacKey)
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(mac.doFinal(nonce.toByteArray(Charsets.UTF_8)))
    }

    fun validate(nonce: String, submitted: String?): Boolean {
        if (submitted.isNullOrBlank()) return false
        val expected = tokenForNonce(nonce)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            submitted.toByteArray(Charsets.UTF_8),
        )
    }
}
