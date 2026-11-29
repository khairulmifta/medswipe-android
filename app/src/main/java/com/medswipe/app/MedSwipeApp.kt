package com.medswipe.app

import android.app.Application
import com.medswipe.app.data.bank.AssetBankSource
import com.medswipe.app.data.bank.ImportResult
import com.medswipe.app.data.bank.QuestionBankImporter
import com.medswipe.app.data.db.MedSwipeDatabase
import com.medswipe.app.data.prefs.SettingsRepository
import com.medswipe.app.data.repo.QuizRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

class AppContainer(app: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: MedSwipeDatabase by lazy { MedSwipeDatabase.create(app) }
    val repository: QuizRepository by lazy { QuizRepository(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    private val importer by lazy { QuestionBankImporter(database, AssetBankSource(app.assets)) }

    /** Started once per process; every screen awaits the same result. */
    val importResult: Deferred<ImportResult> by lazy {
        appScope.async {
            runCatching { importer.importIfNeeded() }
                .getOrElse { ImportResult.Failure(listOf("Impor bank soal gagal: ${it.message}")) }
        }
    }
}

class MedSwipeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
