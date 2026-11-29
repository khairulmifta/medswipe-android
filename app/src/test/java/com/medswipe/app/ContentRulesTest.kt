package com.medswipe.app

import com.medswipe.app.data.content.ContentRules
import com.medswipe.app.data.content.TextRange
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.db.MediaRole
import com.medswipe.app.data.db.QuestionMediaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for rich-content, reference and media-phase rules (no Android runtime needed). */
class ContentRulesTest {

    // ---- highlight_terms ----

    @Test fun missingOrBrokenHighlightTermsAreHarmless() {
        assertEquals(emptyList<String>(), ContentRules.parseTerms(null))
        assertEquals(emptyList<String>(), ContentRules.parseTerms(""))
        assertEquals(emptyList<String>(), ContentRules.parseTerms("[]"))
        assertEquals(emptyList<String>(), ContentRules.parseTerms("{not json"))
        assertEquals(emptyList<TextRange>(), ContentRules.highlightRanges("Diagnosis pasien adalah", emptyList()))
    }

    @Test fun highlightMatchesExactPhrasesOnlyWithoutOverlap() {
        val text = "Demam tifoid dan demam dengue; tifoid lagi."
        val ranges = ContentRules.highlightRanges(text, listOf("demam tifoid", "tifoid", "malaria"))
        // "Demam tifoid" (longest at position 0), then the standalone "tifoid"; "malaria" absent.
        assertEquals(listOf("Demam tifoid", "tifoid"), ranges.map { text.substring(it.start, it.end) })
        assertTrue(ranges.zipWithNext().all { (a, b) -> a.end <= b.start })
        // Regex metacharacters are literal, not patterns.
        assertEquals(emptyList<TextRange>(), ContentRules.highlightRanges("HbA1c 7%", listOf("Hb.1c")))
        assertEquals(1, ContentRules.highlightRanges("kadar (HbA1c) naik", listOf("(HbA1c)")).size)
    }

    // ---- tables ----

    @Test fun plainTextIsNotTurnedIntoATable() {
        assertNull(ContentRules.parseMarkdownTable("Seorang laki-laki 45 tahun datang dengan nyeri dada."))
        assertNull(ContentRules.parseMarkdownTable("Hb 9 | Leukosit 12.000 | Trombosit 90.000"))
        assertNull(ContentRules.parseMarkdownTable("a | b\n--- | ---")) // no data rows
    }

    @Test fun markdownTableParsesIntoCellsWithSurroundingText() {
        val text = "Hasil lab:\n| Parameter | Nilai |\n|---|---|\n| Hb | 9 g/dL |\n| Leukosit | 12.000 |\nApa diagnosisnya?"
        val parts = ContentRules.parseMarkdownTable(text)
        assertNotNull(parts)
        parts!!
        assertEquals("Hasil lab:", parts.before)
        assertEquals(listOf("Parameter", "Nilai"), parts.table.headers)
        assertEquals(listOf(listOf("Hb", "9 g/dL"), listOf("Leukosit", "12.000")), parts.table.rows)
        assertEquals("Apa diagnosisnya?", parts.after)
    }

    @Test fun raggedTableIsRejectedRatherThanGuessed() {
        val ragged = "| A | B |\n|---|---|\n| 1 | 2 |\n| 3 |"
        assertNull(ContentRules.parseMarkdownTable(ragged))
    }

    // ---- content_blocks ----

    @Test fun blocksWithoutExplicitPhaseAreNeverShown() {
        val json = """[
            {"type":"table","headers":["A","B"],"rows":[["1","2"]],"display_phase":"AFTER_ANSWER"},
            {"type":"paragraph","text":"no phase"},
            {"type":"paragraph","text":"before","display_phase":"BEFORE_ANSWER"}
        ]"""
        val blocks = ContentRules.parseBlocks(json)
        assertEquals(3, blocks.size)
        assertEquals(listOf("before"), ContentRules.blocksFor(blocks, MediaDisplayPhase.BEFORE_ANSWER).map { it.text })
        assertEquals(listOf("table"), ContentRules.blocksFor(blocks, MediaDisplayPhase.AFTER_ANSWER).map { it.type })
        assertEquals(emptyList<Any>(), ContentRules.parseBlocks("[]"))
        assertEquals(emptyList<Any>(), ContentRules.parseBlocks("not json"))
    }

    // ---- clinical_data ----

