package com.medswipe.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** "Normal quiz" eligibility. Kept in one place so every query uses the same rule. */
private const val PLAYABLE = "q.isActive = 1 AND q.isPlayable = 1 AND q.stagingOnly = 0 AND q.verificationStatus = 'VERIFIED'"

data class CategoryCount(val categoryId: String, val count: Int)
data class CategoryProgress(val categoryId: String, val total: Int, val answered: Int)

data class AttemptTotals(val answered: Int, val correct: Int?)

data class CategoryAttemptTotals(val categoryId: String, val answered: Int, val correct: Int?)

@Dao
interface QuestionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(questions: List<QuestionEntity>)

    @Query("UPDATE questions SET isActive = 0, isPlayable = 0, previewVisible = 0")
    suspend fun deactivateAll()

    @Query("DELETE FROM question_media")
    suspend fun clearMedia()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(media: List<QuestionMediaEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query("SELECT COUNT(*) FROM questions q WHERE $PLAYABLE")
    suspend fun countPlayable(): Int

    @Query("SELECT COUNT(*) FROM questions q WHERE q.isActive = 1 AND q.stagingOnly = 1")
    suspend fun countStaging(): Int

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countAll(): Int

    @Query("SELECT q.id FROM questions q WHERE $PLAYABLE AND (:categoryId IS NULL OR q.categoryId = :categoryId) ORDER BY q.id")
    suspend fun playableIds(categoryId: String?): List<String>

    @Query("SELECT q.categoryId AS categoryId, COUNT(*) AS count FROM questions q WHERE $PLAYABLE GROUP BY q.categoryId")
    suspend fun playableCountsByCategory(): List<CategoryCount>

    /**
     * Persistent per-category progress counts distinct VERIFIED question IDs answered
     * in NORMAL sessions. Review sessions and retries cannot inflate the numerator.
     */
    @Query(
        """
        SELECT q.categoryId AS categoryId,
               COUNT(DISTINCT q.id) AS total,
               COUNT(DISTINCT CASE
                   WHEN sq.latestStatus != 'UNANSWERED' AND s.modeType = 'NORMAL'
                   THEN q.id
               END) AS answered
        FROM questions q
        LEFT JOIN session_questions sq ON sq.questionId = q.id
        LEFT JOIN quiz_sessions s ON s.id = sq.sessionId
        WHERE $PLAYABLE
        GROUP BY q.categoryId
        """,
    )
    fun observeCategoryProgress(): Flow<List<CategoryProgress>>

    @Query("SELECT * FROM questions WHERE id = :id")
    suspend fun byId(id: String): QuestionEntity?

    @Query("SELECT * FROM question_media WHERE questionId = :questionId ORDER BY sortOrder")
    suspend fun mediaFor(questionId: String): List<QuestionMediaEntity>

    @Query("SELECT * FROM questions WHERE stagingOnly = 1 AND isActive = 1 AND previewVisible = 1 ORDER BY id")
    suspend fun previewStaging(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE stagingOnly = 1 AND isActive = 1 ORDER BY id")
    suspend fun allStaging(): List<QuestionEntity>

    @Query("SELECT * FROM categories ORDER BY sortOrder")
    suspend fun categories(): List<CategoryEntity>
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: QuizSessionEntity): Long

    @Update
    suspend fun updateSession(session: QuizSessionEntity)

    @Query("SELECT * FROM quiz_sessions WHERE id = :id")
    suspend fun session(id: Long): QuizSessionEntity?

    @Query("SELECT * FROM quiz_sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<QuizSessionEntity?>

    @Query(
        "SELECT * FROM quiz_sessions WHERE status = 'ACTIVE' AND modeType = :modeType " +
            "AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId) " +
            "ORDER BY updatedAt DESC, id DESC LIMIT 1",
    )
    suspend fun activeSession(modeType: String, categoryId: String?): QuizSessionEntity?

    @Query("SELECT * FROM quiz_sessions WHERE status = 'ACTIVE' ORDER BY updatedAt DESC, id DESC LIMIT 1")
    fun observeLatestActive(): Flow<QuizSessionEntity?>

    @Query("SELECT * FROM quiz_sessions WHERE status = 'ACTIVE' ORDER BY updatedAt DESC, id DESC LIMIT 1")
    suspend fun latestActive(): QuizSessionEntity?

    @Query("UPDATE quiz_sessions SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, now: Long)

    @Query("UPDATE quiz_sessions SET currentPosition = :position, updatedAt = :now WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int, now: Long)

    @Query("SELECT COUNT(*) FROM quiz_sessions")
    suspend fun countSessions(): Int

    @Insert
    suspend fun insertSessionQuestions(items: List<SessionQuestionEntity>)

    @Query("SELECT * FROM session_questions WHERE sessionId = :sessionId ORDER BY position")
    suspend fun sessionQuestions(sessionId: Long): List<SessionQuestionEntity>

    @Query("SELECT * FROM session_questions WHERE sessionId = :sessionId ORDER BY position")
    fun observeSessionQuestions(sessionId: Long): Flow<List<SessionQuestionEntity>>

    @Query("SELECT * FROM session_questions WHERE sessionId = :sessionId AND questionId = :questionId LIMIT 1")
    suspend fun sessionQuestion(sessionId: Long, questionId: String): SessionQuestionEntity?

    @Query(
        "UPDATE session_questions SET latestStatus = :status, latestSelectedOption = :selected, answeredAt = :answeredAt " +
            "WHERE sessionId = :sessionId AND questionId = :questionId",
    )
    suspend fun recordSessionAnswer(sessionId: Long, questionId: String, status: String, selected: String, answeredAt: Long)
}

@Dao
interface AttemptDao {
    @Insert
    suspend fun insert(attempt: AnswerAttemptEntity): Long

    @Query("SELECT COUNT(*) FROM answer_attempts")
    suspend fun countAll(): Int

    @Query(
        "SELECT COUNT(*) AS answered, SUM(CASE WHEN a.isCorrect = 1 THEN 1 ELSE 0 END) AS correct " +
            "FROM answer_attempts a INNER JOIN questions q ON q.id = a.questionId WHERE $PLAYABLE",
    )
    fun observeTotals(): Flow<AttemptTotals>

    @Query(
        "SELECT COUNT(*) AS answered, SUM(CASE WHEN a.isCorrect = 1 THEN 1 ELSE 0 END) AS correct " +
            "FROM answer_attempts a INNER JOIN questions q ON q.id = a.questionId WHERE $PLAYABLE",
    )
    suspend fun totals(): AttemptTotals

    @Query(
        "SELECT q.categoryId AS categoryId, COUNT(*) AS answered, SUM(CASE WHEN a.isCorrect = 1 THEN 1 ELSE 0 END) AS correct " +
            "FROM answer_attempts a INNER JOIN questions q ON q.id = a.questionId WHERE $PLAYABLE GROUP BY q.categoryId",
    )
    fun observeCategoryTotals(): Flow<List<CategoryAttemptTotals>>

    /** Playable questions whose most recent attempt (all-time) was wrong. */
    @Query(
        "SELECT a.questionId FROM answer_attempts a INNER JOIN questions q ON q.id = a.questionId " +
            "WHERE $PLAYABLE AND a.isCorrect = 0 " +
            "AND a.id = (SELECT MAX(a2.id) FROM answer_attempts a2 WHERE a2.questionId = a.questionId) " +
            "ORDER BY a.questionId",
    )
    suspend fun latestWrongQuestionIds(): List<String>

    @Query(
        "SELECT COUNT(*) FROM answer_attempts a INNER JOIN questions q ON q.id = a.questionId " +
            "WHERE $PLAYABLE AND a.isCorrect = 0 " +
            "AND a.id = (SELECT MAX(a2.id) FROM answer_attempts a2 WHERE a2.questionId = a.questionId)",
    )
    fun observeLatestWrongCount(): Flow<Int>
}

@Dao
interface MetaDao {
    @Query("SELECT value FROM import_meta WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(meta: ImportMetaEntity)
}
