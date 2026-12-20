package com.tahaur.cubelauncher.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.tahaur.cubelauncher.camera.CameraController
import com.tahaur.cubelauncher.data.InstalledApp
import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import com.tahaur.cubelauncher.data.prefs.HotbarSlotRecord
import com.tahaur.cubelauncher.data.prefs.MusicAppSelection
import com.tahaur.cubelauncher.data.prefs.ThemePreference
import com.tahaur.cubelauncher.data.prefs.WeatherLocation
import com.tahaur.cubelauncher.widgets.WidgetSnapshot
import com.tahaur.cubelauncher.widgets.WidgetTexturePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Root transparent Jetpack Compose HUD overlaid on top of [VoxelGLSurfaceView].
 */
@Composable
fun LauncherHud(
    installedApps: List<InstalledApp>,
    worldBlocks: List<WorldBlockEntity>,
    isBuildMode: Boolean,
    isInventoryOpen: Boolean,
    cameraMode: CameraController.Mode,
    themePreference: ThemePreference,
    baseplateWidth: Int,
    allowDuplicateApps: Boolean,
    weatherLocation: WeatherLocation,
    weatherStatusMessage: String?,
    musicApp: MusicAppSelection,
    pendingBreakBlock: WorldBlockEntity?,
    savedHotbarRecords: List<HotbarSlotRecord?>?,
    onToggleBuildMode: () -> Unit,
    onInventoryOpenChange: (Boolean) -> Unit,
    onToggleCameraMode: () -> Unit,
    onSelectThemePreference: (ThemePreference) -> Unit,
    onApplyBaseplateWidth: (newWidth: Int, removeOuterBlocks: Boolean) -> Unit,
    onAdjustIslandWidth: (Int) -> Unit,
    onToggleAllowDuplicateApps: (Boolean) -> Unit,
    onUpdateWeatherCity: (String) -> Unit,
    onSelectMusicApp: (packageName: String?, label: String?) -> Unit,
    onOpenDefaultHomeSettings: () -> Unit,
    onResetLayout: () -> Unit,
    onDropAppToBaseplate: (packageName: String, label: String) -> Unit,
    onLaunchAppFromInventory: (String) -> Unit,
    onConfirmBreak: (WorldBlockEntity) -> Unit,
    onDismissBreak: () -> Unit,
    onHotbarSlotsChanged: (List<HotbarSlotRecord?>) -> Unit,
    onActiveHotbarItemChanged: (HotbarSlotItem?) -> Unit,
    modifier: Modifier = Modifier
) {
    val inventoryApps by produceState<List<AppInventoryEntry>>(initialValue = emptyList(), installedApps) {
        value = withContext(Dispatchers.Default) {
            installedApps.map { app ->
                AppInventoryEntry(
                    uniqueKey = "${app.packageName}:${app.componentName.className}:${app.userHandle.hashCode()}",
                    label = app.label,
                    packageName = app.packageName,
                    iconBitmap = app.icon.toBitmap(width = 96, height = 96).asImageBitmap()
                )
            }
        }
    }

    val widgetThumbnails by produceState<Map<String, ImageBitmap>>(initialValue = emptyMap()) {
        value = withContext(Dispatchers.Default) {
            val painter = WidgetTexturePainter()
            val previewSnapshot = WidgetSnapshot(
                timeText = "12:30",
                dateText = "Thu, Dec 10",
                hour = 10,
                minute = 10,
                second = 30,
                batteryPercent = 85,
                isTorchOn = true,
                isMusicPlaying = true,
                trackTitle = "C418 - Sweden",
                weatherTemp = "24°C",
                weatherCondition = "Clear Sky",
                stateVersion = 1L
            )
            DEFAULT_WIDGET_BLOCKS.associate { w ->
                val raw = painter.paintWidget(w.blockType, w.spanX, w.spanY, previewSnapshot)
                val targetW = 192
                val targetH = (192 * w.spanY / w.spanX).coerceAtLeast(64)
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (!raw.isRecycled && raw != scaled) raw.recycle()
                w.blockType to scaled.asImageBitmap()
            }
        }
    }

    val appIconLookup = remember(inventoryApps) {
        inventoryApps.associateBy { it.packageName }
    }
    val appLabelLookup = remember(installedApps) {
        installedApps.associate { it.packageName to it.label }
    }

    var selectedSlotIndex by remember { mutableIntStateOf(0) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var hotbarSlots by remember { mutableStateOf<List<HotbarSlotItem?>>(List(6) { null }) }
    var hotbarHydrated by remember { mutableStateOf(false) }

    LaunchedEffect(inventoryApps, savedHotbarRecords, widgetThumbnails) {
        if (!hotbarHydrated) {
            if (savedHotbarRecords != null) {
                hotbarSlots = List(6) { idx ->
                    val rec = savedHotbarRecords.getOrNull(idx) ?: return@List null
                    val icon = if (rec.blockType == "APP") {
                        rec.packageName?.let { appIconLookup[it]?.iconBitmap }
                    } else {
                        widgetThumbnails[rec.blockType]
                    }
                    HotbarSlotItem(
                        id = rec.packageName ?: rec.blockType,
                        label = rec.label,
                        blockType = rec.blockType,
                        packageName = rec.packageName,
                        spanX = rec.spanX,
                        spanY = rec.spanY,
                        spanZ = rec.spanZ,
                        iconBitmap = icon
                    )
                }
                hotbarHydrated = true
            } else if (inventoryApps.isNotEmpty()) {
                val initial = MutableList<HotbarSlotItem?>(6) { null }
                inventoryApps.take(4).forEachIndexed { idx, app ->
                    initial[idx] = HotbarSlotItem(
                        id = app.packageName,
                        label = app.label,
                        blockType = "APP",
                        packageName = app.packageName,
                        iconBitmap = app.iconBitmap
                    )
                }
                hotbarSlots = initial.toList()
                hotbarHydrated = true
            }
        } else {
            hotbarSlots = hotbarSlots.map { slot ->
                when {
                    slot == null -> null
                    slot.blockType == "APP" && slot.packageName != null && slot.iconBitmap == null -> {
                        slot.copy(iconBitmap = appIconLookup[slot.packageName]?.iconBitmap)
                    }
                    slot.blockType != "APP" && slot.iconBitmap == null -> {
                        slot.copy(iconBitmap = widgetThumbnails[slot.blockType])
                    }
                    else -> slot
                }
            }
        }
    }

    BackHandler(enabled = pendingBreakBlock != null || isSettingsOpen || isInventoryOpen || isBuildMode) {
        when {
            pendingBreakBlock != null -> onDismissBreak()
            isSettingsOpen -> isSettingsOpen = false
            isInventoryOpen -> onInventoryOpenChange(false)
            isBuildMode -> onToggleBuildMode()
        }
    }

    fun persistSlots(slots: List<HotbarSlotItem?>) {
        onHotbarSlotsChanged(
            slots.map { item ->
                item?.let {
                    HotbarSlotRecord(
                        blockType = it.blockType,
                        packageName = it.packageName,
                        label = it.label,
                        spanX = it.spanX,
                        spanY = it.spanY,
                        spanZ = it.spanZ
                    )
                }
            }
        )
    }

    val activeSlot = hotbarSlots.getOrNull(selectedSlotIndex)
    LaunchedEffect(activeSlot) {
        onActiveHotbarItemChanged(activeSlot)
    }

    Box(modifier = modifier.fillMaxSize()) {
        BuildControls(
            isBuildMode = isBuildMode,
            cameraMode = cameraMode,
            baseplateWidth = baseplateWidth,
            onOpenSettings = { isSettingsOpen = true },
            onToggleBuildMode = onToggleBuildMode,
            onToggleCameraMode = onToggleCameraMode,
            onAdjustIslandWidth = onAdjustIslandWidth,
            modifier = Modifier.align(Alignment.TopEnd)
        )

        AnimatedVisibility(
            visible = isBuildMode,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            HotbarOverlay(
                slots = hotbarSlots,
                selectedSlotIndex = selectedSlotIndex,
                onSlotSelected = { index ->
                    selectedSlotIndex = index
                },
                onSwipeUpInventory = { onInventoryOpenChange(true) }
            )
        }

        InventoryDrawer(
            visible = isInventoryOpen,
            isBuildMode = isBuildMode,
            apps = inventoryApps,
            widgetThumbnails = widgetThumbnails,
            selectedSlotIndex = selectedSlotIndex,
            onAssignAppToHotbar = { app ->
                val updated = hotbarSlots.toMutableList()
                updated[selectedSlotIndex] = HotbarSlotItem(
                    id = app.packageName,
                    label = app.label,
                    blockType = "APP",
                    packageName = app.packageName,
                    iconBitmap = app.iconBitmap
                )
                hotbarSlots = updated
                persistSlots(updated)
                onInventoryOpenChange(false)
            },
            onDropAppToBaseplate = { app ->
                onInventoryOpenChange(false)
                onDropAppToBaseplate(app.packageName, app.label)
            },
            onLaunchApp = { app ->
                onInventoryOpenChange(false)
                onLaunchAppFromInventory(app.packageName)
            },
            onAssignWidgetToHotbar = { widget ->
                val updated = hotbarSlots.toMutableList()
                updated[selectedSlotIndex] = HotbarSlotItem(
                    id = widget.blockType,
                    label = widget.label,
                    blockType = widget.blockType,
                    spanX = widget.spanX,
                    spanY = widget.spanY,
                    spanZ = widget.spanZ,
                    iconBitmap = widgetThumbnails[widget.blockType]
                )
                hotbarSlots = updated
                persistSlots(updated)
                onInventoryOpenChange(false)
            },
            onDismiss = { onInventoryOpenChange(false) }
        )

        SettingsDialog(
            visible = isSettingsOpen,
            themePreference = themePreference,
            baseplateWidth = baseplateWidth,
            allowDuplicateApps = allowDuplicateApps,
            weatherLocation = weatherLocation,
            weatherStatusMessage = weatherStatusMessage,
            musicApp = musicApp,
            installedApps = inventoryApps,
            worldBlocks = worldBlocks,
            onSelectTheme = onSelectThemePreference,
            onApplyBaseplateWidth = onApplyBaseplateWidth,
            onToggleAllowDuplicateApps = onToggleAllowDuplicateApps,
            onUpdateWeatherCity = onUpdateWeatherCity,
            onSelectMusicApp = onSelectMusicApp,
            onOpenDefaultHomeSettings = {
                isSettingsOpen = false
                onOpenDefaultHomeSettings()
            },
            onResetLayout = {
                isSettingsOpen = false
                onResetLayout()
            },
            onDismiss = { isSettingsOpen = false }
        )

        val breakDisplayLabel = pendingBreakBlock?.let { block ->
            block.packageName?.let { appLabelLookup[it] }
                ?: DEFAULT_WIDGET_BLOCKS.firstOrNull { it.blockType == block.blockType }?.label
        }
        RemovalConfirmationDialog(
            block = pendingBreakBlock,
            displayLabel = breakDisplayLabel,
            onConfirmBreak = onConfirmBreak,
            onDismiss = onDismissBreak
        )
    }
}
