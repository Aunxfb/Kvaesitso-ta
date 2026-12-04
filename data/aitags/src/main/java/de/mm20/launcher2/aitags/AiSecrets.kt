package de.mm20.launcher2.aitags

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File

/**
 * The API key never goes through the settings data store or the backup system. It lives in
 * Keystore-backed preferences (`ai_secrets.xml`), which both backup rule files exclude.
 */
class AiSecrets(private val context: Context) {

    private val preferences: SharedPreferences by lazy { createPreferences() }

    fun getApiKey(): String? = preferences.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }

    fun setApiKey(apiKey: String?) {
        val value = apiKey?.trim()?.takeIf { it.isNotBlank() }
        if (value == null) {
            preferences.edit().remove(KEY_API_KEY).apply()
        } else {
            preferences.edit().putString(KEY_API_KEY, value).apply()
        }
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
    }
}
