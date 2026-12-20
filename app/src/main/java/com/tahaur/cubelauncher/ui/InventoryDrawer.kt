package com.tahaur.cubelauncher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class AppInventoryEntry(
    val uniqueKey: String,
    val label: String,
    val packageName: String,
    val iconBitmap: ImageBitmap
)

data class WidgetInventoryEntry(
    val blockType: String,
    val label: String,
    val description: String,
    val spanX: Int,
    val spanY: Int,
    val spanZ: Int
)

val DEFAULT_WIDGET_BLOCKS = listOf(
    WidgetInventoryEntry("WIDGET_TORCH", "Battery / Torch", "Battery level & flashlight", 1, 1, 1),
    WidgetInventoryEntry("WIDGET_ANALOG_CLOCK", "Analog Clock", "Live moving hands", 1, 1, 1),
    WidgetInventoryEntry("WIDGET_DIGITAL_CLOCK", "Digital Clock", "Time & local date", 2, 1, 1),
    WidgetInventoryEntry("WIDGET_JUKEBOX", "Jukebox", "Music playback controls", 2, 1, 1),
    WidgetInventoryEntry("WIDGET_SEARCH", "Search Slab (3x1)", "Compact system search", 3, 1, 1),
    WidgetInventoryEntry("WIDGET_SEARCH_4", "Search Slab (4x1)", "Wide system search", 4, 1, 1),
    WidgetInventoryEntry("WIDGET_WEATHER", "Weather Board", "Live conditions & temp", 2, 2, 1)
)

/**
 * Searchable Minecraft-style container drawer with App Blocks (including one-tap launch
 * while searching) and Widget Blocks tabs.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InventoryDrawer(
    visible: Boolean,
    isBuildMode: Boolean,
    apps: List<AppInventoryEntry>,
    widgetThumbnails: Map<String, ImageBitmap>,
    selectedSlotIndex: Int,
    onAssignAppToHotbar: (AppInventoryEntry) -> Unit,
    onDropAppToBaseplate: (AppInventoryEntry) -> Unit,
    onLaunchApp: (AppInventoryEntry) -> Unit,
    onAssignWidgetToHotbar: (WidgetInventoryEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(visible) {
        if (!visible) {
            searchQuery = ""
            selectedTab = 0
            keyboardController?.hide()
        }
    }

    fun closeDrawer() {
        searchQuery = ""
        selectedTab = 0
        keyboardController?.hide()
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { closeDrawer() }
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.84f)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .background(Color(0xF21B1E26), RoundedCornerShape(10.dp))
                        .border(2.dp, Color(0xFF565E6E), RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(12.dp)
                ) {
                    // Drag-down handle & header
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var accumulatedDragY = 0f
                                var dismissed = false
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        accumulatedDragY = 0f
                                        dismissed = false
                                    },
                                    onDragEnd = {
                                        accumulatedDragY = 0f
                                        dismissed = false
                                    },
                                    onDragCancel = {
                                        accumulatedDragY = 0f
                                        dismissed = false
                                    }
                                ) { _, dragAmount ->
                                    accumulatedDragY += dragAmount
                                    if (!dismissed && accumulatedDragY > 36f) {
                                        dismissed = true
                                        closeDrawer()
                                    }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF6B7485))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Inventory  •  Slot ${selectedSlotIndex + 1}",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Close ✕",
                                color = Color(0xFFB0B8C8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF2B303C))
                                    .clickable { closeDrawer() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search box
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF11141A), RoundedCornerShape(6.dp))
                            .border(1.5.dp, Color(0xFF3E4554), RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search apps (tap to launch) or widgets...",
                                    color = Color(0xFF7B8494),
                                    fontSize = 13.sp
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                cursorBrush = SolidColor(Color(0xFF69F0AE)),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2B313E))
                                    .clickable { searchQuery = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✕",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Tabs: App Blocks | Widget Blocks
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InventoryTabButton(
                            title = "App Blocks (${apps.size})",
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        InventoryTabButton(
                            title = "Widget Blocks (${DEFAULT_WIDGET_BLOCKS.size})",
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val query = searchQuery.trim().lowercase()
                    val isSearching = query.isNotEmpty()
                    if (selectedTab == 0) {
                        val filteredApps = remember(apps, query) {
                            if (!isSearching) apps
                            else apps.filter {
                                it.label.lowercase().contains(query) ||
                                    it.packageName.lowercase().contains(query)
                            }
                        }
                        Text(
                            text = "Tap: Open app  •  Hold: Place on island  •  ＋: Pin to slot ${selectedSlotIndex + 1}",
                            color = Color(0xFF8C95A6),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        if (filteredApps.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isSearching) {
                                        "No apps matching \"${searchQuery.trim()}\""
                                    } else {
                                        "No installed apps found"
                                    },
                                    color = Color(0xFF8C95A6),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 82.dp),
                                contentPadding = PaddingValues(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredApps, key = { it.uniqueKey }) { app ->
                                    Box(
                                        modifier = Modifier
                                            .background(Color(0xFF242934), RoundedCornerShape(6.dp))
                                            .border(
                                                1.dp,
                                                Color(0xFF4C6B5A),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .combinedClickable(
                                                onClick = {
                                                    keyboardController?.hide()
                                                    onLaunchApp(app)
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    keyboardController?.hide()
                                                    onDropAppToBaseplate(app)
                                                }
                                            )
                                            .padding(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Image(
                                                bitmap = app.iconBitmap,
                                                contentDescription = app.label,
                                                modifier = Modifier.size(42.dp)
                                            )
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = app.label,
                                                color = Color(0xFFE6ECF5),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0xD912151B))
                                                .border(1.dp, Color(0x5569F0AE), RoundedCornerShape(5.dp))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    keyboardController?.hide()
                                                    onAssignAppToHotbar(app)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "＋",
                                                color = Color(0xFF69F0AE),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val filteredWidgets = remember(query) {
                            if (!isSearching) DEFAULT_WIDGET_BLOCKS
                            else DEFAULT_WIDGET_BLOCKS.filter {
                                it.label.lowercase().contains(query) ||
                                    it.description.lowercase().contains(query)
                            }
                        }
                        if (filteredWidgets.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No widgets matching \"${searchQuery.trim()}\"",
                                    color = Color(0xFF8C95A6),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 136.dp),
                                contentPadding = PaddingValues(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredWidgets, key = { it.blockType }) { widget ->
                                    val thumb = widgetThumbnails[widget.blockType]
                                    Column(
                                        modifier = Modifier
                                            .background(Color(0xFF242934), RoundedCornerShape(6.dp))
                                            .border(1.dp, Color(0xFF3C4352), RoundedCornerShape(6.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                keyboardController?.hide()
                                                onAssignWidgetToHotbar(widget)
                                            }
                                            .padding(8.dp)
                                    ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb,
                                            contentDescription = widget.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(64.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = widget.label,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${widget.spanX}×${widget.spanY}",
                                            color = Color(0xFF69F0AE),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = widget.description,
                                        color = Color(0xFFA0A9B8),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF2F3B4C) else Color(0xFF161920))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(0xFF69F0AE) else Color(0xFF3A4150),
                shape = RoundedCornerShape(6.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) Color.White else Color(0xFF9AA3B2),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
