package com.ytsaver.app.data.prefs

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ytsaver.app.data.model.AppIconOption
import com.ytsaver.app.data.model.AppearanceSettings
import com.ytsaver.app.data.model.HudFontOption
import com.ytsaver.app.data.model.ScreenBackgroundKey
import com.ytsaver.app.data.model.ThemePreset
import com.ytsaver.app.data.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ytsaver_prefs")

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val appearanceKey = stringPreferencesKey("appearance_json")
    private val userSettingsKey = stringPreferencesKey("user_settings_json")

    val appearanceFlow: Flow<AppearanceSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[appearanceKey]
        if (raw.isNullOrBlank()) {
            AppearanceSettings()
        } else {
            runCatching { json.decodeFromString<AppearanceSettings>(raw) }
                .getOrDefault(AppearanceSettings())
        }
    }

    val userSettingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[userSettingsKey]
        if (raw.isNullOrBlank()) {
            UserSettings()
        } else {
            runCatching { json.decodeFromString<UserSettings>(raw) }
                .getOrDefault(UserSettings())
        }
    }

    suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[appearanceKey]?.let {
                runCatching { json.decodeFromString<AppearanceSettings>(it) }.getOrNull()
            } ?: AppearanceSettings()
            val updated = transform(current)
            prefs[appearanceKey] = json.encodeToString(updated)
        }
    }

    suspend fun applyPreset(preset: ThemePreset) {
        updateAppearance { current ->
            val base = AppearanceSettings.forPreset(preset)
            base.copy(
                screenBackgrounds = current.screenBackgrounds,
                customLogoPath = current.customLogoPath,
                customHeaderPath = current.customHeaderPath,
                customButtonPath = current.customButtonPath,
                fontOption = current.fontOption,
                customFontPath = current.customFontPath,
                textScale = current.textScale,
                cornerRadiusDp = current.cornerRadiusDp,
                animationSpeed = current.animationSpeed
            )
        }
    }

    suspend fun resetAppearanceToDefault() {
        withContext(Dispatchers.IO) {
            File(context.filesDir, "custom_assets").deleteRecursively()
        }
        context.dataStore.edit { prefs ->
            prefs[appearanceKey] = json.encodeToString(AppearanceSettings())
        }
    }

    suspend fun exportThemeJson(settings: AppearanceSettings): String {
        return json.encodeToString(settings)
    }

    suspend fun importThemeJson(rawJson: String): Result<Unit> = runCatching {
        val decoded = json.decodeFromString<AppearanceSettings>(rawJson)
        val sanitizedBg = decoded.screenBackgrounds.filterValues { File(it).exists() }
        val sanitized = decoded.copy(
            screenBackgrounds = sanitizedBg,
            customLogoPath = decoded.customLogoPath?.takeIf { File(it).exists() },
            customHeaderPath = decoded.customHeaderPath?.takeIf { File(it).exists() },
            customButtonPath = decoded.customButtonPath?.takeIf { File(it).exists() },
            customFontPath = decoded.customFontPath?.takeIf { File(it).exists() },
            fontOption = if (decoded.fontOption == HudFontOption.CUSTOM_TTF &&
                decoded.customFontPath?.let { File(it).exists() } != true
            ) {
                HudFontOption.DEFAULT_SANS
            } else {
                decoded.fontOption
            }
        )
        context.dataStore.edit { prefs ->
            prefs[appearanceKey] = json.encodeToString(sanitized)
        }
    }

    suspend fun copyMediaToInternal(uri: Uri, targetName: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val assetsDir = File(context.filesDir, "custom_assets").apply { mkdirs() }
            val mime = context.contentResolver.getType(uri)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }
                ?: "dat"
            // Delete previous files matching prefix to keep storage clean
            assetsDir.listFiles()?.filter { it.name.startsWith("${targetName}_") }?.forEach { it.delete() }
            val outFile = File(assetsDir, "${targetName}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun setScreenBackground(screen: ScreenBackgroundKey, uri: Uri?) {
        if (uri == null) {
            updateAppearance {
                it.screenBackgrounds[screen]?.let { oldPath -> File(oldPath).delete() }
                it.copy(screenBackgrounds = it.screenBackgrounds - screen)
            }
            return
        }
        val path = copyMediaToInternal(uri, "bg_${screen.name.lowercase()}") ?: return
        updateAppearance {
            it.copy(screenBackgrounds = it.screenBackgrounds + (screen to path))
        }
    }

    suspend fun setCustomLogo(uri: Uri?) {
        if (uri == null) {
            updateAppearance {
                it.customLogoPath?.let { p -> File(p).delete() }
                it.copy(customLogoPath = null)
            }
            return
        }
        val path = copyMediaToInternal(uri, "logo") ?: return
        updateAppearance { it.copy(customLogoPath = path) }
    }

    suspend fun setCustomHeader(uri: Uri?) {
        if (uri == null) {
            updateAppearance {
                it.customHeaderPath?.let { p -> File(p).delete() }
                it.copy(customHeaderPath = null)
            }
            return
        }
        val path = copyMediaToInternal(uri, "header") ?: return
        updateAppearance { it.copy(customHeaderPath = path) }
    }

    suspend fun setCustomButton(uri: Uri?) {
        if (uri == null) {
            updateAppearance {
                it.customButtonPath?.let { p -> File(p).delete() }
                it.copy(customButtonPath = null)
            }
            return
        }
        val path = copyMediaToInternal(uri, "button") ?: return
        updateAppearance { it.copy(customButtonPath = path) }
    }

    suspend fun importCustomFont(uri: Uri): Boolean {
        val path = copyMediaToInternal(uri, "font") ?: return false
        updateAppearance {
            it.copy(fontOption = HudFontOption.CUSTOM_TTF, customFontPath = path)
        }
        return true
    }

    suspend fun updateUserSettings(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[userSettingsKey]?.let {
                runCatching { json.decodeFromString<UserSettings>(it) }.getOrNull()
            } ?: UserSettings()
            val updated = transform(current)
            prefs[userSettingsKey] = json.encodeToString(updated)
        }
    }

    suspend fun switchAppIcon(option: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName
        AppIconOption.entries.forEach { entry ->
            val state = if (entry == option) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                ComponentName(pkg, "$pkg.${entry.aliasSuffix}"),
                state,
                PackageManager.DONT_KILL_APP
            )
        }
        updateUserSettings { it.copy(appIcon = option) }
    }
}
