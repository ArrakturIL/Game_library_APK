package app.nastolki.prototype.data.cloud

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypt before entering the DB. AAD binds each value to its purpose and stable row ID. */
internal class CloudSecretCodec(private val key: () -> SecretKey) {
    private val encoding = Base64.getUrlEncoder().withoutPadding()
    private val decoding = Base64.getUrlDecoder()

    fun seal(purpose: String, text: String?): String? {
        if (text == null) return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad(purpose))
        val encrypted = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return "v1:" + encoding.encodeToString(cipher.iv) + ":" + encoding.encodeToString(encrypted)
    }

    /** Lost device key / failed authentication: treat the secret as unavailable, never as plaintext. */
    fun open(purpose: String, value: String?): String? {
        if (value == null) return null
        val format = value.split(':')
        if (format.size != 3 || format[0] != "v1") return null
        return try {
            val iv = decoding.decode(format[1])
            if (iv.size != 12) return null
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad(purpose))
            cipher.doFinal(decoding.decode(format[2])).toString(Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun aad(purpose: String) = "nastolki:cloud-secret:v1:$purpose".toByteArray(Charsets.UTF_8)

    companion object {
        private const val TRANSFORM = "AES/GCM/NoPadding"
    }
}

/** AndroidKeyStore is private per app UID; no key file is kept in the application directory. */
internal object AndroidCloudSecrets {
    private const val ALIAS = "nastolki-cloud-aes-v1"

    fun codec() = CloudSecretCodec(::key)

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val specs = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(specs)
            generateKey()
        }
    }
}
