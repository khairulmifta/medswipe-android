package com.medswipe.app.data.repo

import androidx.room.withTransaction
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.Taxonomy
import com.medswipe.app.data.db.AnswerAttemptEntity
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.MedSwipeDatabase
import com.medswipe.app.data.db.ModeType
import com.medswipe.app.data.db.QuestionEntity
import com.medswipe.app.data.db.QuestionMediaEntity
import com.medswipe.app.data.db.QuizSessionEntity
import com.medswipe.app.data.db.SessionQuestionEntity
import com.medswipe.app.data.db.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

data class CategoryOption(
    val code: String?,
    val name: String,
    val questionCount: Int,
    val answeredCount: Int = 0,
) {
    val isComplete: Boolean get() = questionCount > 0 && answeredCount >= questionCount
}

data class QuestionWithMedia(val question: QuestionEntity, val media: List<QuestionMediaEntity>)

data class AnswerOutcome(val isCorrect: Boolean, val correctOption: String, val selectedOption: String)

data class CategoryStats(val categoryId: String, val name: String, val answered: Int, val correct: Int) {
    val wrong: Int get() = answered - correct
    val accuracy: Double get() = if (answered == 0) 0.0 else correct.toDouble() / answered
}

data class OverallStats(val answered: Int, val correct: Int, val perCategory: List<CategoryStats>) {
    val wrong: Int get() = answered - correct
    val accuracy: Double get() = if (answered == 0) 0.0 else correct.toDouble() / answered
}

/** Thrown when something tries to grade a question that is not part of normal quiz mode. */
class NotGradableException(message: String) : IllegalStateException(message)

/**
 * Single entry point for app data rules (guideline 7.2). UI/ViewModels never touch DAOs.
 * Only VERIFIED, playable questions can enter sessions, be graded, or reach statistics.
 */
