package com.medswipe.app

import com.medswipe.app.data.bank.BankValidator
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.PlayabilityRules
import com.medswipe.app.data.bank.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure JVM checks of the shipped JSON banks and media (no Android runtime needed). */
class QuestionBankValidationTest {
    private val verified = TestData.verified
    private val staging = TestData.staging
    private val media = TestData.source.mediaPaths()

    @Test fun banksParseWithExpectedCounts() {
        assertEquals(1, verified.schemaVersion)
        assertEquals(344, verified.questions.size)
        assertEquals(223, staging.questions.size)
    }

    @Test fun validatorReportsNoErrors() {
        val errors = BankValidator(media).validate(verified, staging)
        assertTrue("Validation errors:\n" + errors.joinToString("\n"), errors.isEmpty())
    }

    @Test fun idsUniqueAndDisjoint() {
        val v = verified.questions.map { it.id }
        val s = staging.questions.map { it.id }
        assertEquals(v.size, v.toSet().size)
        assertEquals(s.size, s.toSet().size)
        assertTrue((v.toSet() intersect s.toSet()).isEmpty())
        assertTrue((v + s).all { Regex("^IPD-\\d{6}$").matches(it) })
    }

    @Test fun verifiedAllHaveKeysAndExplanations() {
        verified.questions.forEach { q ->
            assertEquals(VerificationStatus.VERIFIED, q.verificationStatus)
            assertTrue(q.id, q.correctAnswer in OPTION_KEYS)
            assertTrue(q.id, !q.explanation.isNullOrBlank())
            assertTrue(q.id, OPTION_KEYS.all { !q.optionExplanations[it].isNullOrBlank() })
        }
    }

    @Test fun stagingHasNoKeysAndIsNotPlayable() {
        staging.questions.forEach { q ->
            assertNull(q.id, q.correctAnswer)
            assertNull(q.id, q.explanation)
            assertTrue(q.id, q.optionExplanations.values.all { it == null })
            assertEquals(q.id, true, q.stagingOnly)
            assertEquals(q.id, false, q.isPlayable)
            assertTrue(q.id, q.verificationStatus != VerificationStatus.VERIFIED)
            assertTrue(!PlayabilityRules.isPlayable(q, fromVerifiedBank = false, availableMedia = media))
        }
        val counts = staging.questions.groupingBy { it.verificationStatus }.eachCount()
        assertEquals(mapOf("NEEDS_REVIEW" to 140, "AMBIGUOUS" to 39, "SOURCE_CONFLICT" to 40, "UNREADABLE" to 4), counts)
    }

    @Test fun mediaResolveAndMatchManifest() {
        assertEquals(37, media.size)
        val refs = (verified.questions + staging.questions).flatMap { q -> q.media.map { q.id to it } }
        refs.forEach { (id, m) -> assertTrue("$id -> ${m.path}", m.path in media) }
        val manifest = File(TestData.dataDir, "media_manifest.csv").readLines(Charsets.UTF_8)
            .drop(1).filter { it.isNotBlank() }
            .map { it.removePrefix("﻿").split(",") }
            .map { it[0] to it[3] }
            .toSet()
        assertEquals(refs.map { (id, m) -> id to m.path }.toSet(), manifest)
    }

    @Test fun validatorRejectsBadData() {
        val good = verified.questions.first()
        val badVerified = verified.copy(
            questionCount = null,
            questions = listOf(
                good,
                good, // duplicate ID
                good.copy(id = "IPD-999999", options = good.options - "E"),
                good.copy(id = "IPD-999998", categoryId = "NOPE"),
                good.copy(id = "IPD-999997", correctAnswer = null),
            ),
        )
        val st = staging.questions.first()
        val badStaging = staging.copy(questionCount = null, questions = listOf(st.copy(correctAnswer = "A"), st.copy(id = "IPD-999996", isPlayable = true)))
        val errors = BankValidator(media).validate(badVerified, badStaging)
        assertTrue(errors.any { "ID duplikat" in it })
        assertTrue(errors.any { "IPD-999999" in it && "opsi" in it })
        assertTrue(errors.any { "IPD-999998" in it && "kategori" in it })
        assertTrue(errors.any { "IPD-999997" in it && "correct_answer" in it })
        assertTrue(errors.any { "correct_answer staging harus null" in it })
        assertTrue(errors.any { "is_playable harus false" in it })
    }

    @Test fun previewHidesUnreadableAndIneligible() {
        val visible = staging.questions.filter { PlayabilityRules.isPreviewVisible(it, media) }
        assertTrue(visible.none { it.verificationStatus == VerificationStatus.UNREADABLE })
        assertTrue(visible.none { it.previewEligible == false })
        assertEquals(staging.questions.count { it.previewEligible != false && it.verificationStatus != VerificationStatus.UNREADABLE }, visible.size)
    }
}
