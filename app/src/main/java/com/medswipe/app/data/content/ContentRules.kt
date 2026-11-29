package com.medswipe.app.data.content

import com.medswipe.app.data.bank.BankClinicalData
import com.medswipe.app.data.bank.BankContentBlock
import com.medswipe.app.data.bank.BankJson
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.db.MediaRole
import com.medswipe.app.data.db.QuestionMediaEntity
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI

/**
 * Pure (Android-free) content rules used by the Compose renderers, kept here so they are unit-testable.
 * Nothing in this file invents content: every output is derived only from explicitly supplied data.
 */

data class TextRange(val start: Int, val end: Int)

data class TableData(val headers: List<String>, val rows: List<List<String>>) {
    val isWellFormed: Boolean
        get() = headers.size >= 2 && headers.none { it.isBlank() } && rows.isNotEmpty() && rows.all { it.size == headers.size }
}

data class TextWithTable(val before: String, val table: TableData, val after: String)

data class ReferenceItem(val title: String, val organization: String?, val year: String?, val url: String?)

object ContentRules {

    // ---- highlight_terms -------------------------------------------------------------------

    fun parseTerms(json: String?): List<String> = decodeList(json, String.serializer())
        .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Non-overlapping ranges of exact (case-insensitive) phrase matches; longest match wins at a position. */
    fun highlightRanges(text: String, terms: List<String>): List<TextRange> {
        val matches = terms.filter { it.isNotBlank() }
            .flatMap { term ->
                Regex(Regex.escape(term), RegexOption.IGNORE_CASE).findAll(text)
                    .map { TextRange(it.range.first, it.range.last + 1) }.toList()
            }
            .sortedWith(compareBy<TextRange> { it.start }.thenByDescending { it.end - it.start })
        val selected = mutableListOf<TextRange>()
        var end = 0
        for (m in matches) if (m.start >= end) { selected += m; end = m.end }
        return selected
    }

    // ---- tables ----------------------------------------------------------------------------

    private val separatorRegex = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")

    /**
     * Detects an unambiguous Markdown pipe table (header row, `---` separator row, rows with the same
     * cell count). Anything else returns null so the caller renders the original text unchanged.
     */
    fun parseMarkdownTable(text: String): TextWithTable? {
        val lines = text.lines()
        val sep = lines.indexOfFirst { separatorRegex.matches(it) }
        if (sep < 1 || !lines[sep - 1].contains("|")) return null
        fun cells(line: String) = line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
        val headers = cells(lines[sep - 1])
        if (cells(lines[sep]).size != headers.size) return null
        val rows = mutableListOf<List<String>>()
        var i = sep + 1
        while (i < lines.size && lines[i].contains("|")) {
            val row = cells(lines[i])
            if (row.size != headers.size) return null // ragged table: ambiguous, do not guess cells
            rows += row
            i++
        }
        val table = TableData(headers, rows)
        if (!table.isWellFormed) return null
        return TextWithTable(
            before = lines.take(sep - 1).joinToString("\n").trim(),
            table = table,
            after = lines.drop(i).joinToString("\n").trim(),
        )
    }

    // ---- content_blocks --------------------------------------------------------------------

    fun parseBlocks(json: String?): List<BankContentBlock> = decodeList(json, BankContentBlock.serializer())

    /** Blocks without an explicit display phase are never shown: a table may reveal the answer. */
    fun blocksFor(blocks: List<BankContentBlock>, phase: String): List<BankContentBlock> =
        blocks.filter { it.displayPhase == phase }

    // ---- clinical_data ---------------------------------------------------------------------

    fun parseClinicalData(json: String?): List<BankClinicalData> =
        decodeList(json, BankClinicalData.serializer()).filter { it.parameter.isNotBlank() }

    /** One table row per supplied value. Missing fields stay empty; no range or interpretation is derived. */
    fun clinicalRows(values: List<BankClinicalData>): List<List<String>> = values.map {
        listOf(
            it.parameter,
            listOfNotNull(it.observedValue?.takeIf(String::isNotBlank), it.unit?.takeIf(String::isNotBlank))
                .joinToString(" ").ifBlank { "—" },
            it.referenceRange?.takeIf(String::isNotBlank) ?: "—",
            it.interpretation?.takeIf(String::isNotBlank) ?: "—",
        )
    }

    // ---- references ------------------------------------------------------------------------

    fun parseReferences(json: String?): List<ReferenceItem> = runCatching {
        val array = BankJson.json.parseToJsonElement(json ?: "[]") as? JsonArray ?: return emptyList()
        array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            fun value(key: String): String? = (obj[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
            val title = value("title") ?: return@mapNotNull null
            ReferenceItem(
                title = title,
                organization = value("organization_or_author"),
                year = value("year"),
                url = value("url")?.takeIf(::isSafeWebUrl),
            )
        }
    }.getOrDefault(emptyList())

    /** Only absolute http/https URLs with a host and no embedded credentials or whitespace. */
    fun isSafeWebUrl(value: String?): Boolean {
        if (value.isNullOrBlank() || value.any { it.isWhitespace() || it.isISOControl() }) return false
        return runCatching {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
        }.getOrDefault(false)
    }

    // ---- media roles -----------------------------------------------------------------------

    private val beforeRoles = setOf(MediaRole.QUESTION_STIMULUS, MediaRole.OPTION_SUPPORT)
    private val afterRoles = setOf(MediaRole.ANSWER_EXPLANATION, MediaRole.REFERENCE)

    /**
     * The only valid role/phase pairs. Anything else (unknown role, mismatched phase such as an
     * explanation image marked BEFORE_ANSWER) is treated as unclassified and hidden.
     */
    fun isConsistent(role: String?, phase: String?): Boolean = when (role) {
        in beforeRoles -> phase == MediaDisplayPhase.BEFORE_ANSWER
        in afterRoles -> phase == MediaDisplayPhase.AFTER_ANSWER
        else -> false
    }

    /** Media to show in a given phase. Unclassified or inconsistent media is never returned. */
    fun visibleMedia(media: List<QuestionMediaEntity>, phase: String): List<QuestionMediaEntity> =
        media.filter { isConsistent(it.role, it.displayPhase) && it.displayPhase == phase }

    // ---- helpers ---------------------------------------------------------------------------

    private fun <T> decodeList(json: String?, item: kotlinx.serialization.KSerializer<T>): List<T> =
        if (json.isNullOrBlank()) emptyList()
        else runCatching { BankJson.json.decodeFromString(ListSerializer(item), json) }.getOrDefault(emptyList())
}
