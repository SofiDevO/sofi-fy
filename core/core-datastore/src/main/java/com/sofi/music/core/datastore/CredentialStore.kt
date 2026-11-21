package com.sofi.music.core.datastore

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.sofi.music.core.model.AuthType
import com.sofi.music.core.model.Credentials
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Securely stores provider credentials using EncryptedSharedPreferences.
 *
 * Credentials are encrypted at rest with a master key managed by Android Keystore.
 */
@Singleton
class CredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "secure_credentials",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun saveCredentials(
        providerId: String,
        credentials: Credentials,
    ) {
        prefs.edit()
            .putString("${providerId}_serverUrl", credentials.serverUrl.orEmpty())
            .putString("${providerId}_username", credentials.username.orEmpty())
            .putString("${providerId}_password", credentials.password.orEmpty())
            .putString("${providerId}_apiKey", credentials.apiKey.orEmpty())
            .apply()
    }

    fun getCredentials(providerId: String): Credentials? {
        val serverUrl = prefs.getString("${providerId}_serverUrl", null) ?: return null
        val username = prefs.getString("${providerId}_username", null).orEmpty()
        val password = prefs.getString("${providerId}_password", null).orEmpty()
        val apiKey = prefs.getString("${providerId}_apiKey", null).orEmpty()

        val authType = when {
            apiKey.isNotBlank() -> AuthType.API_KEY
            username.isNotBlank() && password.isNotBlank() -> AuthType.PASSWORD
            else -> return null
        }

        return Credentials(
            providerId = providerId,
            serverUrl = serverUrl,
            username = username.ifBlank { null },
            password = password.ifBlank { null },
            apiKey = apiKey.ifBlank { null },
            authType = authType,
        )
    }

    fun deleteCredentials(providerId: String) {
        prefs.edit()
            .remove("${providerId}_serverUrl")
            .remove("${providerId}_username")
            .remove("${providerId}_password")
            .remove("${providerId}_apiKey")
            .apply()
    }

    fun hasCredentials(providerId: String): Boolean {
        return prefs.contains("${providerId}_serverUrl")
    }
}
