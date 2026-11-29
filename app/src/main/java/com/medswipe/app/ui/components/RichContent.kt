package com.medswipe.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import com.medswipe.app.data.bank.BankClinicalData
import com.medswipe.app.data.bank.BankContentBlock
import com.medswipe.app.data.bank.BankJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

private data class InlineMatch(val start: Int, val end: Int)

private data class MarkdownTableParts(
    val before: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val after: String,
)

@Composable
fun RichTextContent(
    text: String,
    highlightTermsJson: String = "[]",
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    val terms = remember(highlightTermsJson) {
        runCatching {
            BankJson.json.decodeFromString(ListSerializer(String.serializer()), highlightTermsJson)
        }.getOrDefault(emptyList())
    }
    val table = remember(text) { parseMarkdownTable(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (table == null) {
            Text(
                highlightedText(text, terms),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Justify,
            )
        } else {
            if (table.before.isNotBlank()) {
                Text(highlightedText(table.before, terms), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Justify)
            }
            QuestionDataTable(table.headers, table.rows)
            if (table.after.isNotBlank()) {
                Text(highlightedText(table.after, terms), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Justify)
            }
        }
    }
}

@Composable
fun StructuredContentBlocks(
    contentBlocksJson: String,
    displayPhase: String,
    highlightTermsJson: String = "[]",
) {
    val blocks = remember(contentBlocksJson, displayPhase) {
        runCatching {
            BankJson.json.decodeFromString(ListSerializer(BankContentBlock.serializer()), contentBlocksJson)
        }.getOrDefault(emptyList())
            // Unassigned rich blocks are not shown, because a table/image may reveal an answer.
            .filter { it.displayPhase == displayPhase }
    }
    if (blocks.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block.type.lowercase()) {
                "paragraph" -> block.text?.let { RichTextContent(it, highlightTermsJson) }
                "table" -> if (block.headers.isNotEmpty() && block.rows.isNotEmpty() &&
                    block.rows.all { it.size == block.headers.size }) {
                    block.caption?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    QuestionDataTable(block.headers, block.rows)
                } else {
                    block.caption?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    block.rows.flatten().takeIf { it.isNotEmpty() }?.joinToString(" · ")?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Justify)
                    }
                }
                // Image blocks are resolved through the separate, audited media manifest.
                "image" -> block.caption?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
fun ClinicalDataInterpretation(clinicalDataJson: String) {
    val values = remember(clinicalDataJson) {
        runCatching {
            BankJson.json.decodeFromString(ListSerializer(BankClinicalData.serializer()), clinicalDataJson)
        }.getOrDefault(emptyList())
    }
    if (values.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Interpretasi Data Klinis", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        QuestionDataTable(
            headers = listOf("Parameter", "Nilai soal", "Nilai rujukan", "Interpretasi"),
            rows = values.map {
                listOf(
                    it.parameter,
                    listOfNotNull(it.observedValue, it.unit).joinToString(" ").ifBlank { "—" },
                    it.referenceRange ?: "—",
                    it.interpretation ?: "Tidak ditentukan",
                )
            },
        )
        values.mapNotNull { it.referenceNote?.takeIf(String::isNotBlank) }.distinct().forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Justify,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun QuestionDataTable(headers: List<String>, rows: List<List<String>>) {
    if (headers.isEmpty() || rows.isEmpty() || rows.any { it.size != headers.size }) return
    val scroll = rememberScrollState()
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.horizontalScroll(scroll).padding(1.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            DataTableRow(headers, isHeader = true)
            rows.forEach { row -> DataTableRow(row, isHeader = false) }
        }
    }
    Text("Geser tabel ke samping untuk melihat seluruh kolom", style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DataTableRow(cells: List<String>, isHeader: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        cells.forEach { cell ->
            Box(
                Modifier
                    .widthIn(min = 112.dp, max = 220.dp)
                    .background(if (isHeader) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                Text(
                    cell,
                    style = if (isHeader) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

private fun highlightedText(text: String, terms: List<String>): AnnotatedString {
    val matches = terms.filter { it.isNotBlank() }
        .flatMap { term ->
            Regex(Regex.escape(term), RegexOption.IGNORE_CASE).findAll(text).map {
                InlineMatch(it.range.first, it.range.last + 1)
            }.toList()
        }
        .sortedWith(compareBy<InlineMatch> { it.start }.thenByDescending { it.end - it.start })

    if (matches.isEmpty()) return AnnotatedString(text)
    val selected = mutableListOf<InlineMatch>()
    var end = 0
    matches.forEach { match ->
        if (match.start >= end) {
            selected += match
            end = match.end
        }
    }
    return AnnotatedString.Builder().apply {
        var cursor = 0
        selected.forEach { match ->
            append(text.substring(cursor, match.start))
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append(text.substring(match.start, match.end))
            pop()
            cursor = match.end
        }
        append(text.substring(cursor))
    }.toAnnotatedString()
}

private fun parseMarkdownTable(text: String): MarkdownTableParts? {
    val lines = text.lines()
    val separatorRegex = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")
    val separatorIndex = lines.indexOfFirst { separatorRegex.matches(it) }
    if (separatorIndex < 1) return null

    fun cells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

    val headers = cells(lines[separatorIndex - 1])
    if (headers.size < 2) return null
    val rows = mutableListOf<List<String>>()
    var index = separatorIndex + 1
    while (index < lines.size && lines[index].contains("|")) {
        val row = cells(lines[index])
        if (row.size != headers.size) break
        rows += row
        index++
    }
    if (rows.isEmpty()) return null
    return MarkdownTableParts(
        before = lines.take(separatorIndex - 1).joinToString("\n").trim(),
        headers = headers,
        rows = rows,
        after = lines.drop(index).joinToString("\n").trim(),
    )
}
