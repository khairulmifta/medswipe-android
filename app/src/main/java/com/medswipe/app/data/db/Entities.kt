package com.medswipe.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One question from either bank. Answer key / explanations are nullable because staging
 * questions have none. Verification status (verificationStatus) is stored separately from
 * activation (isActive / isPlayable / previewVisible).
 */
@Entity(tableName = "questions", indices = [Index("categoryId"), Index("isPlayable"), Index("stagingOnly")])
data class QuestionEntity(
    @PrimaryKey val id: String,
    val sourcePage: Int,
    val sourceQuestionNumber: String?,
    val categoryId: String,
    val subcategory: String?,
    val tagsJson: String,
    val stem: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val optionE: String,
    val correctOption: String?,
    val explanation: String?,
    val explanationA: String?,
    val explanationB: String?,
    val explanationC: String?,
    val explanationD: String?,
    val explanationE: String?,
    val referencesJson: String,
    val verificationStatus: String,
    val confidence: String?,
    val reviewNote: String?,
    val stagingOnly: Boolean,
    val isActive: Boolean,
    val isPlayable: Boolean,
    val previewVisible: Boolean,
    // Optional rich-content metadata; empty defaults preserve schema-v1 question banks.
    val highlightTermsJson: String = "[]",
    val contentBlocksJson: String = "[]",
    val clinicalDataJson: String = "[]",
) {
    fun option(key: String): String = when (key) {
        "A" -> optionA; "B" -> optionB; "C" -> optionC; "D" -> optionD; "E" -> optionE
        else -> ""
    }

    fun optionExplanation(key: String): String? = when (key) {
        "A" -> explanationA; "B" -> explanationB; "C" -> explanationC; "D" -> explanationD; "E" -> explanationE
        else -> null
    }
}

@Entity(tableName = "question_media", primaryKeys = ["questionId", "mediaRef", "filename"], indices = [Index("questionId")])
data class QuestionMediaEntity(
    val questionId: String,
    val mediaRef: String,
    val filename: String,
    val assetPath: String,
    val required: Boolean,
    val available: Boolean,
    val sourcePage: Int?,
    val description: String?,
    val sortOrder: Int,
    val role: String = MediaRole.UNCLASSIFIED,
    val displayPhase: String = MediaDisplayPhase.HIDDEN_UNTIL_CLASSIFIED,
)

object MediaRole {
    const val QUESTION_STIMULUS = "QUESTION_STIMULUS"
    const val OPTION_SUPPORT = "OPTION_SUPPORT"
    const val ANSWER_EXPLANATION = "ANSWER_EXPLANATION"
    const val REFERENCE = "REFERENCE"
    const val UNCLASSIFIED = "UNCLASSIFIED"
}

object MediaDisplayPhase {
    const val BEFORE_ANSWER = "BEFORE_ANSWER"
    const val AFTER_ANSWER = "AFTER_ANSWER"
    const val BOTH = "BOTH"
    const val HIDDEN_UNTIL_CLASSIFIED = "HIDDEN_UNTIL_CLASSIFIED"
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val parentId: String?,
    val sortOrder: Int,
)

object ModeType {
    const val NORMAL = "NORMAL"
    const val REVIEW_WRONG = "REVIEW_WRONG"
}

object SessionStatus {
    const val ACTIVE = "ACTIVE"
    const val COMPLETED = "COMPLETED"
    const val ABANDONED = "ABANDONED"
}

object AnswerStatus {
    const val UNANSWERED = "UNANSWERED"
    const val CORRECT = "CORRECT"
    const val WRONG = "WRONG"
}

@Entity(tableName = "quiz_sessions", indices = [Index("status")])
data class QuizSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val modeType: String,
    /** null = Mode Gabungan (all categories). */
    val categoryId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val status: String,
    val currentPosition: Int,
    val questionOrderJson: String,
    val parentSessionId: Long?,
)

@Entity(tableName = "session_questions", indices = [Index(value = ["sessionId", "position"], unique = true), Index("questionId")])
data class SessionQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val questionId: String,
    val position: Int,
    val latestStatus: String,
    val latestSelectedOption: String?,
    val answeredAt: Long?,
)

@Entity(tableName = "answer_attempts", indices = [Index("questionId"), Index("sessionId")])
data class AnswerAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val questionId: String,
    val selectedOption: String,
    val isCorrect: Boolean,
    val attemptedAt: Long,
    val elapsedMs: Long,
    val attemptType: String,
)

@Entity(tableName = "import_meta")
data class ImportMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
