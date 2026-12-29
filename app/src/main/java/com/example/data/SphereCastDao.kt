package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SphereCastDao {

    // Camera profiles
    @Query("SELECT * FROM camera_profiles ORDER BY isDefault DESC, lastConnectedMs DESC, id ASC")
    fun observeCameras(): Flow<List<CameraProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCamera(camera: CameraProfileEntity): Long

    @Update
    suspend fun updateCamera(camera: CameraProfileEntity)

    @Query("UPDATE camera_profiles SET isDefault = 0")
    suspend fun clearDefaultCamera()

    @Query("UPDATE camera_profiles SET isDefault = 1, lastConnectedMs = :ts WHERE id = :id")
    suspend fun markCameraDefault(id: Long, ts: Long)

    @Query("DELETE FROM camera_profiles WHERE id = :id")
    suspend fun deleteCamera(id: Long)

    @Query("SELECT COUNT(*) FROM camera_profiles")
    suspend fun cameraCount(): Int

    // Stickers
    @Query("SELECT * FROM stickers ORDER BY isBuiltIn ASC, createdAtMs DESC")
    fun observeStickers(): Flow<List<StickerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSticker(sticker: StickerEntity): Long

    @Query("DELETE FROM stickers WHERE id = :id")
    suspend fun deleteSticker(id: Long)

    @Query("SELECT COUNT(*) FROM stickers")
    suspend fun stickerCount(): Int

    // Pinned 360 stickers
    @Query("SELECT * FROM pinned_stickers ORDER BY createdAtMs DESC")
    fun observePinnedStickers(): Flow<List<PinnedStickerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPinnedSticker(pinned: PinnedStickerEntity): Long

    @Query("UPDATE pinned_stickers SET reactionCount = reactionCount + 1 WHERE id = :id")
    suspend fun incrementStickerReaction(id: Long)

    @Query("DELETE FROM pinned_stickers WHERE id = :id")
    suspend fun deletePinnedSticker(id: Long)

    @Query("DELETE FROM pinned_stickers")
    suspend fun clearPinnedStickers()

    @Query("SELECT COUNT(*) FROM pinned_stickers")
    suspend fun pinnedStickerCount(): Int

    // Call history
    @Query("SELECT * FROM call_records ORDER BY timestampMs DESC")
    fun observeCallRecords(): Flow<List<CallRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallRecord(record: CallRecordEntity): Long

    @Query("DELETE FROM call_records WHERE id = :id")
    suspend fun deleteCallRecord(id: Long)

    @Query("SELECT COUNT(*) FROM call_records")
    suspend fun callRecordCount(): Int

    // Support ("Shout Me a Coffee") links
    @Query("SELECT * FROM support_links ORDER BY sortOrder ASC, id ASC")
    fun observeSupportLinks(): Flow<List<SupportLinkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupportLink(link: SupportLinkEntity): Long

    @Update
    suspend fun updateSupportLink(link: SupportLinkEntity)

    @Query("DELETE FROM support_links WHERE id = :id")
    suspend fun deleteSupportLink(id: Long)

    @Query("SELECT COUNT(*) FROM support_links")
    suspend fun supportLinkCount(): Int
}
