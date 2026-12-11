package com.tahaur.cubelauncher.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persisted voxel block or multi-ratio widget placed on an island page.
 */
@Entity(
    tableName = "world_blocks",
    indices = [
        Index(value = ["pageIndex", "x", "y", "z"], unique = true, name = "index_grid_page_xyz")
    ]
)
data class WorldBlockEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val pageIndex: Int = 0,
    val x: Int,
    val y: Int,
    val z: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val spanZ: Int = 1,
    val blockType: String,
    val packageName: String? = null,
    val faceTheme: String = "DEFAULT"
)
