package io.github.skynettheone.gauge.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.skynettheone.gauge.domain.Pairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

private const val ALIAS = "pairing"
private const val IV_BYTES = 12

/** The pairing, encrypted with an AES key that stays inside the phone's Keystore. */
class KeystoreVault(private val store: TextStore) : KeyVault {
    override suspend fun load(): Pairing? = withContext(Dispatchers.IO) {
        val sealed = store.read() ?: return@withContext null
        try {
            val bytes = Base64.decode(sealed)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            val (url, phoneKey) = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString().split('\n')
            Pairing(url, phoneKey)
        } catch (_: GeneralSecurityException) {
            null // the Keystore lost its key, so the phone has to pair again
        } catch (_: ProviderException) {
            null // the Keystore itself failed; the saved pairing stays for the next try
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override suspend fun save(pairing: Pairing) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val text = cipher.doFinal("${pairing.url}\n${pairing.phoneKey}".encodeToByteArray())
        store.write(Base64.encode(cipher.iv + text))
    }

    override suspend fun clear() = store.write("")

    private fun key(): SecretKey {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keystore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }
}
