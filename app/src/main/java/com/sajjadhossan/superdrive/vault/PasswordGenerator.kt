package com.sajjadhossan.superdrive.vault

import java.security.SecureRandom

object PasswordGenerator {

    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{};:,.?"

    fun generate(
        length: Int,
        lowercase: Boolean = true,
        uppercase: Boolean = true,
        digits: Boolean = true,
        symbols: Boolean = true,
    ): String {
        val pools = buildList {
            if (lowercase) add(LOWERCASE)
            if (uppercase) add(UPPERCASE)
            if (digits) add(DIGITS)
            if (symbols) add(SYMBOLS)
        }
        if (pools.isEmpty()) return ""
        val all = pools.joinToString("")
        val random = SecureRandom()
        val size = length.coerceIn(4, 128)
        val password = CharArray(size) { all[random.nextInt(all.length)] }
        pools.forEachIndexed { position, pool ->
            if (position < size) {
                password[position] = pool[random.nextInt(pool.length)]
            }
        }
        for (position in password.indices.reversed()) {
            val swap = random.nextInt(position + 1)
            val temporary = password[position]
            password[position] = password[swap]
            password[swap] = temporary
        }
        return String(password)
    }
}
