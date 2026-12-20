package com.tahaur.cubelauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class HotbarSlotItem(
    val id: String,
    val label: String,
    val blockType: String,
    val packageName: String? = null,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val spanZ: Int = 1,
    val iconBitmap: ImageBitmap? = null
)

/**
 * Minecraft-style 6-slot bottom hotbar with a swipe-up handle to open the Inventory drawer.
 */
@Composable
fun HotbarOverlay(
    slots: List<HotbarSlotItem?>,
    selectedSlotIndex: Int,
    onSlotSelected: (Int) -> Unit,
    onSwipeUpInventory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .pointerInput(Unit) {
                var accumulatedDragY = 0f
                var triggered = false
                detectVerticalDragGestures(
                    onDragStart = {
                        accumulatedDragY = 0f
                        triggered = false
                    },
                    onDragEnd = {
                        accumulatedDragY = 0f
                        triggered = false
                    },
                    onDragCancel = {
                        accumulatedDragY = 0f
                        triggered = false
                    }
                ) { _, dragAmount ->
                    accumulatedDragY += dragAmount
                    if (!triggered && accumulatedDragY < -36f) {
                        triggered = true
                        onSwipeUpInventory()
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle swipe-up pill to open Inventory
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xB8181B22))
                .border(1.dp, Color(0xFF4B5362), RoundedCornerShape(10.dp))
                .clickable { onSwipeUpInventory() }
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Text(
                text = "▲ Inventory",
                color = Color(0xFFE0E6F0),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 6-slot hotbar container
        Row(
            modifier = Modifier
                .background(Color(0xD9161920), RoundedCornerShape(6.dp))
                .border(2.dp, Color(0xFF4B5362), RoundedCornerShape(6.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until 6) {
                val item = slots.getOrNull(index)
                val isSelected = index == selectedSlotIndex
                val borderColor = if (isSelected) Color(0xFF69F0AE) else Color(0xFF333945)
                val borderWidth = if (isSelected) 2.5.dp else 1.dp

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (isSelected) Color(0xFF28303D) else Color(0xFF1E232C),
                            RoundedCornerShape(6.dp)
                        )
                        .border(borderWidth, borderColor, RoundedCornerShape(6.dp))
                        .clickable { onSlotSelected(index) }
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (item != null) {
                        if (item.blockType == "APP" && item.iconBitmap != null) {
                            Image(
                                bitmap = item.iconBitmap,
                                contentDescription = item.label,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (item.blockType != "APP") {
                            WidgetHotbarBadge(item = item)
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${item.spanX}x${item.spanY}",
                                    color = Color(0xFF69F0AE),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.label,
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(10.dp)
                                .background(Color(0x22FFFFFF), RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetHotbarBadge(item: HotbarSlotItem) {
    val (glyph, bgColor, accentColor) = when (item.blockType) {
        "WIDGET_SEARCH", "WIDGET_SEARCH_4" -> Triple("🔍", Color(0xFF222A42), Color(0xFF82B1FF))
        "WIDGET_DIGITAL_CLOCK" -> Triple("🕒", Color(0xFF17283D), Color(0xFF42A5F5))
        "WIDGET_ANALOG_CLOCK" -> Triple("🕰", Color(0xFF2A2420), Color(0xFFD7CCC8))
        "WIDGET_JUKEBOX" -> Triple("🎵", Color(0xFF332118), Color(0xFFFFD54F))
        "WIDGET_WEATHER" -> Triple("☀", Color(0xFF142E33), Color(0xFF80CBC4))
        "WIDGET_TORCH" -> Triple("🔦", Color(0xFF2E2616), Color(0xFFFFCA28))
        else -> Triple("⬛", Color(0xFF242934), Color(0xFF69F0AE))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(5.dp))
            .background(bgColor)
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Text(
            text = "${item.spanX}×${item.spanY}",
            color = accentColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 1.dp)
        )
    }
}
