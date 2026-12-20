package com.tahaur.cubelauncher

import android.content.Intent
import android.database.sqlite.SQLiteConstraintException
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.tahaur.cubelauncher.camera.CameraController
import com.tahaur.cubelauncher.data.AppRepository
import com.tahaur.cubelauncher.data.InstalledApp
import com.tahaur.cubelauncher.data.db.LauncherDatabase
import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import com.tahaur.cubelauncher.data.prefs.LauncherPrefs
import com.tahaur.cubelauncher.data.prefs.MusicAppSelection
import com.tahaur.cubelauncher.data.prefs.ThemePreference
import com.tahaur.cubelauncher.data.prefs.WeatherLocation
import com.tahaur.cubelauncher.gl.VoxelGLSurfaceView
import com.tahaur.cubelauncher.gl.VoxelRenderer
import com.tahaur.cubelauncher.ui.BaseplatePlacementHelper
import com.tahaur.cubelauncher.ui.HotbarSlotItem
import com.tahaur.cubelauncher.ui.LauncherHud
import com.tahaur.cubelauncher.widgets.WidgetDataProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single-task HOME launcher activity hosting the full-screen VoxelGLSurfaceView,
 * Room persistence, DataStore preferences, dynamic package sync, and Compose HUD.
 */
class MainActivity : ComponentActivity() {

    private var glSurfaceView: VoxelGLSurfaceView? = null
    private var isBuildModeState by mutableStateOf(false)
    private var isInventoryOpenState by mutableStateOf(false)
    private lateinit var appRepository: AppRepository
    private lateinit var database: LauncherDatabase
    private lateinit var prefs: LauncherPrefs
    private lateinit var widgetDataProvider: WidgetDataProvider

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appRepository = AppRepository(this)
        database = LauncherDatabase.getInstance(this)
        prefs = LauncherPrefs(this)
        widgetDataProvider = WidgetDataProvider(this)
        val dao = database.worldBlockDao()

        val surfaceView = VoxelGLSurfaceView(this).apply {
            setWidgetDataProvider(widgetDataProvider)
        }.also {
            glSurfaceView = it
        }

