package com.medswipe.app.data.bank

import android.content.res.AssetManager
import androidx.room.withTransaction
import com.medswipe.app.data.db.CategoryEntity
import com.medswipe.app.data.db.ImportMetaEntity
import com.medswipe.app.data.db.MedSwipeDatabase
import com.medswipe.app.data.db.QuestionEntity
import com.medswipe.app.data.db.QuestionMediaEntity
import com.medswipe.app.data.db.MediaRole
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.content.ContentRules
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.security.MessageDigest

/** Where bank JSON and media come from (APK assets at runtime, the data/ folder in tests). */
interface BankSource {
    fun readText(path: String): String
    /** Asset-relative media paths that exist, e.g. "media/xyz.png". */
    fun mediaPaths(): Set<String>
}

class AssetBankSource(private val assets: AssetManager) : BankSource {
    override fun readText(path: String): String = assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    override fun mediaPaths(): Set<String> = (assets.list("media") ?: emptyArray()).map { "media/$it" }.toSet()
}

class DirectoryBankSource(private val root: File) : BankSource {
    override fun readText(path: String): String = File(root, path).readText(Charsets.UTF_8)
    override fun mediaPaths(): Set<String> =
        (File(root, "media").listFiles() ?: emptyArray()).filter { it.isFile }.map { "media/${it.name}" }.toSet()
}

@Serializable
private data class MediaRoleManifest(val mappings: List<MediaRoleEntry> = emptyList())

@Serializable
private data class MediaRoleEntry(
    @SerialName("question_id") val questionId: String,
    @SerialName("media_ref") val mediaRef: String,
    val filename: String? = null,
    val role: String,
    @SerialName("display_phase") val displayPhase: String,
    @SerialName("verified_role") val verifiedRole: Boolean = false,
    @SerialName("evidence") val evidence: String? = null,
) {
    /** Usable only if explicitly audited and the role/phase pair is one of the allowed combinations. */
    val isAudited: Boolean get() = verifiedRole && ContentRules.isConsistent(role, displayPhase)
}

sealed interface ImportResult {
    data class Success(val verifiedPlayable: Int, val staging: Int, val skipped: Boolean) : ImportResult
    data class Failure(val errors: List<String>) : ImportResult
}

/**
 * Imports both banks in one transaction after validation. Idempotent: rows are keyed by the
 * original IPD-xxxxxx ID (upsert), and an unchanged bank (same SHA-256) is skipped entirely.
 * Sessions/attempts are never touched, so progress survives bank updates.
 */
