package com.tahaur.cubelauncher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.tahaur.cubelauncher.data.AppRepository

@Database(
    entities = [WorldBlockEntity::class],
    version = 3,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {

    abstract fun worldBlockDao(): WorldBlockDao

    suspend fun seedInitialBlocksIfEmpty(appRepository: AppRepository) {
        val dao = worldBlockDao()
        if (dao.getBlockCount() > 0) return

        val starterCandidates = listOf(
            -2 to listOf("com.samsung.android.dialer", "com.google.android.dialer", "com.android.dialer"),
            -1 to listOf("com.android.chrome"),
            1 to listOf(
                "com.sec.android.app.camera",
                "com.google.android.GoogleCamera",
                "com.android.camera2",
                "com.android.camera"
            ),
            2 to listOf("com.android.settings")
        )

        val initialBlocks = starterCandidates.mapNotNull { (x, candidates) ->
            val pkg = appRepository.findFirstInstalled(candidates) ?: return@mapNotNull null
            WorldBlockEntity(
                pageIndex = 0,
                x = x,
                y = 0,
                z = 0,
                spanX = 1,
                spanY = 1,
                spanZ = 1,
                blockType = "APP",
                packageName = pkg
            )
        }
        if (initialBlocks.isNotEmpty()) {
            dao.insertAll(initialBlocks)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: LauncherDatabase? = null

        fun getInstance(context: Context): LauncherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "voxel_launcher.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
