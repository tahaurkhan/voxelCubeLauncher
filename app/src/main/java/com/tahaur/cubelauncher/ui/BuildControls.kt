package com.tahaur.cubelauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
 * Minimal top-right Settings gear, Camera Mode switch, and Pickaxe/Hammer Build Mode toggle.
 */
@Composable
fun BuildControls(
    isBuildMode: Boolean,
    cameraMode: CameraController.Mode,
    onOpenSettings: () -> Unit,
    onToggleBuildMode: () -> Unit,
    onToggleCameraMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOrbit = cameraMode == CameraController.Mode.ORBIT_DIORAMA

    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 10.dp, end = 12.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC181B22))
                    .border(1.5.dp, Color(0xFF4B5362), RoundedCornerShape(8.dp))
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "⚙", color = Color.White, fontSize = 13.sp)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isOrbit) Color(0xE61565C0) else Color(0xCC181B22))
                    .border(
                        width = 1.5.dp,
                        color = if (isOrbit) Color(0xFF82B1FF) else Color(0xFF4B5362),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onToggleCameraMode() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = if (isOrbit) "👁" else "🌐", fontSize = 13.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isOrbit) "1D Track" else "Orbit",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isBuildMode) Color(0xE61B5E20) else Color(0xCC181B22))
                    .border(
                        width = 1.5.dp,
                        color = if (isBuildMode) Color(0xFF69F0AE) else Color(0xFF4B5362),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onToggleBuildMode() }
                    .padding(horizontal = 11.dp, vertical = 8.dp),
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
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isBuildMode) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xBF12151B))
                    .border(1.dp, Color(0xFF3B4352), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Tap face: Place  •  Hold+drag: Move  •  2xTap: Break",
                    color = Color(0xFFD8E0EC),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
