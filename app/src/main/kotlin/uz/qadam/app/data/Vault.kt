package uz.qadam.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Turns text into something only this phone can read back. */
interface Seal {
    fun close(text: String): String
    fun open(sealed: String): String?
}

/** AES key that lives in the Android Keystore and never leaves it. */
class KeystoreSeal : Seal {
    override fun close(text: String): String {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return encode(cipher.iv) + "." + encode(cipher.doFinal(text.toByteArray()))
    }

    override fun open(sealed: String): String? = try {
        val (iv, data) = sealed.split('.').map { Base64.decode(it, Base64.NO_WRAP) }
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        cipher.doFinal(data).decodeToString()
    } catch (e: GeneralSecurityException) {
        // The key is gone, for example after a restore on another phone. The person signs in again.
        Log.w("Vault", "cannot open", e)
        null
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private companion object {
        const val ALIAS = "qadam"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}

/** Secrets in a preferences file, sealed. Left out of backups. */
class SealedVault(context: Context, private val seal: Seal) : Vault {
    private val file = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    override fun get(key: String): String? = file.getString(key, null)?.let(seal::open)

    override fun set(key: String, value: String?) =
        file.edit { if (value == null) remove(key) else putString(key, seal.close(value)) }
}
