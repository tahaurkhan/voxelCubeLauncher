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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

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
    val stateVersion: Long
)

/**
 * Thread-safe live state aggregator and action dispatcher for Clock, Jukebox,
 * Search, Weather, and Battery/Torch widgets.
 */
class WidgetDataProvider(private val context: Context) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", Locale.getDefault())
    }
    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    }

    @Volatile
    private var torchOn: Boolean = false

    @Volatile
    private var trackIndex: Int = 0

    @Volatile
    private var weatherIndex: Int = 0

    private val versionCounter = AtomicLong(1L)

    @Volatile
    private var lastMinuteBucket: Long = -1L

    @Volatile
    private var lastBatteryPercent: Int = -1

    @Volatile
    private var lastMusicActive: Boolean? = null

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
    }

    fun release() {
        try {
            cameraManager.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
        }
    }

    private val demoTracks = listOf(
        "C418 - Sweden",
        "C418 - Wet Hands",
        "Lena Raine - Pigstep"
    )

    private val weatherStates = listOf(
        "24°C" to "Clear Sky",
        "21°C" to "Partly Cloudy",
        "18°C" to "Light Rain"
    )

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

        val now = Date(nowMillis)
        val cal = java.util.Calendar.getInstance().apply { time = now }

        val (temp, cond) = weatherStates[weatherIndex % weatherStates.size]

        return WidgetSnapshot(
            timeText = timeFormat.get()!!.format(now),
            dateText = dateFormat.get()!!.format(now),
            hour = cal.get(java.util.Calendar.HOUR),
            minute = cal.get(java.util.Calendar.MINUTE),
            second = cal.get(java.util.Calendar.SECOND),
            batteryPercent = batteryPct,
            isTorchOn = torchOn,
            isMusicPlaying = isPlaying,
            trackTitle = demoTracks[trackIndex % demoTracks.size],
            weatherTemp = temp,
            weatherCondition = cond,
            stateVersion = versionCounter.get()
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
        trackIndex = (trackIndex + 1) % demoTracks.size
        versionCounter.incrementAndGet()
    }

    fun refreshWeather() {
        weatherIndex = (weatherIndex + 1) % weatherStates.size
        versionCounter.incrementAndGet()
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

    private companion object {
        const val TAG = "WidgetDataProvider"
    }
}
