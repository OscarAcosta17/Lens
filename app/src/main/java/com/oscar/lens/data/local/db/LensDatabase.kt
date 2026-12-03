package com.oscar.lens.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        PageEntity::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class LensDatabase : RoomDatabase() {
    abstract fun lensDao(): LensDao

    companion object {
        private const val DB_NAME = "lens.db"

        fun create(context: Context): LensDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LensDatabase::class.java,
                DB_NAME,
            ).build()
        }
    }
}
