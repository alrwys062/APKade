package com.example

import android.app.Application
import com.example.data.apk.AndroidKeyStoreSigningKeyProvider
import com.example.data.apk.ApkBuilderService
import com.example.data.apk.ApkInstaller
import com.example.data.apk.CoreCatalog
import com.example.data.local.ApkadeDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.ApkadeRepository

class ApkadeApplication : Application() {
    lateinit var database: ApkadeDatabase
        private set
    lateinit var repository: ApkadeRepository
        private set
    lateinit var preferences: PreferencesRepository
        private set
    lateinit var coreCatalog: CoreCatalog
        private set
    lateinit var keyProvider: AndroidKeyStoreSigningKeyProvider
        private set
    lateinit var apkBuilder: ApkBuilderService
        private set
    lateinit var apkInstaller: ApkInstaller
        private set

    override fun onCreate() {
        super.onCreate()
        database = ApkadeDatabase.getInstance(this)
        repository = ApkadeRepository(
            context = this,
            gameDao = database.gameDao(),
            buildRecordDao = database.buildRecordDao(),
            controlProfileDao = database.controlProfileDao(),
        )
        preferences = PreferencesRepository(this)
        coreCatalog = CoreCatalog(this)
        keyProvider = AndroidKeyStoreSigningKeyProvider()
        apkBuilder = ApkBuilderService(this, coreCatalog, keyProvider)
        apkInstaller = ApkInstaller(this)
    }
}
