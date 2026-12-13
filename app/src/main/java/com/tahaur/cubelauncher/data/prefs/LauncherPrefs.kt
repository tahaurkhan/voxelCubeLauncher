package com.tahaur.cubelauncher.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tahaur.cubelauncher.camera.CameraController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voxel_launcher_prefs"
)

enum class EnvironmentTheme(
    val label: String,
    val badge: String,
    val skyTopR: Float,
    val skyTopG: Float,
    val skyTopB: Float,
    val skyR: Float,
    val skyG: Float,
    val skyB: Float,
    val baseR: Float,
    val baseG: Float,
    val baseB: Float,
    val frameBorderHex: String,
    val frameInnerHex: String
) {
    GRASS_ISLAND(
        label = "Grass",
        badge = "🌿",
        skyTopR = 0.22f, skyTopG = 0.50f, skyTopB = 0.86f,
        skyR = 0.62f, skyG = 0.84f, skyB = 0.96f,
        baseR = 0.36f, baseG = 0.68f, baseB = 0.30f,
        frameBorderHex = "#FF686E78",
        frameInnerHex = "#FF505660"
    ),
    DARK_OBSIDIAN(
        label = "Obsidian",
        badge = "🌑",
        skyTopR = 0.02f, skyTopG = 0.02f, skyTopB = 0.05f,
        skyR = 0.12f, skyG = 0.09f, skyB = 0.22f,
        baseR = 0.16f, baseG = 0.12f, baseB = 0.25f,
        frameBorderHex = "#FF452E63",
        frameInnerHex = "#FF241835"
    ),
    OAK_DESK(
        label = "Oak",
        badge = "🪵",
        skyTopR = 0.56f, skyTopG = 0.68f, skyTopB = 0.80f,
        skyR = 0.92f, skyG = 0.85f, skyB = 0.74f,
        baseR = 0.58f, baseG = 0.40f, baseB = 0.22f,
        frameBorderHex = "#FF845832",
        frameInnerHex = "#FF5C3C22"
    );

    fun next(): EnvironmentTheme {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class ThemePreference(val label: String, val badge: String) {
    SYSTEM_AUTO("Auto (System)", "🌗"),
    GRASS_ISLAND("Grass", "🌿"),
    OAK_DESK("Oak", "🪵"),
    DARK_OBSIDIAN("Obsidian", "🌑");

    fun resolve(isSystemDark: Boolean): EnvironmentTheme {
        return when (this) {
            SYSTEM_AUTO -> if (isSystemDark) EnvironmentTheme.DARK_OBSIDIAN else EnvironmentTheme.GRASS_ISLAND
            GRASS_ISLAND -> EnvironmentTheme.GRASS_ISLAND
            OAK_DESK -> EnvironmentTheme.OAK_DESK
            DARK_OBSIDIAN -> EnvironmentTheme.DARK_OBSIDIAN
        }
    }
}

data class HotbarSlotRecord(
    val blockType: String,
    val packageName: String?,
    val label: String,
    val spanX: Int,
    val spanY: Int,
    val spanZ: Int
)

data class WeatherLocation(
    val city: String = "New Delhi",
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090
)

data class MusicAppSelection(
    val packageName: String? = null,
    val label: String? = null
)

/**
 * Jetpack DataStore persistence for camera_mode, environment_theme, page_count, and hotbar_slots.
 */
class LauncherPrefs(private val context: Context) {

    private object Keys {
        val CAMERA_MODE = stringPreferencesKey("camera_mode")
        val ENVIRONMENT_THEME = stringPreferencesKey("environment_theme")
        val HOTBAR_SLOTS = stringPreferencesKey("hotbar_slots")
        val PAGE_COUNT = intPreferencesKey("page_count")
        val BASEPLATE_WIDTH = intPreferencesKey("baseplate_width")
        val ALLOW_DUPLICATE_APPS = booleanPreferencesKey("allow_duplicate_apps")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val MUSIC_APP_PACKAGE = stringPreferencesKey("music_app_package")
        val MUSIC_APP_LABEL = stringPreferencesKey("music_app_label")
    }

    private val safeDataFlow: Flow<Preferences> = context.launcherDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val cameraModeFlow: Flow<CameraController.Mode> = safeDataFlow.map { prefs ->
        when (prefs[Keys.CAMERA_MODE]) {
            CameraController.Mode.ORBIT_DIORAMA.name -> CameraController.Mode.ORBIT_DIORAMA
            else -> CameraController.Mode.TRACK_1D
        }
    }

    val themePreferenceFlow: Flow<ThemePreference> = safeDataFlow.map { prefs ->
        val raw = prefs[Keys.ENVIRONMENT_THEME]
        ThemePreference.entries.firstOrNull { it.name == raw } ?: ThemePreference.SYSTEM_AUTO
    }

    val baseplateWidthFlow: Flow<Int> = safeDataFlow.map { prefs ->
        (prefs[Keys.BASEPLATE_WIDTH] ?: 15).coerceIn(15, 20)
    }

    val allowDuplicateAppsFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[Keys.ALLOW_DUPLICATE_APPS] ?: false
    }

    val pageCountFlow: Flow<Int> = safeDataFlow.map { prefs ->
        (prefs[Keys.PAGE_COUNT] ?: 1).coerceAtLeast(1)
    }

    val hotbarSlotsFlow: Flow<List<HotbarSlotRecord?>?> = safeDataFlow.map { prefs ->
        val json = prefs[Keys.HOTBAR_SLOTS] ?: return@map null
        parseHotbarJson(json)
    }

    val weatherLocationFlow: Flow<WeatherLocation> = safeDataFlow.map { prefs ->
        WeatherLocation(
            city = prefs[Keys.WEATHER_CITY] ?: "New Delhi",
            latitude = prefs[Keys.WEATHER_LAT] ?: 28.6139,
            longitude = prefs[Keys.WEATHER_LON] ?: 77.2090
        )
    }

    val musicAppFlow: Flow<MusicAppSelection> = safeDataFlow.map { prefs ->
        MusicAppSelection(
            packageName = prefs[Keys.MUSIC_APP_PACKAGE],
            label = prefs[Keys.MUSIC_APP_LABEL]
        )
    }

    suspend fun setCameraMode(mode: CameraController.Mode) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.CAMERA_MODE] = mode.name
        }
    }

    suspend fun setThemePreference(pref: ThemePreference) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.ENVIRONMENT_THEME] = pref.name
        }
    }

    suspend fun setBaseplateWidth(width: Int) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.BASEPLATE_WIDTH] = width.coerceIn(15, 20)
        }
    }

    suspend fun setAllowDuplicateApps(allow: Boolean) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.ALLOW_DUPLICATE_APPS] = allow
        }
    }

    suspend fun setPageCount(count: Int) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.PAGE_COUNT] = count.coerceAtLeast(1)
        }
    }

    suspend fun setWeatherLocation(location: WeatherLocation) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.WEATHER_CITY] = location.city
            prefs[Keys.WEATHER_LAT] = location.latitude
            prefs[Keys.WEATHER_LON] = location.longitude
        }
    }

    suspend fun setMusicApp(packageName: String?, label: String?) {
        context.launcherDataStore.edit { prefs ->
            if (packageName == null || label == null) {
                prefs.remove(Keys.MUSIC_APP_PACKAGE)
                prefs.remove(Keys.MUSIC_APP_LABEL)
            } else {
                prefs[Keys.MUSIC_APP_PACKAGE] = packageName
                prefs[Keys.MUSIC_APP_LABEL] = label
            }
        }
    }

    suspend fun saveHotbarSlots(slots: List<HotbarSlotRecord?>) {
        val array = JSONArray()
        for (slot in slots.take(6)) {
            if (slot == null) {
                array.put(JSONObject.NULL)
            } else {
                array.put(
                    JSONObject().apply {
                        put("blockType", slot.blockType)
                        put("packageName", slot.packageName ?: JSONObject.NULL)
                        put("label", slot.label)
                        put("spanX", slot.spanX)
                        put("spanY", slot.spanY)
                        put("spanZ", slot.spanZ)
                    }
                )
            }
        }
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.HOTBAR_SLOTS] = array.toString()
        }
    }

    private fun parseHotbarJson(raw: String): List<HotbarSlotRecord?> {
        return try {
            val array = JSONArray(raw)
            List(6) { index ->
                if (index >= array.length() || array.isNull(index)) {
                    null
                } else {
                    val obj = array.getJSONObject(index)
                    HotbarSlotRecord(
                        blockType = obj.optString("blockType", "APP"),
                        packageName = obj.optString("packageName").takeIf {
                            it.isNotEmpty() && it != "null"
                        },
                        label = obj.optString("label", ""),
                        spanX = obj.optInt("spanX", 1),
                        spanY = obj.optInt("spanY", 1),
                        spanZ = obj.optInt("spanZ", 1)
                    )
                }
            }
        } catch (_: Exception) {
            List(6) { null }
        }
    }
}
