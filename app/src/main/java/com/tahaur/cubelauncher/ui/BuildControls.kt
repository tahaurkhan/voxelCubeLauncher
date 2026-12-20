package com.tahaur.cubelauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaur.cubelauncher.camera.CameraController

/**
 * Minimal top-right translucent dark glass pills for Settings, Orbit, and Build Mode,
 * plus Build Mode island +/- controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildControls(
    isBuildMode: Boolean,
    cameraMode: CameraController.Mode,
    baseplateWidth: Int,
    onOpenSettings: () -> Unit,
    onToggleBuildMode: () -> Unit,
    onToggleCameraMode: () -> Unit,
    onAdjustIslandWidth: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOrbit = cameraMode == CameraController.Mode.ORBIT_DIORAMA
    val glassBg = Color(0x8C12161F)
    val glassBorder = Color(0x3DFFFFFF)

    Column(
        modifier = modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(start = 12.dp, top = 10.dp, end = 12.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(glassBg)
                    .border(1.dp, glassBorder, CircleShape)
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "⚙", color = Color(0xFFF0F4FA), fontSize = 13.sp)
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isOrbit) Color(0xB31565C0) else glassBg)
                    .border(
                        width = 1.dp,
                        color = if (isOrbit) Color(0xAA82B1FF) else glassBorder,
                        shape = CircleShape
                    )
                    .clickable { onToggleCameraMode() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = if (isOrbit) "👁" else "🌐", fontSize = 13.sp)
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isOrbit) "1D Track" else "Orbit",
                    color = Color(0xFFF0F4FA),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isBuildMode) Color(0xB31B5E20) else glassBg)
                    .border(
                        width = 1.dp,
                        color = if (isBuildMode) Color(0xAA69F0AE) else glassBorder,
                        shape = CircleShape
                    )
                    .clickable { onToggleBuildMode() }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBuildMode) "✓" else "⚒",
                    color = if (isBuildMode) Color(0xFF69F0AE) else Color(0xFFFFD54F),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isBuildMode) "Done" else "Build",
                    color = Color(0xFFF0F4FA),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isBuildMode) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(glassBg)
                        .border(1.dp, glassBorder, CircleShape)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "−",
                        color = if (baseplateWidth > 15) Color.White else Color(0xFF687080),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = baseplateWidth > 15) { onAdjustIslandWidth(-1) }
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                    Text(
                        text = "Island $baseplateWidth",
                        color = Color(0xFFD8E0EC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "+",
                        color = if (baseplateWidth < 20) Color(0xFF69F0AE) else Color(0xFF687080),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = baseplateWidth < 20) { onAdjustIslandWidth(1) }
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(glassBg)
                        .border(1.dp, glassBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Tap: Place  •  Hold: Move  •  2xTap: Break",
                        color = Color(0xFFD8E0EC),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
