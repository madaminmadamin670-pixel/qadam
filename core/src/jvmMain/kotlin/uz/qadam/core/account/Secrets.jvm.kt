package uz.qadam.core.account

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal actual fun stretch(password: String, salt: ByteArray, rounds: Int): ByteArray =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded

internal actual fun randomBytes(count: Int): ByteArray = ByteArray(count).also(SecureRandom()::nextBytes)
