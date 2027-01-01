package com.example.awancoalledger.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.Flow

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("awan_ledger_settings", Context.MODE_PRIVATE)

    fun getBusinessName(): String = prefs.getString("biz_name", "") ?: ""
    fun setBusinessName(value: String) = prefs.edit().putString("biz_name", value).apply()

    fun getOwnerName(): String = prefs.getString("owner_name", "") ?: ""
    fun setOwnerName(value: String) = prefs.edit().putString("owner_name", value).apply()

    fun getBusinessPhone(): String = prefs.getString("biz_phone", "") ?: ""
    fun setBusinessPhone(value: String) = prefs.edit().putString("biz_phone", value).apply()

    fun getBusinessAddress(): String = prefs.getString("biz_address", "") ?: ""
    fun setBusinessAddress(value: String) = prefs.edit().putString("biz_address", value).apply()

    fun getDefaultCountryCode(): String = prefs.getString("default_country_code", "+92") ?: "+92"
    fun setDefaultCountryCode(value: String) = prefs.edit().putString("default_country_code", value).apply()

    fun isAppLockEnabled(): Boolean = prefs.getBoolean("app_lock", false)
    fun setAppLockEnabled(value: Boolean) = prefs.edit().putBoolean("app_lock", value).apply()

    fun isBiometricsEnabled(): Boolean = prefs.getBoolean("biometrics", false)
    fun setBiometricsEnabled(value: Boolean) = prefs.edit().putBoolean("biometrics", value).apply()

    fun isDarkMode(): Boolean = prefs.getBoolean("dark_mode", false)
    fun setDarkMode(value: Boolean) = prefs.edit().putBoolean("dark_mode", value).apply()

    // THEME_SYSTEM, THEME_LIGHT, THEME_DARK — stays backward compatible with legacy dark_mode boolean.
    fun getThemeMode(): String {
        val saved = prefs.getString("theme_mode", null)
        if (saved == THEME_SYSTEM || saved == THEME_LIGHT || saved == THEME_DARK) {
            return saved
        }
        return if (prefs.contains("dark_mode")) {
            if (isDarkMode()) THEME_DARK else THEME_LIGHT
        } else {
            THEME_SYSTEM
        }
    }

    fun setThemeMode(mode: String) {
        val normalized = when (mode) {
            THEME_LIGHT -> THEME_LIGHT
            THEME_DARK -> THEME_DARK
            else -> THEME_SYSTEM
        }
        prefs.edit().apply {
            putString("theme_mode", normalized)
            if (normalized == THEME_DARK) putBoolean("dark_mode", true)
            if (normalized == THEME_LIGHT) putBoolean("dark_mode", false)
            apply()
        }
    }

    // Keep the original preference key for existing installs and backups.
    fun isLiquidGlassEnabled(): Boolean = prefs.getBoolean("frosted_glass", true)
    fun setLiquidGlassEnabled(value: Boolean) = prefs.edit().putBoolean("frosted_glass", value).apply()

    fun getLiquidGlassIntensity(): Int =
        prefs.getInt("liquid_glass_intensity", DEFAULT_LIQUID_GLASS_INTENSITY).coerceIn(0, 100)

    fun setLiquidGlassIntensity(value: Int) {
        prefs.edit().putInt("liquid_glass_intensity", value.coerceIn(0, 100)).apply()
    }

    fun getAppPin(): String = prefs.getString("app_pin", "1234") ?: "1234"
    fun setAppPin(value: String) = prefs.edit().putString("app_pin", value).apply()

    fun isPinConfigured(): Boolean = prefs.contains("app_pin")

    fun getAutoLockTimeoutSeconds(): Int =
        prefs.getInt("auto_lock_timeout_seconds", DEFAULT_AUTO_LOCK_TIMEOUT_SECONDS)

    fun setAutoLockTimeoutSeconds(seconds: Int) =
        prefs.edit().putInt("auto_lock_timeout_seconds", seconds).apply()

    fun isHideScreenPreviewEnabled(): Boolean = prefs.getBoolean("hide_screen_preview", false)
    fun setHideScreenPreviewEnabled(value: Boolean) =
        prefs.edit().putBoolean("hide_screen_preview", value).apply()

    fun getAccentColorHex(): String = prefs.getString("accent_color_hex", "#007AFF") ?: "#007AFF"
    fun setAccentColorHex(value: String) = prefs.edit().putString("accent_color_hex", value).apply()

    fun getCompanyLogoUri(): String? = prefs.getString("company_logo_uri", null)
    fun setCompanyLogoUri(value: String?) {
        val editor = prefs.edit().putString("company_logo_uri", value)
        if (value != null) editor.putBoolean("company_logo_cleared", false)
        editor.apply()
    }

    fun isCompanyLogoCleared(): Boolean = prefs.getBoolean("company_logo_cleared", false)
    fun setCompanyLogoCleared(value: Boolean) =
        prefs.edit().putBoolean("company_logo_cleared", value).apply()

    fun getSignatureUri(): String? = prefs.getString("signature_uri", null)
    fun setSignatureUri(value: String?) {
        val editor = prefs.edit().putString("signature_uri", value)
        if (value != null) editor.putBoolean("signature_cleared", false)
        editor.apply()
    }

    fun isSignatureCleared(): Boolean = prefs.getBoolean("signature_cleared", false)
    fun setSignatureCleared(value: Boolean) =
        prefs.edit().putBoolean("signature_cleared", value).apply()

    fun getOilChangeInterval(): Int = prefs.getInt("oil_change_interval", 3000)
    fun setOilChangeInterval(value: Int) = prefs.edit().putInt("oil_change_interval", value).apply()

    fun getSettingsLastUpdated(): Long = prefs.getLong("settings_last_updated", 0L)
    fun setSettingsLastUpdated(value: Long) = prefs.edit().putLong("settings_last_updated", value).apply()

    fun getLastExportAt(): Long = prefs.getLong("last_export_at", 0L)
    fun setLastExportAt(value: Long) = prefs.edit().putLong("last_export_at", value).apply()

    fun getLastSnapshotAt(): Long = prefs.getLong("last_snapshot_at", 0L)
    fun setLastSnapshotAt(value: Long) = prefs.edit().putLong("last_snapshot_at", value).apply()

    fun getBackupFolderUri(): String? = prefs.getString("backup_folder_uri", null)
    fun setBackupFolderUri(value: String?) = prefs.edit().putString("backup_folder_uri", value).apply()

    fun getBackupFolderLabel(): String = prefs.getString("backup_folder_label", "") ?: ""
    fun setBackupFolderLabel(value: String) = prefs.edit().putString("backup_folder_label", value).apply()

    fun isBackupFolderSkipped(): Boolean = prefs.getBoolean("backup_folder_skipped", false)
    fun setBackupFolderSkipped(value: Boolean) = prefs.edit().putBoolean("backup_folder_skipped", value).apply()

    fun isGridView(): Boolean = prefs.getBoolean("is_grid_view", false)
    fun setGridView(value: Boolean) = prefs.edit().putBoolean("is_grid_view", value).apply()

    
    fun isPartiesGridView(): Boolean = prefs.getBoolean("parties_grid_view", true)
    fun setPartiesGridView(value: Boolean) = prefs.edit().putBoolean("parties_grid_view", value).apply()

    fun isNotesGridView(): Boolean = prefs.getBoolean("notes_grid_view", true)
    fun setNotesGridView(value: Boolean) = prefs.edit().putBoolean("notes_grid_view", value).apply()

    fun isStockGridView(): Boolean = prefs.getBoolean("stock_grid_view", false)
    fun setStockGridView(value: Boolean) = prefs.edit().putBoolean("stock_grid_view", value).apply()

    fun clearImageUris() {
        prefs.edit()
            .remove("company_logo_uri")
            .remove("signature_uri")
            .remove("company_logo_cleared")
            .remove("signature_cleared")
            .apply()
    }

    fun clearAll() {
        val folderUri = getBackupFolderUri()
        val folderLabel = getBackupFolderLabel()
        val folderSkipped = isBackupFolderSkipped()
        prefs.edit().clear().apply()
        if (!folderUri.isNullOrBlank()) {
            setBackupFolderUri(folderUri)
            setBackupFolderLabel(folderLabel)
        }
        if (folderSkipped) {
            setBackupFolderSkipped(true)
        }
    }

    fun getDockItems(): List<String> {
        val saved = prefs.getString("dock_items", null)
        if (saved != null) {
            return saved.split(",")
        }
        return listOf("parties", "expenses", "inventory")
    }

    fun setDockItems(items: List<String>) {
        prefs.edit().putString("dock_items", items.joinToString(",")).apply()
    }

    fun getSettingsFlow(): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(Unit)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun getCountryConfigFlow(): Flow<CountryConfig> {
        return getSettingsFlow().map {
            val code = getDefaultCountryCode()
            SUPPORTED_COUNTRIES.find { it.code == code } ?: CountryConfig("Custom", code, 15)
        }
    }

    fun getOwnerNameFlow(): Flow<String> {
        return getSettingsFlow().map { getOwnerName() }
    }

    companion object {
        const val DEFAULT_LIQUID_GLASS_INTENSITY = 65
        const val THEME_SYSTEM = "SYSTEM"
        const val THEME_LIGHT = "LIGHT"
        const val THEME_DARK = "DARK"
        const val AUTO_LOCK_IMMEDIATE = 0
        const val AUTO_LOCK_1_MIN = 60
        const val AUTO_LOCK_5_MIN = 300
        const val AUTO_LOCK_15_MIN = 900
        const val AUTO_LOCK_ON_RESTART = -1
        const val DEFAULT_AUTO_LOCK_TIMEOUT_SECONDS = AUTO_LOCK_1_MIN
    }
}
