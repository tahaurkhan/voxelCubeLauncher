package com.tahaur.cubelauncher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorldBlockDao {

    @Query("SELECT * FROM world_blocks ORDER BY pageIndex ASC, y ASC, z DESC, x ASC")
    fun observeAllBlocks(): Flow<List<WorldBlockEntity>>

    @Query("SELECT * FROM world_blocks ORDER BY pageIndex ASC, y ASC, z DESC, x ASC")
    suspend fun getAllBlocks(): List<WorldBlockEntity>

    @Query("SELECT COUNT(*) FROM world_blocks")
    suspend fun getBlockCount(): Int

    @Query("SELECT COUNT(*) FROM world_blocks WHERE pageIndex = :pageIndex")
    suspend fun getBlockCountOnPage(pageIndex: Int): Int

    @Query("SELECT * FROM world_blocks WHERE packageName = :packageName LIMIT 1")
    suspend fun getBlockByPackage(packageName: String): WorldBlockEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBlock(block: WorldBlockEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(blocks: List<WorldBlockEntity>)

    @Query("UPDATE world_blocks SET pageIndex = :pageIndex, x = :x, y = :y, z = :z WHERE id = :id")
    suspend fun updateBlockPosition(id: Long, pageIndex: Int, x: Int, y: Int, z: Int)

    @Query("UPDATE world_blocks SET pageIndex = pageIndex - 1 WHERE pageIndex > :deletedPage")
    suspend fun shiftPagesDownAfter(deletedPage: Int)

    @Query("DELETE FROM world_blocks WHERE id = :id")
    suspend fun deleteBlockById(id: Long)

    @Query("DELETE FROM world_blocks WHERE packageName = :packageName")
    suspend fun deleteByPackageName(packageName: String)

    @Query("DELETE FROM world_blocks WHERE x < :minX OR (x + spanX - 1) > :maxX")
    suspend fun deleteBlocksOutsideX(minX: Int, maxX: Int)

    @Query("DELETE FROM world_blocks")
    suspend fun deleteAllBlocks()
}
