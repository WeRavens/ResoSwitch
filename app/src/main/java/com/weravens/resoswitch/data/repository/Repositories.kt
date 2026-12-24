package com.weravens.resoswitch.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.AppProfile
import com.weravens.resoswitch.data.model.AppSettings
import com.weravens.resoswitch.data.model.BackupBundle
import com.weravens.resoswitch.data.model.DisplayInfo
import com.weravens.resoswitch.data.model.InstalledAppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.resoDataStore: DataStore<Preferences> by preferencesDataStore(name = "resoswitch_store")

val ResoJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

class ProfileRepository(private val context: Context) {
    private val keyProfiles = stringPreferencesKey("profiles_map_json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _profiles = MutableStateFlow<Map<String, AppProfile>>(emptyMap())
    val profiles: StateFlow<Map<String, AppProfile>> = _profiles.asStateFlow()

    init {
        scope.launch {
            context.resoDataStore.data
                .map { prefs -> prefs[keyProfiles] }
                .collect { raw ->
                    _profiles.value = decodeProfiles(raw)
                }
        }
    }

    suspend fun awaitInitialLoad() {
        val raw = context.resoDataStore.data.first()[keyProfiles]
        _profiles.value = decodeProfiles(raw)
    }

    suspend fun saveProfile(profile: AppProfile) {
        val updated = _profiles.value.toMutableMap().apply {
            put(profile.packageName, profile.copy(updatedAtMillis = System.currentTimeMillis()))
        }
        persist(updated)
    }

    suspend fun removeProfile(packageName: String) {
        val updated = _profiles.value.toMutableMap().apply {
            remove(packageName)
        }
        persist(updated)
    }

    suspend fun clearAll() {
        persist(emptyMap())
    }

    fun exportJson(settings: AppSettings): String {
        val bundle = BackupBundle(
            version = 1,
            profiles = _profiles.value.values.sortedBy { it.packageName },
            settings = settings
        )
        return ResoJson.encodeToString(bundle)
    }

    suspend fun importJson(raw: String, settingsRepository: SettingsRepository): Result<Int> = runCatching {
        val bundle = ResoJson.decodeFromString<BackupBundle>(raw)
        val validProfiles = bundle.profiles
            .filter { ValidationAndMath.isValidPackageName(it.packageName) }
            .associateBy { it.packageName }
        persist(validProfiles)
        settingsRepository.replace(bundle.settings)
        validProfiles.size
    }

    private suspend fun persist(map: Map<String, AppProfile>) {
        _profiles.value = map
        val encoded = ResoJson.encodeToString(map)
        context.resoDataStore.edit { prefs ->
            prefs[keyProfiles] = encoded
        }
    }

    private fun decodeProfiles(raw: String?): Map<String, AppProfile> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            ResoJson.decodeFromString<Map<String, AppProfile>>(raw)
        }.getOrDefault(emptyMap())
    }
}

class SettingsRepository(private val context: Context) {
    private val keySettings = stringPreferencesKey("settings_json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            context.resoDataStore.data
                .map { prefs -> prefs[keySettings] }
                .collect { raw ->
                    _settings.value = decodeSettings(raw)
                }
        }
    }

    suspend fun awaitInitialLoad() {
        val raw = context.resoDataStore.data.first()[keySettings]
        _settings.value = decodeSettings(raw)
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        replace(next)
    }

    suspend fun replace(settings: AppSettings) {
        _settings.value = settings
        val encoded = ResoJson.encodeToString(settings)
        context.resoDataStore.edit { prefs ->
            prefs[keySettings] = encoded
        }
    }

    private fun decodeSettings(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching {
            ResoJson.decodeFromString<AppSettings>(raw)
        }.getOrDefault(AppSettings())
    }
}

class AppCatalogRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager

    suspend fun loadInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        apps.asSequence()
            .filter { it.packageName != context.packageName }
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                @Suppress("DEPRECATION")
                val isGame = info.category == ApplicationInfo.CATEGORY_GAME ||
                    (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                InstalledAppInfo(
                    packageName = info.packageName,
                    label = label,
                    isSystemApp = isSystem,
                    isGame = isGame
                )
            }
            .sortedWith(compareBy<InstalledAppInfo>({ it.isSystemApp }, { it.label.lowercase() }))
            .toList()
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }
}

data class RuntimeSnapshot(
    val watcherRunning: Boolean = false,
    val currentForegroundPackage: String? = null,
    val activeDynamicProfile: AppProfile? = null,
    val lastDisplayInfo: DisplayInfo? = null
)

object RuntimeStateHolder {
    private val _state = MutableStateFlow(RuntimeSnapshot())
    val state: StateFlow<RuntimeSnapshot> = _state.asStateFlow()

    fun update(transform: (RuntimeSnapshot) -> RuntimeSnapshot) {
        _state.value = transform(_state.value)
    }
}
