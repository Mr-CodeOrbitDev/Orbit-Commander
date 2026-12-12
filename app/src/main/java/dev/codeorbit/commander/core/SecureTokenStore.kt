package dev.codeorbit.commander.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class Service(val label: String, val hint: String) {
    VERCEL("Vercel", "Create a token in Account Settings, Tokens"),
    SUPABASE("Supabase", "Create a token in Account, Access Tokens"),
    GITHUB("GitHub", "Fine-grained token with repo, Actions and Secrets access")
}

/** Tokens never leave this device; values are encrypted with AES-256 (Android Keystore master key). */
class SecureTokenStore(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx,
        "commander_tokens",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun get(s: Service): String? = prefs.getString(s.name, null)
    fun put(s: Service, token: String) = prefs.edit().putString(s.name, token).apply()
    fun clear(s: Service) = prefs.edit().remove(s.name).apply()

    /** Other secrets, such as the Anthropic API key. */
    fun secret(name: String): String? = prefs.getString("secret:$name", null)
    fun putSecret(name: String, value: String) = prefs.edit().putString("secret:$name", value).apply()
    fun clearSecret(name: String) = prefs.edit().remove("secret:$name").apply()
}
