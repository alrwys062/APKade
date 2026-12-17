package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GameEntity::class,
        BuildRecordEntity::class,
        ControlProfileEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class ApkadeDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun buildRecordDao(): BuildRecordDao
    abstract fun controlProfileDao(): ControlProfileDao

    companion object {
        @Volatile
        private var instance: ApkadeDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN versionName TEXT NOT NULL DEFAULT '1.0'")
                db.execSQL("ALTER TABLE games ADD COLUMN versionCode INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE games ADD COLUMN extraFilesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE games ADD COLUMN inGameLanguage TEXT NOT NULL DEFAULT 'system'")
                db.execSQL("ALTER TABLE games ADD COLUMN targetAbis TEXT NOT NULL DEFAULT 'arm64-v8a'")
                db.execSQL("ALTER TABLE games ADD COLUMN universalApk INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): ApkadeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApkadeDatabase::class.java,
                    "apkade.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
        }
    }
}