    @Test fun clinicalDataShowsOnlySuppliedValues() {
        val json = """[
            {"parameter":"Kalium","observed_value":"6.8","unit":"mmol/L","reference_range":"3.5–5.0","interpretation":"Hiperkalemia"},
            {"parameter":"Natrium","observed_value":"130","unit":"mmol/L"}
        ]"""
        val rows = ContentRules.clinicalRows(ContentRules.parseClinicalData(json))
        assertEquals(listOf("Kalium", "6.8 mmol/L", "3.5–5.0", "Hiperkalemia"), rows[0])
        // No range or interpretation supplied: placeholders only, nothing derived.
        assertEquals(listOf("Natrium", "130 mmol/L", "—", "—"), rows[1])
        assertEquals(emptyList<Any>(), ContentRules.parseClinicalData("[]"))
        assertEquals(emptyList<Any>(), ContentRules.parseClinicalData(null))
    }

    // ---- references ----

    @Test fun onlySafeHttpUrlsAreOpenable() {
        assertTrue(ContentRules.isSafeWebUrl("https://pmc.ncbi.nlm.nih.gov/articles/PMC9345633/"))
        assertTrue(ContentRules.isSafeWebUrl("http://example.org/guideline.pdf"))
        listOf(
            null, "", "javascript:alert(1)", "file:///sdcard/a.pdf", "content://x/y", "intent://scan#Intent;end",
            "ftp://example.org/a", "https://", "/relative/path", "https://user:pw@example.org/",
            "https://exa mple.org/", "data:text/html,hi",
        ).forEach { assertFalse("should reject $it", ContentRules.isSafeWebUrl(it)) }
    }

    @Test fun referencesParseTitleOrgYearAndDropUnsafeUrls() {
        val json = """[
            {"title":"Guideline A","organization_or_author":"Org","year":2021,"url":"https://a.org/x"},
            {"title":"Guideline B","organization_or_author":null,"year":null,"url":"javascript:alert(1)"},
            {"title":"","url":"https://c.org"},
            "plain string reference",
            {"title":"Guideline D","year":{"bad":"shape"}}
        ]"""
        val refs = ContentRules.parseReferences(json)
        assertEquals(listOf("Guideline A", "Guideline B", "Guideline D"), refs.map { it.title })
        assertEquals("Org", refs[0].organization)
        assertEquals("2021", refs[0].year)
        assertEquals("https://a.org/x", refs[0].url)
        assertNull(refs[1].url)
        assertNull(refs[2].year)
        assertEquals(emptyList<Any>(), ContentRules.parseReferences("garbage"))
    }

    // ---- media phases ----

    private fun media(ref: String, role: String, phase: String) = QuestionMediaEntity(
        questionId = "IPD-000001", mediaRef = ref, filename = "$ref.png", assetPath = "media/$ref.png",
        required = true, available = true, sourcePage = 1, description = null, sortOrder = 0,
        role = role, displayPhase = phase,
    )

    @Test fun mediaIsSeparatedByPhaseAndUnclassifiedStaysHidden() {
        val all = listOf(
            media("stim", MediaRole.QUESTION_STIMULUS, MediaDisplayPhase.BEFORE_ANSWER),
            media("opt", MediaRole.OPTION_SUPPORT, MediaDisplayPhase.BEFORE_ANSWER),
            media("expl", MediaRole.ANSWER_EXPLANATION, MediaDisplayPhase.AFTER_ANSWER),
            media("ref", MediaRole.REFERENCE, MediaDisplayPhase.AFTER_ANSWER),
            media("unk", MediaRole.UNCLASSIFIED, MediaDisplayPhase.HIDDEN_UNTIL_CLASSIFIED),
            // Inconsistent pairs must never leak: an explanation image tagged BEFORE_ANSWER, or BOTH.
            media("leak", MediaRole.ANSWER_EXPLANATION, MediaDisplayPhase.BEFORE_ANSWER),
            media("both", MediaRole.QUESTION_STIMULUS, MediaDisplayPhase.BOTH),
        )
        assertEquals(listOf("stim", "opt"), ContentRules.visibleMedia(all, MediaDisplayPhase.BEFORE_ANSWER).map { it.mediaRef })
        assertEquals(listOf("expl", "ref"), ContentRules.visibleMedia(all, MediaDisplayPhase.AFTER_ANSWER).map { it.mediaRef })
        assertEquals(emptyList<Any>(), ContentRules.visibleMedia(all, MediaDisplayPhase.HIDDEN_UNTIL_CLASSIFIED))
    }
}
