package com.tahaur.cubelauncher.widgets

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import com.tahaur.cubelauncher.data.prefs.MusicAppSelection
import com.tahaur.cubelauncher.data.prefs.WeatherLocation
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class WidgetSnapshot(
    val timeText: String,
    val dateText: String,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val batteryPercent: Int,
    val isTorchOn: Boolean,
    val isMusicPlaying: Boolean,
    val trackTitle: String,
    val weatherTemp: String,
    val weatherCondition: String,
    val stateVersion: Long,
    val weatherCity: String = "New Delhi"
)

object WeatherCodeMapper {
    fun describe(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
        71, 73, 75, 77, 85, 86 -> "Snow"
        95, 96, 99 -> "Thunderstorm"
        else -> "Cloudy"
    }
}

/**
 * Thread-safe live state aggregator and action dispatcher for Clock, Jukebox,
 * Search, Weather (Open-Meteo), and Battery/Torch widgets.
 */
class WidgetDataProvider(private val context: Context) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val weatherExecutor = Executors.newSingleThreadExecutor()

    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", Locale.getDefault())
    }
    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    }

    @Volatile
    private var torchOn: Boolean = false

    @Volatile
    private var musicApp: MusicAppSelection = MusicAppSelection()

    @Volatile
    private var weatherLocation: WeatherLocation = WeatherLocation()

    @Volatile
    private var liveWeatherTemp: String = "--°C"

    @Volatile
    private var liveWeatherCondition: String = "Loading..."

    private val isFetchingWeather = AtomicBoolean(false)
    private val versionCounter = AtomicLong(1L)

    @Volatile
    private var lastMinuteBucket: Long = -1L

    @Volatile
    private var lastBatteryPercent: Int = -1

    @Volatile
    private var lastMusicActive: Boolean? = null

    @Volatile
    private var lastWeatherFetchMs: Long = 0L

    private var flashCameraId: String? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashCameraId || flashCameraId == null) {
                if (torchOn != enabled) {
                    torchOn = enabled
                    versionCounter.incrementAndGet()
                }
            }
        }
    }

    init {
        flashCameraId = try {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
        try {
            cameraManager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
        refreshWeather()
    }

    fun release() {
        weatherExecutor.shutdownNow()
        try {
            cameraManager.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
        }
    }

    fun setWeatherLocation(location: WeatherLocation) {
        val changed = location != weatherLocation
        weatherLocation = location
        if (changed) {
            liveWeatherCondition = "Refreshing..."
            versionCounter.incrementAndGet()
            refreshWeather()
        }
    }

    fun setMusicApp(selection: MusicAppSelection) {
        if (selection != musicApp) {
            musicApp = selection
            versionCounter.incrementAndGet()
        }
    }

    fun currentSnapshot(): WidgetSnapshot {
        val nowMillis = System.currentTimeMillis()
        val minuteBucket = nowMillis / 60_000L
        val batteryPct = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .coerceIn(0, 100)
        val isPlaying = audioManager.isMusicActive

        if (minuteBucket != lastMinuteBucket ||
            batteryPct != lastBatteryPercent ||
            isPlaying != lastMusicActive
        ) {
            lastMinuteBucket = minuteBucket
            lastBatteryPercent = batteryPct
            lastMusicActive = isPlaying
            versionCounter.incrementAndGet()
        }

        if (nowMillis - lastWeatherFetchMs > WEATHER_AUTO_REFRESH_MS) {
            refreshWeather()
        }

        val now = Date(nowMillis)
        val cal = java.util.Calendar.getInstance().apply { time = now }
        val playerLabel = musicApp.label ?: "System Player"
        val musicSubtitle = if (isPlaying) "$playerLabel • Active" else "$playerLabel • Ready"

        return WidgetSnapshot(
            timeText = timeFormat.get()!!.format(now),
            dateText = dateFormat.get()!!.format(now),
            hour = cal.get(java.util.Calendar.HOUR),
            minute = cal.get(java.util.Calendar.MINUTE),
            second = cal.get(java.util.Calendar.SECOND),
            batteryPercent = batteryPct,
            isTorchOn = torchOn,
            isMusicPlaying = isPlaying,
            trackTitle = musicSubtitle,
            weatherTemp = liveWeatherTemp,
            weatherCondition = liveWeatherCondition,
            stateVersion = versionCounter.get(),
            weatherCity = weatherLocation.city
        )
    }

    fun toggleTorch() {
        val camId = flashCameraId ?: return
        val next = !torchOn
        try {
            cameraManager.setTorchMode(camId, next)
            torchOn = next
            versionCounter.incrementAndGet()
        } catch (e: Exception) {
            Log.w(TAG, "Torch toggle failed", e)
        }
    }

    fun togglePlayPause() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        versionCounter.incrementAndGet()
    }

    fun nextTrack() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        versionCounter.incrementAndGet()
    }

    fun openPreferredMusicApp() {
        val pkg = musicApp.packageName
        if (pkg != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                try {
                    context.startActivity(launchIntent)
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to open selected music app $pkg", e)
                }
            }
        }
        try {
            val musicIntent = Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_MUSIC
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(musicIntent)
        } catch (e: Exception) {
            Log.w(TAG, "No music app available to launch", e)
        }
    }

    fun refreshWeather() {
        if (!isFetchingWeather.compareAndSet(false, true)) return
        val loc = weatherLocation
        lastWeatherFetchMs = System.currentTimeMillis()
        try {
            weatherExecutor.execute {
                try {
                    val endpoint = "https://api.open-meteo.com/v1/forecast" +
                        "?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                        "&current=temperature_2m,weather_code"
                    val body = httpGet(endpoint)
                    val current = JSONObject(body).getJSONObject("current")
                    val tempC = current.getDouble("temperature_2m").roundToInt()
                    val code = current.getInt("weather_code")
                    liveWeatherTemp = "${tempC}°C"
                    liveWeatherCondition = WeatherCodeMapper.describe(code)
                } catch (e: Exception) {
                    Log.w(TAG, "Weather fetch failed", e)
                    if (liveWeatherTemp == "--°C") {
                        liveWeatherCondition = "Offline • Tap retry"
                    }
                } finally {
                    isFetchingWeather.set(false)
                    versionCounter.incrementAndGet()
                }
            }
        } catch (_: Exception) {
            isFetchingWeather.set(false)
        }
    }

    fun geocodeCity(cityQuery: String): WeatherLocation? {
        val trimmed = cityQuery.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val endpoint = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            val body = httpGet(endpoint)
            val results = JSONObject(body).optJSONArray("results") ?: return null
            if (results.length() == 0) return null
            val first = results.getJSONObject(0)
            val name = first.getString("name")
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            WeatherLocation(city = name, latitude = lat, longitude = lon)
        } catch (e: Exception) {
            Log.w(TAG, "City geocoding failed for $trimmed", e)
            null
        }
    }

    fun launchSearch() {
        val candidates = listOf(
            Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_WEB_SEARCH).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        Log.w(TAG, "No system search activity found")
    }

    private fun dispatchMediaKey(keyCode: Int) {
        try {
            val eventTime = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to dispatch media key $keyCode", e)
        }
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = HTTP_TIMEOUT_MS
            readTimeout = HTTP_TIMEOUT_MS
            requestMethod = "GET"
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val TAG = "WidgetDataProvider"
        const val HTTP_TIMEOUT_MS = 6000
        const val WEATHER_AUTO_REFRESH_MS = 15 * 60_000L
    }
}
