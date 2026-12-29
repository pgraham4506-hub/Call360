package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CameraProfileEntity::class,
        StickerEntity::class,
        PinnedStickerEntity::class,
        CallRecordEntity::class,
        SupportLinkEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SphereCastDatabase : RoomDatabase() {
    abstract fun dao(): SphereCastDao

    companion object {
        @Volatile
        private var instance: SphereCastDatabase? = null

        fun getInstance(context: Context): SphereCastDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SphereCastDatabase::class.java,
                    "spherecast.db",
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
    }
}
