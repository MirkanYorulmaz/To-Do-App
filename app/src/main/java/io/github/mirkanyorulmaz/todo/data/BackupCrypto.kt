package io.github.mirkanyorulmaz.todo.data

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/** Aus einem Passwort abgeleiteter Schlüssel samt allem, was man braucht, um ihn erneut abzuleiten. */
class BackupKey(val bytes: ByteArray, val salt: ByteArray, val iterations: Int) {
    companion object {
        /** Empfehlung der OWASP für PBKDF2 mit SHA-256; bremst das Durchprobieren von Passwörtern. */
        const val ITERATIONS = 600_000
        const val MIN_PASSWORD = 8

        fun create(password: String, iterations: Int = ITERATIONS): BackupKey =
            derive(password, ByteArray(16).also(SecureRandom()::nextBytes), iterations)

        fun derive(password: String, salt: ByteArray, iterations: Int): BackupKey {
            // Umlaute können je nach Tastatur verschieden kodiert ankommen.
            val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
            val spec = PBEKeySpec(chars, salt, iterations, 256)
            try {
                return BackupKey(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, salt, iterations)
            } finally {
                spec.clearPassword()
                chars.fill(' ')
            }
        }
    }
}

/** Verschlüsselt mit AES-256-GCM: Ohne Passwort ist der Inhalt weder lesbar noch unbemerkt änderbar. */
internal object BackupCrypto {
    const val FORMAT = "todo-backup-encrypted"
    private const val VERSION = 1
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12

    fun seal(plain: String, key: BackupKey): String {
        // Für jede Datei neu, sonst wäre GCM gebrochen.
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val data = cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(plain.toByteArray())
        val base64 = Base64.getEncoder()
        return JSONObject()
            .put("format", FORMAT).put("version", VERSION).put("iterations", key.iterations)
            .put("salt", base64.encodeToString(key.salt)).put("iv", base64.encodeToString(iv))
            .put("data", base64.encodeToString(data)).toString()
    }

    fun open(json: JSONObject, password: String): String {
        val version = json.opt("version") as? Int ?: throw BackupException(BackupError.INVALID)
        if (version > VERSION) throw BackupException(BackupError.TOO_NEW)
        // Grenzen, damit eine fremde Datei das Handy nicht minutenlang rechnen lässt.
        val iterations = (json.opt("iterations") as? Int)?.takeIf { it in 1_000..2_000_000 }
            ?: throw BackupException(BackupError.INVALID)
        val salt = bytes(json, "salt").also { if (it.size !in 16..64) throw BackupException(BackupError.INVALID) }
        val iv = bytes(json, "iv").also { if (it.size != IV_BYTES) throw BackupException(BackupError.INVALID) }
        val data = bytes(json, "data")
        return try {
            String(cipher(Cipher.DECRYPT_MODE, BackupKey.derive(password, salt, iterations), iv).doFinal(data))
        } catch (_: GeneralSecurityException) {
            throw BackupException(BackupError.WRONG_PASSWORD)
        }
    }

    private fun cipher(mode: Int, key: BackupKey, iv: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key.bytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
        // Bindet die offen lesbaren Angaben mit ein.
        updateAAD("$FORMAT:$VERSION:${key.iterations}".toByteArray())
    }

    private fun bytes(json: JSONObject, key: String): ByteArray = try {
        Base64.getDecoder().decode(json.opt(key) as? String ?: "?")
    } catch (_: IllegalArgumentException) {
        throw BackupException(BackupError.INVALID)
    }
}