        fun launchOrToast(packageName: String) {
            if (!appRepository.launchPackage(packageName)) {
                Toast.makeText(
                    this@MainActivity,
                    "Unable to launch app",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        setContent {
            val scope = rememberCoroutineScope()
            val isSystemDark = isSystemInDarkTheme()
            var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
            val isBuildMode = isBuildModeState
            val isInventoryOpen = isInventoryOpenState
            var activeHotbarItem by remember { mutableStateOf<HotbarSlotItem?>(null) }
            var pendingBreakBlock by remember { mutableStateOf<WorldBlockEntity?>(null) }

            val worldBlocks by dao.observeAllBlocks().collectAsState(initial = emptyList())
            val cameraMode by prefs.cameraModeFlow.collectAsState(initial = CameraController.Mode.TRACK_1D)
            val themePreference by prefs.themePreferenceFlow.collectAsState(initial = ThemePreference.SYSTEM_AUTO)
            val baseplateWidth by prefs.baseplateWidthFlow.collectAsState(initial = 15)
            val allowDuplicateApps by prefs.allowDuplicateAppsFlow.collectAsState(initial = false)
            val savedHotbarRecords by prefs.hotbarSlotsFlow.collectAsState(initial = null)
            val weatherLocation by prefs.weatherLocationFlow.collectAsState(initial = WeatherLocation())
            val musicApp by prefs.musicAppFlow.collectAsState(initial = MusicAppSelection())
            var weatherStatusMessage by remember { mutableStateOf<String?>(null) }

            val resolvedTheme = themePreference.resolve(isSystemDark)

            LaunchedEffect(weatherLocation) {
                widgetDataProvider.setWeatherLocation(weatherLocation)
            }

            LaunchedEffect(musicApp) {
                widgetDataProvider.setMusicApp(musicApp)
            }

            LaunchedEffect(worldBlocks) {
                surfaceView.setWorldBlocks(worldBlocks)
            }

            LaunchedEffect(isBuildMode) {
                surfaceView.setBuildMode(isBuildMode)
            }

            LaunchedEffect(cameraMode) {
                surfaceView.setCameraMode(cameraMode)
            }

            LaunchedEffect(resolvedTheme) {
                surfaceView.setEnvironmentTheme(resolvedTheme)
            }

            LaunchedEffect(baseplateWidth) {
                surfaceView.setBaseplateWidth(baseplateWidth)
            }

            LaunchedEffect(activeHotbarItem) {
                val item = activeHotbarItem
                surfaceView.setHeldHotbarItem(
                    packageName = item?.packageName,
                    isWidget = item != null && item.blockType != "APP",
                    spanX = item?.spanX ?: 1,
                    spanY = item?.spanY ?: 1,
                    spanZ = item?.spanZ ?: 1
                )
            }

            LaunchedEffect(Unit) {
                val apps = withContext(Dispatchers.IO) {
                    database.seedInitialBlocksIfEmpty(appRepository)
                    appRepository.loadInstalledApps()
                }
                installedApps = apps
                surfaceView.setInstalledApps(apps)
            }

            DisposableEffect(Unit) {
                appRepository.registerPackageCallback(
                    onPackagesChanged = {
                        scope.launch(Dispatchers.IO) {
                            val updated = appRepository.loadInstalledApps()
                            withContext(Dispatchers.Main) {
                                installedApps = updated
                                surfaceView.setInstalledApps(updated)
                            }
                        }
                    },
                    onPackageRemoved = { removedPkg ->
                        scope.launch(Dispatchers.IO) {
                            dao.deleteByPackageName(removedPkg)
                        }
                    }
                )
                onDispose {
                    appRepository.unregisterPackageCallback()
                }
            }

            LaunchedEffect(surfaceView) {
                surfaceView.setOnSwipeUpInventoryListener {
                    surfaceView.post { isInventoryOpenState = true }
                }
                surfaceView.setOnCameraModeChangedListener { newMode ->
                    scope.launch(Dispatchers.IO) {
                        prefs.setCameraMode(newMode)
                    }
                }
                surfaceView.setBuildCallbacks(
                    VoxelRenderer.BuildCallbacks(
                        onLaunchApp = { packageName ->
                            surfaceView.postDelayed({
                                launchOrToast(packageName)
                            }, LAUNCH_DELAY_MS)
                        },
                        onPlaceBlock = { x, y, z ->
                            val item = activeHotbarItem ?: return@BuildCallbacks
                            scope.launch(Dispatchers.IO) {
                                val pkg = item.packageName
                                if (item.blockType == "APP" && pkg != null && !allowDuplicateApps) {
                                    val existing = dao.getBlockByPackage(pkg)
                                    if (existing != null) {
                                        surfaceView.performInvalidHaptic()
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "${item.label} is already placed",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        return@launch
                                    }
                                }
                                try {
                                    dao.insertBlock(
                                        WorldBlockEntity(
                                            pageIndex = 0,
                                            x = x,
                                            y = y,
                                            z = z,
                                            spanX = item.spanX,
                                            spanY = item.spanY,
                                            spanZ = item.spanZ,
                                            blockType = item.blockType,
                                            packageName = pkg
                                        )
                                    )
                                } catch (_: SQLiteConstraintException) {
                                    surfaceView.performInvalidHaptic()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Grid cell is already occupied",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        onMoveBlock = { blockId, x, y, z ->
                            scope.launch(Dispatchers.IO) {
                                try {
                                    dao.updateBlockPosition(blockId, 0, x, y, z)
                                } catch (_: SQLiteConstraintException) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Destination cell is occupied",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        onRequestBreakConfirmation = { block ->
                            surfaceView.post { pendingBreakBlock = block }
                        },
                        onHapticSnap = { surfaceView.performSnapHaptic() },
                        onHapticPageSnap = { surfaceView.performSnapHaptic() },
                        onHapticInvalid = { surfaceView.performInvalidHaptic() }
                    )
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { surfaceView }
                )
                LauncherHud(
                    installedApps = installedApps,
                    worldBlocks = worldBlocks,
                    isBuildMode = isBuildMode,
                    isInventoryOpen = isInventoryOpen,
                    cameraMode = cameraMode,
                    themePreference = themePreference,
                    baseplateWidth = baseplateWidth,
                    allowDuplicateApps = allowDuplicateApps,
                    weatherLocation = weatherLocation,
                    weatherStatusMessage = weatherStatusMessage,
                    musicApp = musicApp,
                    pendingBreakBlock = pendingBreakBlock,
                    savedHotbarRecords = savedHotbarRecords,
                    onToggleBuildMode = { isBuildModeState = !isBuildModeState },
                    onInventoryOpenChange = { isInventoryOpenState = it },
                    onToggleCameraMode = {
                        val next = if (cameraMode == CameraController.Mode.TRACK_1D) {
                            CameraController.Mode.ORBIT_DIORAMA
                        } else {
                            CameraController.Mode.TRACK_1D
                        }
                        scope.launch(Dispatchers.IO) {
                            prefs.setCameraMode(next)
                        }
                    },
                    onSelectThemePreference = { pref ->
                        scope.launch(Dispatchers.IO) {
                            prefs.setThemePreference(pref)
                        }
                    },
                    onApplyBaseplateWidth = { newWidth, removeOuterBlocks ->
                        scope.launch(Dispatchers.IO) {
                            if (removeOuterBlocks) {
                                val bounds = BaseplatePlacementHelper.boundsForWidth(newWidth)
                                dao.deleteBlocksOutsideX(bounds.first, bounds.last)
                            }
                            prefs.setBaseplateWidth(newWidth)
                        }
                    },
                    onAdjustIslandWidth = { delta ->
                        val targetWidth = (baseplateWidth + delta).coerceIn(15, 20)
                        if (targetWidth != baseplateWidth) {
                            scope.launch(Dispatchers.IO) {
                                val hasOuterBlocks = BaseplatePlacementHelper
                                    .blocksOutsideWidth(dao.getAllBlocks(), targetWidth)
                                    .isNotEmpty()
                                if (hasOuterBlocks) {
                                    surfaceView.performInvalidHaptic()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Move outer blocks inward first",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                } else {
                                    surfaceView.performSnapHaptic()
                                    prefs.setBaseplateWidth(targetWidth)
                                }
                            }
                        }
                    },
                    onToggleAllowDuplicateApps = { allow ->
                        scope.launch(Dispatchers.IO) {
                            prefs.setAllowDuplicateApps(allow)
                        }
                    },
                    onUpdateWeatherCity = { query ->
                        weatherStatusMessage = "Searching..."
                        scope.launch(Dispatchers.IO) {
                            val resolved = widgetDataProvider.geocodeCity(query)
                            if (resolved != null) {
                                prefs.setWeatherLocation(resolved)
                                withContext(Dispatchers.Main) {
                                    weatherStatusMessage = "Updated: ${resolved.city}"
                                }
                            } else {
                                withContext(Dispatchers.Main) {
                                    weatherStatusMessage = "City not found"
                                }
                            }
                        }
                    },
                    onSelectMusicApp = { pkg, label ->
                        scope.launch(Dispatchers.IO) {
                            prefs.setMusicApp(pkg, label)
                        }
                    },
                    onOpenDefaultHomeSettings = {
                        try {
                            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                        } catch (_: Exception) {
                            Toast.makeText(
                                this@MainActivity,
                                "Open Settings > Apps > Default Home App",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onResetLayout = {
                        scope.launch(Dispatchers.IO) {
                            dao.deleteAllBlocks()
                            database.seedInitialBlocksIfEmpty(appRepository)
                        }
                    },
                    onDropAppToBaseplate = { packageName, label ->
                        scope.launch(Dispatchers.IO) {
                            if (!allowDuplicateApps && dao.getBlockByPackage(packageName) != null) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "$label is already placed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                return@launch
                            }
                            val existingBlocks = dao.getAllBlocks()
                            val placedCoord = BaseplatePlacementHelper.findFirstAvailableBaseplateCell(
                                existingBlocks = existingBlocks,
                                baseplateWidth = baseplateWidth
                            )
                            if (placedCoord == null) {
                                surfaceView.performInvalidHaptic()
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Baseplate is full — expand in Settings",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                return@launch
                            }
                            val (px, pz) = placedCoord
                            try {
                                dao.insertBlock(
                                    WorldBlockEntity(
                                        pageIndex = 0,
                                        x = px,
                                        y = 0,
                                        z = pz,
                                        spanX = 1,
                                        spanY = 1,
                                        spanZ = 1,
                                        blockType = "APP",
                                        packageName = packageName
                                    )
                                )
                                surfaceView.performSnapHaptic()
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Placed $label on island ($px, 0, $pz)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } catch (_: SQLiteConstraintException) {
                                surfaceView.performInvalidHaptic()
                            }
                        }
                    },
                    onLaunchAppFromInventory = { packageName ->
                        launchOrToast(packageName)
                    },
                    onConfirmBreak = { block ->
                        pendingBreakBlock = null
                        scope.launch(Dispatchers.IO) {
                            dao.deleteBlockById(block.id)
                        }
                    },
                    onDismissBreak = { pendingBreakBlock = null },
                    onHotbarSlotsChanged = { slots ->
                        scope.launch(Dispatchers.IO) {
                            prefs.saveHotbarSlots(slots)
                        }
                    },
                    onActiveHotbarItemChanged = { item -> activeHotbarItem = item }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            isBuildModeState = false
            isInventoryOpenState = false
            glSurfaceView?.recenterCamera()
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
    }

    override fun onPause() {
        glSurfaceView?.onPause()
        super.onPause()
    }

    override fun onStop() {
        isBuildModeState = false
        super.onStop()
    }

    override fun onDestroy() {
        widgetDataProvider.release()
        glSurfaceView?.release()
        glSurfaceView = null
        super.onDestroy()
    }

    private companion object {
        const val LAUNCH_DELAY_MS = 120L
    }
}