class QuizRepository(
    private val db: MedSwipeDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) {
    private val questions = db.questionDao()
    private val sessions = db.sessionDao()
    private val attempts = db.attemptDao()
    private val idListSerializer = ListSerializer(String.serializer())

    suspend fun categoryOptions(): List<CategoryOption> = buildCategoryOptions(questions.playableCountsByCategory().map {
        com.medswipe.app.data.db.CategoryProgress(it.categoryId, it.count, 0)
    })

    /** Reactive progress; Room history survives application restarts and counts distinct question IDs. */
    fun observeCategoryOptions(): Flow<List<CategoryOption>> =
        questions.observeCategoryProgress().map(::buildCategoryOptions)

    private fun buildCategoryOptions(progress: List<com.medswipe.app.data.db.CategoryProgress>): List<CategoryOption> {
        val byCode = progress.associateBy { it.categoryId }
        val total = progress.sumOf { it.total }
        val answeredTotal = progress.sumOf { it.answered }
        val perCategory = Taxonomy.categories.mapNotNull { def ->
            byCode[def.code]?.takeIf { it.total > 0 }?.let {
                CategoryOption(def.code, def.name, it.total, it.answered)
            }
        }
        return listOf(CategoryOption(null, "Mode Gabungan", total, answeredTotal)) + perCategory
    }

    suspend fun playableCount(): Int = questions.countPlayable()
    suspend fun stagingCount(): Int = questions.countStaging()

    suspend fun activeSession(categoryId: String?): QuizSessionEntity? = sessions.activeSession(ModeType.NORMAL, categoryId)

    fun observeLatestActiveSession(): Flow<QuizSessionEntity?> = sessions.observeLatestActive()

    fun observeHistoricalWrongCount(): Flow<Int> = attempts.observeLatestWrongCount()

    /** Mulai / Mulai Ulang: old ACTIVE session of the same scope is closed, never deleted. */
    suspend fun startNormalSession(categoryId: String?): Long {
        val ids = questions.playableIds(categoryId)
        require(ids.isNotEmpty()) { "Tidak ada soal terverifikasi untuk kategori ini." }
        return db.withTransaction {
            sessions.activeSession(ModeType.NORMAL, categoryId)?.let {
                sessions.setStatus(it.id, SessionStatus.ABANDONED, clock())
            }
            createSession(ModeType.NORMAL, categoryId, ids.shuffled(random), parentSessionId = null)
        }
    }

    /** Ulangi kesalahan dari satu sesi. */
    suspend fun startReviewFromSession(sessionId: Long): Long {
        val wrong = sessions.sessionQuestions(sessionId).filter { it.latestStatus == AnswerStatus.WRONG }.map { it.questionId }
        return startReview(wrong, parentSessionId = sessionId)
    }

    /** Ulangi semua kesalahan: playable questions whose latest attempt was wrong. */
    suspend fun startReviewOfAllWrong(): Long = startReview(attempts.latestWrongQuestionIds(), parentSessionId = null)

    private suspend fun startReview(questionIds: List<String>, parentSessionId: Long?): Long {
        val playable = questionIds.filter { id -> questions.byId(id)?.let(::isGradable) == true }
        require(playable.isNotEmpty()) { "Tidak ada soal salah untuk diulang." }
        return db.withTransaction {
            createSession(ModeType.REVIEW_WRONG, null, playable.shuffled(random), parentSessionId)
        }
    }

    private suspend fun createSession(modeType: String, categoryId: String?, orderedIds: List<String>, parentSessionId: Long?): Long {
        val now = clock()
        val id = sessions.insertSession(
            QuizSessionEntity(
                modeType = modeType,
                categoryId = categoryId,
                createdAt = now,
                updatedAt = now,
                status = SessionStatus.ACTIVE,
                currentPosition = 0,
                questionOrderJson = Json.encodeToString(idListSerializer, orderedIds),
                parentSessionId = parentSessionId,
            ),
        )
        sessions.insertSessionQuestions(
            orderedIds.mapIndexed { pos, qid ->
                SessionQuestionEntity(sessionId = id, questionId = qid, position = pos, latestStatus = AnswerStatus.UNANSWERED, latestSelectedOption = null, answeredAt = null)
            },
        )
        return id
    }

    suspend fun session(sessionId: Long): QuizSessionEntity? = sessions.session(sessionId)
    suspend fun sessionQuestions(sessionId: Long): List<SessionQuestionEntity> = sessions.sessionQuestions(sessionId)
    fun observeSessionQuestions(sessionId: Long): Flow<List<SessionQuestionEntity>> = sessions.observeSessionQuestions(sessionId)

    /** Stored question order of a session (never re-shuffled on resume). */
    suspend fun sessionOrder(sessionId: Long): List<String> =
        sessions.session(sessionId)?.let { Json.decodeFromString(idListSerializer, it.questionOrderJson) }.orEmpty()

    suspend fun question(id: String): QuestionWithMedia? =
        questions.byId(id)?.let { QuestionWithMedia(it, questions.mediaFor(id)) }

    suspend fun setPosition(sessionId: Long, position: Int) = sessions.setPosition(sessionId, position, clock())

    suspend fun completeSession(sessionId: Long) = sessions.setStatus(sessionId, SessionStatus.COMPLETED, clock())

    /**
     * Saves the answer immediately (guideline 7.4). One answer per question per session:
     * a second submit for the same session question is rejected (choices are locked).
     */
    suspend fun submitAnswer(sessionId: Long, questionId: String, selected: String, elapsedMs: Long): AnswerOutcome {
        require(selected in OPTION_KEYS) { "Opsi tidak valid: $selected" }
        val q = questions.byId(questionId) ?: throw NotGradableException("Soal $questionId tidak ditemukan")
        if (!isGradable(q)) throw NotGradableException("Soal $questionId tidak dapat dinilai (status ${q.verificationStatus})")
        val correct = q.correctOption!!
        return db.withTransaction {
            val session = sessions.session(sessionId) ?: throw IllegalStateException("Sesi $sessionId tidak ada")
            val sq = sessions.sessionQuestion(sessionId, questionId) ?: throw IllegalStateException("Soal bukan bagian dari sesi")
            check(sq.latestStatus == AnswerStatus.UNANSWERED) { "Soal sudah dijawab pada sesi ini" }
            val now = clock()
            val isCorrect = selected == correct
            attempts.insert(
                AnswerAttemptEntity(
                    sessionId = sessionId,
                    questionId = questionId,
                    selectedOption = selected,
                    isCorrect = isCorrect,
                    attemptedAt = now,
                    elapsedMs = elapsedMs,
                    attemptType = session.modeType,
                ),
            )
            sessions.recordSessionAnswer(sessionId, questionId, if (isCorrect) AnswerStatus.CORRECT else AnswerStatus.WRONG, selected, now)
            sessions.setPosition(sessionId, session.currentPosition, now)
            AnswerOutcome(isCorrect, correct, selected)
        }
    }

    fun observeStats(): Flow<OverallStats> =
        combine(attempts.observeTotals(), attempts.observeCategoryTotals()) { totals, perCat ->
            OverallStats(
                answered = totals.answered,
                correct = totals.correct ?: 0,
                perCategory = perCat
                    .map { CategoryStats(it.categoryId, Taxonomy.nameOf(it.categoryId), it.answered, it.correct ?: 0) }
                    .sortedBy { c -> Taxonomy.categories.indexOfFirst { it.code == c.categoryId } },
            )
        }

    /** Preview Staging list: hides UNREADABLE / not-eligible / missing-media items. */
    suspend fun previewStagingQuestions(): List<QuestionEntity> = questions.previewStaging()

    /** Admin/review list: every staging record including hidden ones. */
    suspend fun allStagingQuestions(): List<QuestionEntity> = questions.allStaging()

    suspend fun previewQuestion(id: String): QuestionWithMedia? {
        val q = questions.byId(id) ?: return null
        if (!q.stagingOnly || !q.previewVisible) return null
        return QuestionWithMedia(q, questions.mediaFor(id))
    }

    private fun isGradable(q: QuestionEntity): Boolean =
        q.isActive && q.isPlayable && !q.stagingOnly && q.verificationStatus == "VERIFIED" && q.correctOption in OPTION_KEYS
}
