package com.atelierpro.couture.util

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinSecurityHelper {

    private const val PBKDF2_PREFIX = "pbkdf2"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_KEY_BITS = 256

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hashPin(pin: String, salt: String): String {
        val saltBytes = runCatching { Base64.getDecoder().decode(salt) }
            .getOrElse { salt.toByteArray(Charsets.UTF_8) }
        val derived = derivePbkdf2(pin, saltBytes, PBKDF2_ITERATIONS)
        return "$PBKDF2_PREFIX$$PBKDF2_ITERATIONS$${Base64.getEncoder().encodeToString(derived)}"
    }

    private fun derivePbkdf2(pin: String, saltBytes: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), saltBytes, iterations, PBKDF2_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun hashLegacySha256(pin: String, salt: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        return digest.digest(input)
    }

    fun verifyPin(enteredPin: String, storedHash: String, storedSalt: String, legacyPlainPin: String): Boolean {
        if (storedHash.isNotBlank() && storedSalt.isNotBlank()) {
            if (storedHash.startsWith("$PBKDF2_PREFIX$")) {
                val parts = storedHash.split('$')
                if (parts.size != 3) return false
                val iterations = parts[1].toIntOrNull()?.takeIf { it in 10_000..1_000_000 } ?: return false
                val expectedBytes = runCatching { Base64.getDecoder().decode(parts[2]) }.getOrNull() ?: return false
                val saltBytes = runCatching { Base64.getDecoder().decode(storedSalt) }
                    .getOrElse { storedSalt.toByteArray(Charsets.UTF_8) }
                val actualBytes = derivePbkdf2(enteredPin, saltBytes, iterations)
                return MessageDigest.isEqual(actualBytes, expectedBytes)
            }

            // Backward-compatible verification for legacy salted SHA-256 hashes
            val expectedBytes = runCatching { Base64.getDecoder().decode(storedHash) }.getOrNull() ?: return false
            val actualBytes = hashLegacySha256(enteredPin, storedSalt)
            return MessageDigest.isEqual(actualBytes, expectedBytes)
        }
        return MessageDigest.isEqual(
            enteredPin.toByteArray(Charsets.UTF_8),
            legacyPlainPin.toByteArray(Charsets.UTF_8)
        )
    }

    fun canUseBiometrics(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        onError(errString.toString())
                    }
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouillage Patron")
            .setSubtitle("Accès aux finances, salaires et sauvegardes")
            .setNegativeButtonText("Utiliser le code PIN")
            .build()

        prompt.authenticate(info)
    }
}
