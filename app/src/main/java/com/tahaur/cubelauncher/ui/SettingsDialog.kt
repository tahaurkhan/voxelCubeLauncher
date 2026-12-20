package com.tahaur.cubelauncher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaur.cubelauncher.data.db.WorldBlockEntity
import com.tahaur.cubelauncher.data.prefs.MusicAppSelection
import com.tahaur.cubelauncher.data.prefs.ThemePreference
import com.tahaur.cubelauncher.data.prefs.WeatherLocation

/**
 * Clean Minecraft-styled Settings modal for Theme (Auto/Grass/Oak/Obsidian),
 * Baseplate Width (15..20 x 1 x 3 with shrink confirmation), Default Home, and Reset Layout.
 */
@Composable
fun SettingsDialog(
    visible: Boolean,
    themePreference: ThemePreference,
    baseplateWidth: Int,
    allowDuplicateApps: Boolean,
    weatherLocation: WeatherLocation,
    weatherStatusMessage: String?,
    musicApp: MusicAppSelection,
    installedApps: List<AppInventoryEntry>,
    worldBlocks: List<WorldBlockEntity>,
    onSelectTheme: (ThemePreference) -> Unit,
    onApplyBaseplateWidth: (newWidth: Int, removeOuterBlocks: Boolean) -> Unit,
    onToggleAllowDuplicateApps: (Boolean) -> Unit,
    onUpdateWeatherCity: (String) -> Unit,
    onSelectMusicApp: (packageName: String?, label: String?) -> Unit,
    onOpenDefaultHomeSettings: () -> Unit,
    onResetLayout: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    var pendingShrinkWidth by remember { mutableStateOf<Int?>(null) }
    var pendingShrinkCount by remember { mutableStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    var cityInput by remember(weatherLocation.city) { mutableStateOf(weatherLocation.city) }
    var showMusicPicker by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(enabled = pendingShrinkWidth != null || showMusicPicker) {
        if (pendingShrinkWidth != null) {
            pendingShrinkWidth = null
        } else if (showMusicPicker) {
            showMusicPicker = false
        }
    }

    val sortedMusicApps = remember(installedApps) {
        val keywords = listOf("music", "spotify", "audio", "player", "sound", "fm", "radio", "saavn", "wynk", "gaana", "vlc", "podcast")
        installedApps.sortedWith(
            compareByDescending<AppInventoryEntry> { app ->
                val lower = "${app.label} ${app.packageName}".lowercase()
                keywords.any { it in lower }
            }.thenBy { it.label.lowercase() }
        )
    }

    fun requestWidthChange(targetWidth: Int) {
        val clamped = targetWidth.coerceIn(15, 20)
        if (clamped == baseplateWidth) return

        val affected = BaseplatePlacementHelper.blocksOutsideWidth(worldBlocks, clamped).size
        if (clamped < baseplateWidth && affected > 0) {
            pendingShrinkWidth = clamped
            pendingShrinkCount = affected
        } else {
            onApplyBaseplateWidth(clamped, false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .imePadding()
                .fillMaxWidth(0.88f)
                .heightIn(max = 600.dp)
                .background(Color(0xF51E222B), RoundedCornerShape(8.dp))
                .border(2.5.dp, Color(0xFF565E6E), RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "⚙ Launcher Settings",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Done ✕",
                    color = Color(0xFFB0B8C8),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF2B303C))
                        .clickable { onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // 1. Environment Theme
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Platform & Sky Theme",
                    color = Color(0xFFB8C0CE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemePreference.entries.forEach { pref ->
                        val selected = pref == themePreference
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) Color(0xFF2B3B33) else Color(0xFF14171D))
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Color(0xFF69F0AE) else Color(0xFF3A4150),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onSelectTheme(pref) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(text = pref.badge, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (pref == ThemePreference.SYSTEM_AUTO) "Auto" else pref.label,
                                color = if (selected) Color.White else Color(0xFF9AA3B2),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Baseplate Size (15x1x3 .. 20x1x3)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Baseplate Size",
                        color = Color(0xFFB8C0CE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${baseplateWidth} × 1 × 3",
                        color = Color(0xFF69F0AE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (15..20).forEach { w ->
                        val selected = w == baseplateWidth
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) Color(0xFF2B3B33) else Color(0xFF14171D))
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Color(0xFF69F0AE) else Color(0xFF3A4150),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { requestWidthChange(w) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$w",
                                color = if (selected) Color.White else Color(0xFF9AA3B2),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 3. Allow Duplicate App Cubes toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF14171D))
                    .border(1.dp, Color(0xFF3A4150), RoundedCornerShape(6.dp))
                    .clickable { onToggleAllowDuplicateApps(!allowDuplicateApps) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Allow Duplicate Apps",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Place the same app multiple times",
                        color = Color(0xFF8C95A6),
                        fontSize = 10.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (allowDuplicateApps) Color(0xFF1B5E20) else Color(0xFF2B303C))
                        .border(
                            1.dp,
                            if (allowDuplicateApps) Color(0xFF69F0AE) else Color(0xFF4B5362),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (allowDuplicateApps) "ON" else "OFF",
                        color = if (allowDuplicateApps) Color(0xFF69F0AE) else Color(0xFFB0B8C8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 4. Live Weather City
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Weather City",
                        color = Color(0xFFB8C0CE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (weatherStatusMessage != null) {
                        Text(
                            text = weatherStatusMessage,
                            color = Color(0xFF80CBC4),
                            fontSize = 10.sp
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                val trimmed = cityInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    onUpdateWeatherCity(trimmed)
                                }
                            }
                        ),
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                        cursorBrush = SolidColor(Color(0xFF69F0AE)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF14171D))
                            .border(1.dp, Color(0xFF3A4150), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1F3B36))
                            .border(1.dp, Color(0xFF26A69A), RoundedCornerShape(6.dp))
                            .clickable {
                                keyboardController?.hide()
                                val trimmed = cityInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    onUpdateWeatherCity(trimmed)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "Set",
                            color = Color(0xFF80CBC4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 5. Music Player App Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF14171D))
                        .border(1.dp, Color(0xFF3A4150), RoundedCornerShape(6.dp))
                        .clickable { showMusicPicker = !showMusicPicker }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Jukebox Music App",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = musicApp.label ?: "System Default Player",
                            color = Color(0xFFFFD54F),
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        text = if (showMusicPicker) "Hide ▲" else "Select ▼",
                        color = Color(0xFF82B1FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showMusicPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF101318))
                            .border(1.dp, Color(0xFF3A4150), RoundedCornerShape(6.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (musicApp.packageName == null) Color(0xFF2B3B33) else Color.Transparent
                                )
                                .clickable {
                                    onSelectMusicApp(null, null)
                                    showMusicPicker = false
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "System Default Player",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        sortedMusicApps.forEach { app ->
                            val isSelected = app.packageName == musicApp.packageName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isSelected) Color(0xFF2B3B33) else Color.Transparent)
                                    .clickable {
                                        onSelectMusicApp(app.packageName, app.label)
                                        showMusicPicker = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    bitmap = app.iconBitmap,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = app.label,
                                    color = if (isSelected) Color(0xFF69F0AE) else Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 6. Daily-driver actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF263238))
                        .border(1.dp, Color(0xFF4F5D6B), RoundedCornerShape(6.dp))
                        .clickable { onOpenDefaultHomeSettings() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Set Default Home",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (confirmReset) Color(0xCC8E1C1C) else Color(0xFF2A2226))
                        .border(
                            1.dp,
                            if (confirmReset) Color(0xFFFF5252) else Color(0xFF5A3A40),
                            RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            if (confirmReset) {
                                confirmReset = false
                                onResetLayout()
                            } else {
                                confirmReset = true
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (confirmReset) "Tap to Confirm" else "Reset Island",
                        color = if (confirmReset) Color.White else Color(0xFFFF8A80),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Shrink warning dialog when outer blocks would be removed
        val shrinkWidth = pendingShrinkWidth
        if (shrinkWidth != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { pendingShrinkWidth = null }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.82f)
                        .background(Color(0xF522252E), RoundedCornerShape(4.dp))
                        .border(3.dp, Color(0xFF5A6272), RoundedCornerShape(4.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Shrink Baseplate?",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Shrinking to $shrinkWidth × 1 × 3 will remove $pendingShrinkCount block(s) placed on the outer edge. Apps return to Inventory without uninstalling.",
                        color = Color(0xFFB8C0CE),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFF3A404D), RoundedCornerShape(3.dp))
                                .border(2.dp, Color(0xFF6B7385), RoundedCornerShape(3.dp))
                                .clickable { pendingShrinkWidth = null }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xCC8E1C1C), RoundedCornerShape(3.dp))
                                .border(2.dp, Color(0xFFFF5252), RoundedCornerShape(3.dp))
                                .clickable {
                                    pendingShrinkWidth = null
                                    onApplyBaseplateWidth(shrinkWidth, true)
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Remove & Shrink",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