class QuestionBankImporter(
    private val db: MedSwipeDatabase,
    private val source: BankSource,
    private val verifiedPath: String = VERIFIED_BANK_PATH,
    private val stagingPath: String = STAGING_BANK_PATH,
) {
    suspend fun importIfNeeded(force: Boolean = false): ImportResult {
        val verifiedText: String
        val stagingText: String
        try {
            verifiedText = source.readText(verifiedPath)
            stagingText = source.readText(stagingPath)
        } catch (e: Exception) {
            return ImportResult.Failure(listOf("Bank soal tidak dapat dibaca: ${e.message}"))
        }
        val rolesText = runCatching { source.readText(MEDIA_ROLES_PATH) }.getOrDefault("{\"mappings\":[]}")
        val roles = runCatching {
            BankJson.json.decodeFromString(MediaRoleManifest.serializer(), rolesText).mappings
                .associateBy { mediaRoleKey(it.questionId, it.mediaRef, it.filename) }
        }.getOrDefault(emptyMap())
        val hash = sha256(verifiedText + "\u0000" + stagingText + "\u0000" + rolesText)
        val qDao = db.questionDao()
        if (!force && db.metaDao().get(META_HASH) == hash && qDao.countAll() > 0) {
            return ImportResult.Success(qDao.countPlayable(), qDao.countStaging(), skipped = true)
        }

        val verified: BankFile
        val staging: BankFile
        try {
            verified = BankJson.parse(verifiedText)
            staging = BankJson.parse(stagingText)
        } catch (e: Exception) {
            return ImportResult.Failure(listOf("JSON bank soal rusak: ${e.message}"))
        }
        if (verified.questions.isEmpty()) return ImportResult.Failure(listOf("Bank soal terverifikasi kosong."))

        val media = source.mediaPaths()
        val errors = BankValidator(media).validate(verified, staging)
        if (errors.isNotEmpty()) return ImportResult.Failure(errors)

        // Staging records promoted to VERIFIED are skipped so the graded copy is never overwritten.
        val promoted = BankValidator.promotedIds(verified, staging)
        val activeStaging = staging.questions.filter { it.id !in promoted }
        val questionRows = verified.questions.map {
            toEntity(it, fromVerifiedBank = true, media, roles)
        } + activeStaging.map {
            toEntity(it, fromVerifiedBank = false, media, roles)
        }
        val mediaRows = (verified.questions + activeStaging).flatMap { q ->
            q.media.mapIndexed { i, m ->
                QuestionMediaEntity(
                    questionId = q.id,
                    mediaRef = m.mediaRef,
                    filename = m.filename,
                    assetPath = m.path,
                    required = m.required,
                    available = m.path in media,
                    sourcePage = m.sourcePage,
                    description = m.description,
                    sortOrder = i,
                    // Exact question_id + media_ref + filename match only; never inferred from names.
                    role = roles[mediaRoleKey(q.id, m.mediaRef, m.filename)]?.takeIf { it.isAudited }?.role
                        ?: MediaRole.UNCLASSIFIED,
                    displayPhase = roles[mediaRoleKey(q.id, m.mediaRef, m.filename)]?.takeIf { it.isAudited }?.displayPhase
                        ?: MediaDisplayPhase.HIDDEN_UNTIL_CLASSIFIED,
                )
            }
        }

        db.withTransaction {
            qDao.upsertCategories(Taxonomy.categories.map { CategoryEntity(it.code, it.code, it.name, null, it.sortOrder) })
            qDao.deactivateAll()
            qDao.upsertAll(questionRows)
            qDao.clearMedia()
            if (mediaRows.isNotEmpty()) qDao.insertMedia(mediaRows)
            db.metaDao().put(ImportMetaEntity(META_HASH, hash))
        }
        return ImportResult.Success(qDao.countPlayable(), qDao.countStaging(), skipped = false)
    }

    private fun toEntity(
        q: BankQuestion,
        fromVerifiedBank: Boolean,
        media: Set<String>,
        mediaRoles: Map<String, MediaRoleEntry>,
    ): QuestionEntity {
        val staging = !fromVerifiedBank
        return QuestionEntity(
            id = q.id,
            sourcePage = q.sourcePage ?: 0,
            sourceQuestionNumber = q.sourceQuestionNumberText,
            categoryId = q.categoryId ?: "OTHER",
            subcategory = q.subcategory,
            tagsJson = BankJson.json.encodeToString(ListSerializer(String.serializer()), q.tags),
            stem = q.question.orEmpty(),
            optionA = q.options["A"].orEmpty(),
            optionB = q.options["B"].orEmpty(),
            optionC = q.options["C"].orEmpty(),
            optionD = q.options["D"].orEmpty(),
            optionE = q.options["E"].orEmpty(),
            // Staging rows never carry a key or explanations, whatever the file says.
            correctOption = if (staging) null else q.correctAnswer,
            explanation = if (staging) null else q.explanation,
            explanationA = if (staging) null else q.optionExplanations["A"],
            explanationB = if (staging) null else q.optionExplanations["B"],
            explanationC = if (staging) null else q.optionExplanations["C"],
            explanationD = if (staging) null else q.optionExplanations["D"],
            explanationE = if (staging) null else q.optionExplanations["E"],
            referencesJson = BankJson.json.encodeToString(ListSerializer(JsonElement.serializer()), q.references),
            verificationStatus = q.verificationStatus ?: VerificationStatus.NEEDS_REVIEW,
            confidence = q.confidence,
            reviewNote = q.reviewNote ?: q.reviewReason,
            stagingOnly = staging,
            isActive = true,
            // A required image with no audited display phase is not safe for quiz mode.
            // It stays in the master bank but is excluded until its media role is classified.
            isPlayable = !staging &&
                PlayabilityRules.isPlayable(q, fromVerifiedBank = true, availableMedia = media) &&
                requiredMediaRolesClassified(q, mediaRoles),
            previewVisible = staging && PlayabilityRules.isPreviewVisible(q, media),
            highlightTermsJson = BankJson.json.encodeToString(ListSerializer(String.serializer()), q.highlightTerms),
            contentBlocksJson = BankJson.json.encodeToString(ListSerializer(BankContentBlock.serializer()), q.contentBlocks),
            clinicalDataJson = BankJson.json.encodeToString(ListSerializer(BankClinicalData.serializer()), q.clinicalData),
        )
    }

    private fun requiredMediaRolesClassified(
        question: BankQuestion,
        mediaRoles: Map<String, MediaRoleEntry>,
    ): Boolean = question.media.filter { it.required }.all { media ->
        mediaRoles[mediaRoleKey(question.id, media.mediaRef, media.filename)]?.isAudited == true
    }

    companion object {
        const val META_HASH = "bank_sha256"
        const val MEDIA_ROLES_PATH = "media_roles.json"

        private fun mediaRoleKey(questionId: String, mediaRef: String, filename: String?): String =
            questionId + "::" + mediaRef + "::" + (filename ?: "")

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
