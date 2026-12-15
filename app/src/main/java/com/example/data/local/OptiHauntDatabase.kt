package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionSnapshotEntity::class,
        ImageCacheEntity::class,
        DeepArchiveEntity::class,
        SavedFolderEntity::class,
        SavedItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OptiHauntDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionSnapshotDao
    abstract fun cacheDao(): ImageCacheDao
    abstract fun deepArchiveDao(): DeepArchiveDao
    abstract fun savedGalleryDao(): SavedGalleryDao

    companion object {
        @Volatile
        private var INSTANCE: OptiHauntDatabase? = null

        fun getInstance(context: Context): OptiHauntDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OptiHauntDatabase::class.java,
                    "optihaunt_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
