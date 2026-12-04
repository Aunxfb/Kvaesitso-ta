package de.mm20.launcher2.aitags

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.util.UUID

/**
 * The API key never goes through the settings data store or the backup system. It lives in
 * Keystore-backed preferences (`ai_secrets.xml`), which both backup rule files exclude.
 *
 * [credentialId] is a random, non-secret value stored next to the key. It is rotated whenever the
 * key is set, so the validation fingerprint persisted in the cleartext settings file is never
 * derived from the key itself.
 */
class AiSecrets(private val context: Context) {

    private val preferences: SharedPreferences by lazy { createPreferences() }

    fun getApiKey(): String? = preferences.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }

    fun setApiKey(apiKey: String?) {
        val value = apiKey?.trim()?.takeIf { it.isNotBlank() }
        preferences.edit().apply {
            if (value == null) {
                remove(KEY_API_KEY)
            } else {
                putString(KEY_API_KEY, value)
            }
            // Any stored validation belongs to the previous key.
            putString(KEY_CREDENTIAL_ID, UUID.randomUUID().toString())
        }.apply()
    }

    /**
     * Stable for as long as the key does not change. Creates the value on first use.
     */
    fun getCredentialId(): String {
        preferences.getString(KEY_CREDENTIAL_ID, null)?.let { return it }
        val created = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_CREDENTIAL_ID, created).apply()
        return created
    }

    private fun createPreferences(catchErrors: Boolean = true): SharedPreferences {
        return try {
            val masterKey =
                MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            if (!catchErrors) throw e
            // A Keystore reset makes the old file unreadable. Drop it and start over.
            File(context.applicationInfo.dataDir, "shared_prefs/$FILE_NAME.xml").delete()
            createPreferences(catchErrors = false)
        }
    }

    private companion object {
        const val FILE_NAME = "ai_secrets"
        const val KEY_API_KEY = "api_key"
        const val KEY_CREDENTIAL_ID = "credential_id"
    }
}
