package com.medswipe.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.medswipe.app.data.bank.ImportResult
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.QuestionBankImporter
import com.medswipe.app.data.content.ContentRules
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.db.MediaRole
import com.medswipe.app.data.db.MedSwipeDatabase
import com.medswipe.app.data.repo.QuizRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Room v1 -> v2 migration, back-navigation answer persistence, and audited media phases. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MigrationAndNavigationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun open(name: String) = Room.databaseBuilder(context, MedSwipeDatabase::class.java, name)
        .addMigrations(*MedSwipeDatabase.ALL_MIGRATIONS)
        .allowMainThreadQueries()
        .build()

    private suspend fun importInto(db: MedSwipeDatabase) {
        val r = QuestionBankImporter(db, TestData.source).importIfNeeded()
        if (r is ImportResult.Failure) fail(r.errors.joinToString("\n"))
    }

    /**
     * Builds a genuine schema-v1 file (the v2 DDL minus the five v2 columns, user_version = 1, with real
     * sessions/attempts), then opens it with the production migrations. Room's own schema validation
     * runs on open, so a wrong migration fails here. History must survive unchanged.
     */
    @Test fun migration1to2PreservesSessionsAttemptsAndProgress() = runBlocking<Unit> {
        val name = "medswipe-migration-${System.nanoTime()}.db"
        try {
            // 1. Create data with the current schema, then downgrade the file to the v1 layout.
            var db = open(name)
            importInto(db)
            val repo = QuizRepository(db, random = Random(3))
            val sessionId = repo.startNormalSession("CARDIO")
            val order = repo.sessionOrder(sessionId)
            val first = db.questionDao().byId(order[0])!!
            repo.submitAnswer(sessionId, first.id, first.correctOption!!, 800)
            val second = db.questionDao().byId(order[1])!!
            repo.submitAnswer(sessionId, second.id, OPTION_KEYS.first { it != second.correctOption }, 900)
            val progressBefore = repo.observeCategoryOptions().first().first { it.code == "CARDIO" }.answeredCount
            assertEquals(2, progressBefore)
            db.close()

            downgradeToV1(context.getDatabasePath(name).path)

            // 2. Re-open through the real migration path.
            db = open(name)
            val migratedRepo = QuizRepository(db)
            assertEquals(2, db.attemptDao().countAll())
            assertEquals(order, migratedRepo.sessionOrder(sessionId))
            val items = migratedRepo.sessionQuestions(sessionId)
            assertEquals(AnswerStatus.CORRECT, items[0].latestStatus)
            assertEquals(AnswerStatus.WRONG, items[1].latestStatus)
            // Migrated rows get safe defaults until the importer refreshes them.
            assertTrue(db.questionDao().mediaFor("IPD-000223").all { it.role == MediaRole.UNCLASSIFIED })
            assertEquals("[]", db.questionDao().byId(first.id)!!.highlightTermsJson)

            // 3. The re-import (bank hash now includes media_roles.json) restores roles, keeps history.
            importInto(db)
            assertEquals(2, db.attemptDao().countAll())
            assertEquals(MediaRole.QUESTION_STIMULUS, db.questionDao().mediaFor("IPD-000223").single().role)
            assertEquals(progressBefore, migratedRepo.observeCategoryOptions().first().first { it.code == "CARDIO" }.answeredCount)
            db.close()
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun downgradeToV1(path: String) {
        val v2Columns = mapOf(
            "questions" to listOf("highlightTermsJson", "contentBlocksJson", "clinicalDataJson"),
            "question_media" to listOf("role", "displayPhase"),
        )
        val raw = SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            raw.beginTransaction()
            v2Columns.forEach { (table, drop) ->
                val ddl = raw.rawQuery("SELECT sql FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
                    .use { c -> c.moveToFirst(); c.getString(0) }
                val indices = raw.rawQuery(
                    "SELECT sql FROM sqlite_master WHERE type='index' AND tbl_name=? AND sql IS NOT NULL", arrayOf(table),
                ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
                var v1 = ddl
                drop.forEach { col -> v1 = v1.replace(Regex(",\\s*`$col`\\s+[A-Z]+(\\s+NOT NULL)?(\\s+DEFAULT\\s+'[^']*')?"), "") }
                drop.forEach { col -> check(!v1.contains("`$col`")) { "column $col not stripped from $v1" } }
                v1 = v1.replaceFirst("`$table`", "`${table}_v1`")
                raw.execSQL(v1)
                val keep = raw.rawQuery("PRAGMA table_info(`${table}_v1`)", null)
                    .use { c -> buildList { while (c.moveToNext()) add("`" + c.getString(1) + "`") } }.joinToString(",")
                raw.execSQL("INSERT INTO `${table}_v1` ($keep) SELECT $keep FROM `$table`")
                raw.execSQL("DROP TABLE `$table`")
                raw.execSQL("ALTER TABLE `${table}_v1` RENAME TO `$table`")
                indices.forEach { raw.execSQL(it) }
            }
            raw.execSQL("DROP TABLE IF EXISTS room_master_table")
            // A v1 install stored a hash of the two bank files only, so v2 always re-imports once.
            raw.execSQL("UPDATE import_meta SET value = 'v1-bank-hash' WHERE `key` = '${QuestionBankImporter.META_HASH}'")
            raw.setTransactionSuccessful()
        } finally {
            raw.endTransaction()
        }
        raw.version = 1
        raw.close()
    }

    /** Going back (top-bar arrow) or jumping via the map only moves the cursor; it never re-answers. */
    @Test fun previousNavigationKeepsAnswerAndCreatesNoExtraAttempt() = runBlocking<Unit> {
        val db = Room.inMemoryDatabaseBuilder(context, MedSwipeDatabase::class.java).allowMainThreadQueries().build()
        try {
            importInto(db)
            val repo = QuizRepository(db, random = Random(11))
            val sessionId = repo.startNormalSession(null)
            val order = repo.sessionOrder(sessionId)
            val q0 = db.questionDao().byId(order[0])!!
            val chosen = OPTION_KEYS.first { it != q0.correctOption }
            repo.submitAnswer(sessionId, q0.id, chosen, 1200)
            assertEquals(1, db.attemptDao().countAll())

            // Lanjut -> position 1, then previous -> position 0, then map jump -> 5 -> back to 0.
            listOf(1, 0, 5, 0).forEach { repo.setPosition(sessionId, it) }
            assertEquals(0, repo.session(sessionId)!!.currentPosition)

            val item = repo.sessionQuestions(sessionId).first { it.questionId == q0.id }
            assertEquals(AnswerStatus.WRONG, item.latestStatus)
            assertEquals(chosen, item.latestSelectedOption)
            assertEquals(order, repo.sessionOrder(sessionId))
            assertEquals(order, repo.sessionQuestions(sessionId).map { it.questionId })

            // The one-answer lock still holds after navigating back.
            val second = runCatching { repo.submitAnswer(sessionId, q0.id, q0.correctOption!!, 10) }
            assertTrue(second.isFailure)
            assertEquals(1, db.attemptDao().countAll())
        } finally {
            db.close()
        }
    }

    @Test fun importedMediaPhasesFollowAuditedManifestExactly() = runBlocking<Unit> {
        val db = Room.inMemoryDatabaseBuilder(context, MedSwipeDatabase::class.java).allowMainThreadQueries().build()
        try {
            importInto(db)
            val dao = db.questionDao()
            val before = listOf("IPD-000223", "IPD-000353", "IPD-000421", "IPD-000492", "IPD-000717", "IPD-000776", "IPD-000788",
                "IPD-000561") // added 2026-11-29: Gottron's papules stimulus
            val after = listOf("IPD-000292", "IPD-000331", "IPD-000372", "IPD-000468", "IPD-000471", "IPD-000476", "IPD-000527",
                "IPD-000414", "IPD-000472") // added 2026-11-29: hypertension chart, GerdQ form
            before.forEach { id ->
                val m = dao.mediaFor(id)
                assertTrue(id, m.isNotEmpty() && m.all { it.displayPhase == MediaDisplayPhase.BEFORE_ANSWER })
                assertTrue(id, ContentRules.visibleMedia(m, MediaDisplayPhase.AFTER_ANSWER).isEmpty())
            }
            after.forEach { id ->
                val m = dao.mediaFor(id)
                assertTrue(id, m.isNotEmpty() && m.all { it.displayPhase == MediaDisplayPhase.AFTER_ANSWER })
                // An explanation image must never be visible before the answer is submitted.
                assertTrue(id, ContentRules.visibleMedia(m, MediaDisplayPhase.BEFORE_ANSWER).isEmpty())
            }
            assertEquals(3, dao.mediaFor("IPD-000492").size)

            // Suspected mismatch: hidden in every phase and the question is not playable.
            val suspect = dao.mediaFor("IPD-000536")
            assertTrue(suspect.all { it.role == MediaRole.UNCLASSIFIED })
            assertTrue(ContentRules.visibleMedia(suspect, MediaDisplayPhase.BEFORE_ANSWER).isEmpty())
            assertTrue(ContentRules.visibleMedia(suspect, MediaDisplayPhase.AFTER_ANSWER).isEmpty())
            assertFalse(dao.byId("IPD-000536")!!.isPlayable)

            // Every playable question's required media has a consistent audited role.
            val playableIds = QuizRepository(db).let { r -> r.sessionOrder(r.startNormalSession(null)) }
            playableIds.forEach { id ->
                dao.mediaFor(id).filter { it.required }.forEach {
                    assertTrue("$id ${it.mediaRef}", ContentRules.isConsistent(it.role, it.displayPhase))
                }
            }
        } finally {
            db.close()
        }
    }
}
