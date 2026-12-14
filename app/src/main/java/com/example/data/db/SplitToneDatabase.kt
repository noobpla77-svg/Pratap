package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class SplitToneConverters {
    @TypeConverter
    fun fromStemType(value: StemType): String = value.name

    @TypeConverter
    fun toStemType(value: String): StemType = runCatching { StemType.valueOf(value) }.getOrDefault(StemType.OTHER)
}

@Database(
    entities = [
        SongEntity::class,
        StemEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(SplitToneConverters::class)
abstract class SplitToneDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun stemDao(): StemDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: SplitToneDatabase? = null

        fun getInstance(context: Context): SplitToneDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SplitToneDatabase::class.java,
                    "splittone.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
