package com.medswipe.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.medswipe.app.data.bank.AssetBankSource
import com.medswipe.app.data.bank.ImportResult
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.QuestionBankImporter
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.MedSwipeDatabase
import com.medswipe.app.data.db.SessionStatus
import com.medswipe.app.data.repo.NotGradableException
import com.medswipe.app.data.repo.QuizRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Room import, staging isolation and offline quiz behaviour (Robolectric, in-memory DB). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DatabaseImportAndQuizTest {
    private lateinit var db: MedSwipeDatabase
    private lateinit var repo: QuizRepository
    private lateinit var importer: QuestionBankImporter

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MedSwipeDatabase::class.java).allowMainThreadQueries().build()
        repo = QuizRepository(db, random = Random(42))
        importer = QuestionBankImporter(db, TestData.source)
    }

    @After fun tearDown() = db.close()

    private fun importOk(force: Boolean = false): ImportResult.Success = runBlocking {
        val r = importer.importIfNeeded(force)
        if (r is ImportResult.Failure) fail("Import failed:\n" + r.errors.joinToString("\n"))
        r as ImportResult.Success
    }

    @Test fun importCountsAndIdempotency() = runBlocking<Unit> {
        val first = importOk()
        // 422 VERIFIED (344 + 78 promoted), minus IPD-000536 whose required image is unclassified.
        assertEquals(421, first.verifiedPlayable)
        // 223 staging records in the file; 78 were promoted to VERIFIED, so 145 stay staging.
        assertEquals(145, first.staging)
        assertFalse(first.skipped)

        val second = importOk()
        assertTrue(second.skipped)
        val forced = importOk(force = true)
        assertFalse(forced.skipped)
        assertEquals(422 + 145, db.questionDao().countAll())
        assertEquals(421, db.questionDao().countPlayable())
        assertEquals(145, db.questionDao().countStaging())
        // A promoted record is stored once, as the graded VERIFIED copy (never overwritten by staging).
        val promoted = db.questionDao().byId("IPD-000005")!!
        assertTrue(promoted.isPlayable)
        assertFalse(promoted.stagingOnly)
        assertEquals("A", promoted.correctOption)
        // IPD-000536 references an image whose content does not match its filename;
        // it stays in the master bank but remains unavailable until its media role is audited.
        assertFalse(db.questionDao().byId("IPD-000536")!!.isPlayable)
        assertTrue(db.questionDao().byId("IPD-000492")!!.isPlayable)
    }

    @Test fun stagingStoredWithoutKeys() = runBlocking<Unit> {
        importOk()
        val staging = db.questionDao().allStaging()
        assertEquals(145, staging.size)
        val verifiedIds = TestData.verified.questions.map { it.id }.toSet()
        assertTrue(staging.none { it.id in verifiedIds })
        staging.forEach { q ->
            assertNull(q.correctOption)
            assertNull(q.explanation)
            OPTION_KEYS.forEach { assertNull(q.optionExplanation(it)) }
            assertFalse(q.isPlayable)
            assertTrue(q.stagingOnly)
        }
        val preview = repo.previewStagingQuestions()
        assertTrue(preview.none { it.verificationStatus == "UNREADABLE" })
        assertTrue(preview.size < staging.size)
    }

    @Test fun normalSessionContainsOnlyVerified() = runBlocking<Unit> {
        importOk()
        val sessionId = repo.startNormalSession(null)
        val order = repo.sessionOrder(sessionId)
        assertEquals(421, order.size)
        val stagingIds = db.questionDao().allStaging().map { it.id }.toSet()
        assertTrue(order.none { it in stagingIds })

        val catSession = repo.startNormalSession("ENDO")
        val catIds = repo.sessionOrder(catSession)
        assertTrue(catIds.isNotEmpty())
        catIds.forEach { assertEquals("ENDO", db.questionDao().byId(it)!!.categoryId) }
    }

    @Test fun stagingCannotBeGradedOrCounted() = runBlocking<Unit> {
        importOk()
        val sessionId = repo.startNormalSession(null)
        val stagingId = db.questionDao().allStaging().first().id
        try {
            repo.submitAnswer(sessionId, stagingId, "A", 100)
            fail("Staging question must not be gradable")
        } catch (expected: NotGradableException) {
        }
        assertEquals(0, db.attemptDao().countAll())
        assertEquals(0, repo.observeStats().first().answered)
        assertNull(repo.previewQuestion(db.questionDao().allStaging().first { !it.previewVisible }.id))
    }

    @Test fun answerFlowLockResumeRestartAndReview() = runBlocking<Unit> {
        importOk()
        val sessionId = repo.startNormalSession(null)
        val order = repo.sessionOrder(sessionId)

        // Answer first question wrong, second correct.
        val q1 = db.questionDao().byId(order[0])!!
        val wrongOpt = OPTION_KEYS.first { it != q1.correctOption }
        assertFalse(repo.submitAnswer(sessionId, q1.id, wrongOpt, 1000).isCorrect)
        val q2 = db.questionDao().byId(order[1])!!
        assertTrue(repo.submitAnswer(sessionId, q2.id, q2.correctOption!!, 1000).isCorrect)
        repo.setPosition(sessionId, 2)

        // Locked: a second answer for the same session question is rejected.
        try {
            repo.submitAnswer(sessionId, q1.id, q1.correctOption!!, 10)
            fail("Answer must be locked")
        } catch (expected: IllegalStateException) {
        }
        assertEquals(2, db.attemptDao().countAll())

        // Resume (e.g. after force close): same order and position, no re-shuffle.
        val resumed = repo.activeSession(null)!!
        assertEquals(sessionId, resumed.id)
        assertEquals(2, resumed.currentPosition)
        assertEquals(order, repo.sessionOrder(sessionId))
        val sq = repo.sessionQuestions(sessionId)
        assertEquals(AnswerStatus.WRONG, sq[0].latestStatus)
        assertEquals(AnswerStatus.CORRECT, sq[1].latestStatus)

        val stats = repo.observeStats().first()
        assertEquals(2, stats.answered)
        assertEquals(1, stats.correct)

        // Review wrong: only the wrong question; history is kept.
        val review = repo.startReviewFromSession(sessionId)
        assertEquals(listOf(q1.id), repo.sessionOrder(review))
        assertTrue(repo.submitAnswer(review, q1.id, q1.correctOption!!, 500).isCorrect)
        assertEquals(3, db.attemptDao().countAll())
        assertEquals(AnswerStatus.WRONG, repo.sessionQuestions(sessionId)[0].latestStatus)

        // Restart: new session, old one closed, attempts retained.
        val restarted = repo.startNormalSession(null)
        assertNotEquals(sessionId, restarted)
        assertEquals(SessionStatus.ABANDONED, repo.session(sessionId)!!.status)
        assertEquals(3, db.attemptDao().countAll())

        // Re-import keeps progress.
        importOk(force = true)
        assertEquals(3, db.attemptDao().countAll())
        assertEquals(restarted, repo.activeSession(null)!!.id)
    }

    @Test fun categoryProgressCountsUniqueNormalAnswersAndSurvivesDatabaseReopen() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "medswipe-progress-${System.nanoTime()}.db"
        var persistentDb = Room.databaseBuilder(context, MedSwipeDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()

        try {
            val persistentImporter = QuestionBankImporter(persistentDb, TestData.source)
            val importResult = persistentImporter.importIfNeeded()
            assertTrue(importResult.toString(), importResult is ImportResult.Success)

            val persistentRepo = QuizRepository(persistentDb, random = Random(7))
            val sessionId = persistentRepo.startNormalSession("CARDIO")
            val firstId = persistentRepo.sessionOrder(sessionId).first()
            val firstQuestion = persistentDb.questionDao().byId(firstId)!!
            val wrongOption = OPTION_KEYS.first { it != firstQuestion.correctOption }
            persistentRepo.submitAnswer(sessionId, firstId, wrongOption, 1000)

            val afterNormalAnswer = persistentRepo.observeCategoryOptions().first()
                .first { it.code == "CARDIO" }
            assertEquals(1, afterNormalAnswer.answeredCount)
            assertTrue(afterNormalAnswer.questionCount > 1)

            // Answering the same item again in a REVIEW_WRONG session must not add progress.
            val reviewId = persistentRepo.startReviewFromSession(sessionId)
            persistentRepo.submitAnswer(reviewId, firstId, firstQuestion.correctOption!!, 500)
            val afterReview = persistentRepo.observeCategoryOptions().first()
                .first { it.code == "CARDIO" }
            assertEquals(1, afterReview.answeredCount)

            persistentDb.close()
            persistentDb = Room.databaseBuilder(context, MedSwipeDatabase::class.java, databaseName)
                .allowMainThreadQueries()
                .build()

            val reopenedRepo = QuizRepository(persistentDb)
            val afterReopen = reopenedRepo.observeCategoryOptions().first()
                .first { it.code == "CARDIO" }
            assertEquals(1, afterReopen.answeredCount)
            assertEquals(afterNormalAnswer.questionCount, afterReopen.questionCount)
        } finally {
            persistentDb.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test fun corruptBankFailsWithoutCrash() = runBlocking<Unit> {
        val broken = object : com.medswipe.app.data.bank.BankSource {
            override fun readText(path: String) = "{ not json"
            override fun mediaPaths() = emptySet<String>()
        }
        val r = QuestionBankImporter(db, broken).importIfNeeded()
        assertTrue(r is ImportResult.Failure)
        assertEquals(0, db.questionDao().countAll())
    }

    @Test fun apkAssetsContainBankAndMediaButNotXlsx() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = context.assets
        val media = assets.list("media").orEmpty()
        assertEquals(37, media.size)
        assertTrue(assets.list("question-bank").orEmpty().toSet().containsAll(setOf("questions_verified.json", "questions_staging_223.json")))
        assertTrue(assets.list("").orEmpty().none { it.endsWith(".xlsx") })

        val r = QuestionBankImporter(db, AssetBankSource(assets)).importIfNeeded()
        assertTrue(r.toString(), r is ImportResult.Success)
        assertEquals(421, (r as ImportResult.Success).verifiedPlayable)

        // Every media row the importer stored can actually be opened from assets.
        val withMedia = db.questionDao().byId("IPD-000492")!!
        val rows = db.questionDao().mediaFor(withMedia.id)
        assertEquals(3, rows.size)
        rows.forEach { m -> assets.open(m.assetPath).use { assertTrue(it.read() >= 0) } }
    }
}
