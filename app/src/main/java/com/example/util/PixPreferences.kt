package com.example.util

import android.content.Context

data class PixConfig(
    val pixKey: String = "",
    val keyType: String = "Celular", // "CPF/CNPJ", "Celular", "E-mail", "Chave Aleatória"
    val merchantName: String = "Meu Negócio",
    val merchantCity: String = "SAO PAULO"
)

object PixPreferences {
    private const val LEGACY_PREFS_NAME = "pix_settings_prefs"
    private const val PREFS_PREFIX = "pix_settings_prefs_"
    private const val KEY_PIX_KEY = "pix_key"
    private const val KEY_TYPE = "pix_key_type"
    private const val KEY_MERCHANT_NAME = "merchant_name"
    private const val KEY_MERCHANT_CITY = "merchant_city"

    private fun prefsNameForUser(userId: String?): String {
        val sanitized = userId?.trim()?.takeIf { it.isNotBlank() } ?: return ""
        return "$PREFS_PREFIX$sanitized"
    }

    fun getPixConfig(context: Context, userId: String?): PixConfig {
        val prefsName = prefsNameForUser(userId)
        if (prefsName.isEmpty()) return PixConfig()
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return PixConfig(
            pixKey = prefs.getString(KEY_PIX_KEY, "") ?: "",
            keyType = prefs.getString(KEY_TYPE, "Celular") ?: "Celular",
            merchantName = prefs.getString(KEY_MERCHANT_NAME, "Meu Negócio") ?: "Meu Negócio",
            merchantCity = prefs.getString(KEY_MERCHANT_CITY, "SAO PAULO") ?: "SAO PAULO"
        )
    }

    fun savePixConfig(context: Context, config: PixConfig, userId: String?) {
        val prefsName = prefsNameForUser(userId)
        if (prefsName.isEmpty()) return
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_PIX_KEY, config.pixKey.trim())
            .putString(KEY_TYPE, config.keyType)
            .putString(KEY_MERCHANT_NAME, config.merchantName.trim())
            .putString(KEY_MERCHANT_CITY, config.merchantCity.trim().uppercase())
            .apply()
    }

    fun hasLegacyOwnerlessPixConfig(context: Context): Boolean {
        val prefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_PIX_KEY, "").isNullOrBlank()
    }
}
