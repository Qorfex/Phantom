package app.phantom

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import app.phantom.core.Identity
import app.phantom.core.IdentityVault
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Android side of IdentityVault: an atomic file, sealed by an Android Keystore AES-GCM key. */
class IdentityStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "identity.bin"))
    private val alias = "phantom_identity_wrap"

    private val store = object : IdentityVault.Store {
        override fun read(): ByteArray? = if (file.baseFile.exists()) file.readFully() else null

        override fun write(sealed: ByteArray) {
            val out = file.startWrite()
            try {
                out.write(sealed)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        }
    }

    private val wrapper = object : IdentityVault.Wrapper {
        override fun seal(plain: ByteArray): ByteArray {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build()
            )
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
            return cipher.iv + cipher.doFinal(plain)
        }

        override fun open(sealed: ByteArray): ByteArray {
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(alias, null) as SecretKey?) { "wrapping key missing" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
            return cipher.doFinal(sealed, 12, sealed.size - 12)
        }
    }

    /** Throws if a stored identity cannot be read; it is never silently replaced. */
    fun loadOrCreate(): Identity = IdentityVault.loadOrCreate(store, wrapper, SecureRandom())
}
