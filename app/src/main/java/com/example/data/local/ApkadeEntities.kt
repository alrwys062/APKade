package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey val id: String,
    val title: String,
    val packageId: String,
    val systemId: String,
    val sourceFileName: String,
    val effectiveRomName: String,
    val zipEntryName: String?,
    val localRomPath: String,
    val romSizeBytes: Long,
    val sha256Prefix: String,
    val detectionMethod: String,
    val detectionConfidence: Int,
    val customIconPath: String?,
    val graphicsJson: String,
    val keyAlias: String,
    val keyFingerprint: String?,
    val lastApkPath: String?,
    val lastApkSizeBytes: Long?,
    val lastBuiltAtMillis: Long?,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val versionName: String = "1.0",
    val versionCode: Int = 1,
    val extraFilesJson: String = "[]",
    val inGameLanguage: String = "system",
    val targetAbis: String = "arm64-v8a",
    val universalApk: Boolean = false,
)

@Entity(tableName = "build_records")
data class BuildRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    val gameTitle: String,
    val packageId: String,
    val systemId: String,
    val coreName: String,
    val success: Boolean,
    val apkPath: String?,
    val apkSizeBytes: Long?,
    val keyAlias: String,
    val keyFingerprint: String?,
    val message: String?,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "control_profiles")
data class ControlProfileEntity(
    /** Either "system:<systemId>" or "game:<gameId>". */
    @PrimaryKey val profileKey: String,
    val systemId: String,
    val layoutJson: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)
