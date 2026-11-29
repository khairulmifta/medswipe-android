package com.medswipe.app.data.bank

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** JSON schema_version 1 of the MedSwipe question bank (see docs guideline section 8). */
@Serializable
data class BankFile(
    @SerialName("schema_version") val schemaVersion: Int,
    @SerialName("artifact_type") val artifactType: String? = null,
    @SerialName("question_count") val questionCount: Int? = null,
    val questions: List<BankQuestion>,
)

@Serializable
data class BankQuestion(
    val id: String,
    @SerialName("source_page") val sourcePage: Int? = null,
    @SerialName("source_question_number") val sourceQuestionNumber: JsonElement? = null,
    @SerialName("category_id") val categoryId: String? = null,
    val subcategory: String? = null,
    val tags: List<String> = emptyList(),
    val question: String? = null,
    val options: Map<String, String?> = emptyMap(),
    @SerialName("correct_answer") val correctAnswer: String? = null,
    val explanation: String? = null,
    @SerialName("option_explanations") val optionExplanations: Map<String, String?> = emptyMap(),
    val references: List<JsonElement> = emptyList(),
    @SerialName("highlight_terms") val highlightTerms: List<String> = emptyList(),
    @SerialName("content_blocks") val contentBlocks: List<BankContentBlock> = emptyList(),
    @SerialName("clinical_data") val clinicalData: List<BankClinicalData> = emptyList(),
    @SerialName("verification_status") val verificationStatus: String? = null,
    val confidence: String? = null,
    @SerialName("review_note") val reviewNote: String? = null,
    val media: List<BankMedia> = emptyList(),
    @SerialName("staging_only") val stagingOnly: Boolean? = null,
    @SerialName("is_playable") val isPlayable: Boolean? = null,
    @SerialName("preview_eligible") val previewEligible: Boolean? = null,
    @SerialName("grading_enabled") val gradingEnabled: Boolean? = null,
    @SerialName("review_reason") val reviewReason: String? = null,
    // NOTE: staging records also carry source_answer_raw / source_answer_type, which hint
    // at an unverified answer. They are deliberately NOT parsed so they can never reach the UI.
) {
    /** source_question_number is an int, a string or null in the source files. */
    val sourceQuestionNumberText: String?
        get() = when (val e = sourceQuestionNumber) {
            null, is JsonNull -> null
            is JsonPrimitive -> e.content
            else -> e.toString()
        }
}

@Serializable
data class BankContentBlock(
    val type: String,
    val text: String? = null,
    val caption: String? = null,
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    @SerialName("media_ref") val mediaRef: String? = null,
    @SerialName("display_phase") val displayPhase: String? = null,
)

@Serializable
data class BankClinicalData(
    val parameter: String,
    @SerialName("observed_value") val observedValue: String? = null,
    val unit: String? = null,
    @SerialName("reference_range") val referenceRange: String? = null,
    val interpretation: String? = null,
    @SerialName("reference_note") val referenceNote: String? = null,
)

@Serializable
data class BankMedia(
    @SerialName("media_ref") val mediaRef: String,
    val filename: String,
    val path: String,
    val required: Boolean = false,
    @SerialName("source_page") val sourcePage: Int? = null,
    val description: String? = null,
)

object BankJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun parse(text: String): BankFile = json.decodeFromString(BankFile.serializer(), text)
}

const val VERIFIED_BANK_PATH = "question-bank/questions_verified_344.json"
const val STAGING_BANK_PATH = "question-bank/questions_staging_223.json"
