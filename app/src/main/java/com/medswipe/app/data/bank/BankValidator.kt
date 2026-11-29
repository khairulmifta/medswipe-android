package com.medswipe.app.data.bank

private val ID_PATTERN = Regex("^IPD-\\d{6}$")

/**
 * Pure validation of both bank files before any database insert (guideline 8.1).
 * Returns a list of human-readable errors; an empty list means the banks are valid.
 *
 * @param availableMedia asset paths that exist, e.g. "media/B05-P180-M01_Larva-Micrograph.png".
 */
class BankValidator(private val availableMedia: Set<String>) {

    fun validate(verified: BankFile, staging: BankFile): List<String> {
        val errors = mutableListOf<String>()
        checkFile("verified", verified, errors) { q, e -> checkVerified(q, e) }
        checkFile("staging", staging, errors) { q, e -> checkStaging(q, e) }

        // An ID present in both files is a staging record that has since been promoted to VERIFIED.
        // That is only allowed because the verified copy has already passed every verified-bank check
        // above (status, A-E key, explanations, required media). The staging copy is never imported
        // (see promotedIds / QuestionBankImporter), so it can neither overwrite nor be graded.
        // tools/validate_question_bank.py additionally requires each promotion to be recorded as
        // ADDED_TO_QUIZ_BANK with the same key in the round-status audit.
        return errors
    }

    companion object {
        /** IDs in both banks: the VERIFIED copy wins and the staging copy is skipped at import. */
        fun promotedIds(verified: BankFile, staging: BankFile): Set<String> =
            verified.questions.map { it.id }.toSet() intersect staging.questions.map { it.id }.toSet()
    }

    private fun checkFile(
        label: String,
        file: BankFile,
        errors: MutableList<String>,
        perKind: (BankQuestion, MutableList<String>) -> Unit,
    ) {
        if (file.schemaVersion != 1) errors += "$label: schema_version ${file.schemaVersion} tidak didukung"
        if (file.questionCount != null && file.questionCount != file.questions.size) {
            errors += "$label: question_count ${file.questionCount} != jumlah soal ${file.questions.size}"
        }
        val seen = HashSet<String>()
        for (q in file.questions) {
            val e = mutableListOf<String>()
            if (q.id.isBlank()) e += "ID kosong"
            else if (!ID_PATTERN.matches(q.id)) e += "format ID tidak valid"
            if (!seen.add(q.id)) e += "ID duplikat"
            if (q.question.isNullOrBlank()) e += "stem kosong"
            if (q.options.keys != OPTION_KEYS.toSet()) e += "opsi harus tepat A-E (ada ${q.options.keys.sorted()})"
            OPTION_KEYS.forEach { k -> if (q.options[k].isNullOrBlank()) e += "opsi $k kosong" }
            if (q.categoryId == null || q.categoryId !in Taxonomy.codes) e += "kategori tidak terdaftar: ${q.categoryId}"
            if (q.verificationStatus == null || q.verificationStatus !in VerificationStatus.all) {
                e += "status tidak dikenal: ${q.verificationStatus}"
            }
            if (q.sourcePage == null || q.sourcePage <= 0) e += "source_page tidak valid"
            for (m in q.media) {
                if (m.path.isBlank() || !m.path.startsWith("media/") || m.path.contains("..")) e += "path media tidak valid: ${m.path}"
            }
            perKind(q, e)
            e.forEach { errors += "$label ${q.id}: $it" }
        }
    }

    private fun checkVerified(q: BankQuestion, e: MutableList<String>) {
        if (q.verificationStatus != VerificationStatus.VERIFIED) e += "file verified berisi status ${q.verificationStatus}"
        if (q.correctAnswer == null || q.correctAnswer !in OPTION_KEYS) e += "correct_answer harus A-E"
        if (q.explanation.isNullOrBlank()) e += "explanation kosong"
        OPTION_KEYS.forEach { k -> if (q.optionExplanations[k].isNullOrBlank()) e += "option_explanation $k kosong" }
        q.media.filter { it.required && it.path !in availableMedia }.forEach {
            e += "media wajib tidak tersedia: ${it.path}"
        }
    }

    private fun checkStaging(q: BankQuestion, e: MutableList<String>) {
        if (q.verificationStatus == VerificationStatus.VERIFIED) e += "soal staging tidak boleh berstatus VERIFIED"
        if (q.correctAnswer != null) e += "correct_answer staging harus null"
        if (q.explanation != null) e += "explanation staging harus null"
        if (q.optionExplanations.values.any { it != null }) e += "option_explanations staging harus null"
        if (q.stagingOnly != true) e += "staging_only harus true"
        if (q.isPlayable != false) e += "is_playable harus false"
        if (q.gradingEnabled == true) e += "grading_enabled harus false"
    }
}

/** Activation rules, kept separate from verification status. */
object PlayabilityRules {
    fun requiredMediaAvailable(q: BankQuestion, availableMedia: Set<String>): Boolean =
        q.media.filter { it.required }.all { it.path in availableMedia }

    /** Only VERIFIED records from the verified bank with a key may be graded in normal quiz mode. */
    fun isPlayable(q: BankQuestion, fromVerifiedBank: Boolean, availableMedia: Set<String>): Boolean =
        fromVerifiedBank &&
            q.verificationStatus == VerificationStatus.VERIFIED &&
            q.correctAnswer in OPTION_KEYS &&
            q.stagingOnly != true &&
            requiredMediaAvailable(q, availableMedia)

    /** Staging preview: hide UNREADABLE, not-preview-eligible, or missing-required-media items. */
    fun isPreviewVisible(q: BankQuestion, availableMedia: Set<String>): Boolean =
        q.stagingOnly == true &&
            q.previewEligible != false &&
            q.verificationStatus != VerificationStatus.UNREADABLE &&
            requiredMediaAvailable(q, availableMedia)
}
