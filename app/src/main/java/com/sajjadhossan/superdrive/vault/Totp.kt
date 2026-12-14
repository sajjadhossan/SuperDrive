package com.sajjadhossan.superdrive.vault

import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** RFC 6238 TOTP codes (6 digits, 30 second step, HMAC-SHA1) - what authenticator apps use. */
object Totp {

    private const val STEP_SECONDS = 30
    private const val DIGITS = 6
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generate(secretBase32: String, timeMillis: Long = System.currentTimeMillis()): String? {
        val key = decodeBase32(secretBase32) ?: return null
        if (key.isEmpty()) return null
        val counter = timeMillis / 1000 / STEP_SECONDS
        val data = ByteArray(8) { position ->
            ((counter ushr (56 - 8 * position)) and 0xff).toByte()
        }
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(data)
        val offset = hash[hash.size - 1].toInt() and 0x0f
        val binary =
            ((hash[offset].toInt() and 0x7f) shl 24) or
                ((hash[offset + 1].toInt() and 0xff) shl 16) or
                ((hash[offset + 2].toInt() and 0xff) shl 8) or
                (hash[offset + 3].toInt() and 0xff)
        return String.format(Locale.US, "%0${DIGITS}d", binary % 1_000_000)
    }

    fun secondsRemaining(timeMillis: Long = System.currentTimeMillis()): Int =
        STEP_SECONDS - ((timeMillis / 1000) % STEP_SECONDS).toInt()

    fun isValidSecret(secretBase32: String): Boolean = (decodeBase32(secretBase32)?.size ?: 0) > 0

    private fun decodeBase32(input: String): ByteArray? {
        val cleaned = input.uppercase(Locale.US).filterNot { it == ' ' || it == '-' || it == '=' }
        if (cleaned.isEmpty()) return null
        var buffer = 0
        var bits = 0
        val output = ArrayList<Byte>(cleaned.length * 5 / 8)
        for (character in cleaned) {
            val value = BASE32_ALPHABET.indexOf(character)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                output.add(((buffer ushr bits) and 0xff).toByte())
            }
        }
        return output.toByteArray()
    }
}
