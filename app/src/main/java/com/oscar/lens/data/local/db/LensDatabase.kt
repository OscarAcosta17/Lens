package com.oscar.lens.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        PageEntity::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class LensDatabase : RoomDatabase() {
    abstract fun lensDao(): LensDao

    companion object {
        private const val DB_NAME = "lens.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pages ADD COLUMN ocrText TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE pages ADD COLUMN ocrLinesJson TEXT DEFAULT NULL")
            }
        }

        fun create(context: Context): LensDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LensDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
