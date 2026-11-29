package com.medswipe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.medswipe.app.data.content.ContentRules
import com.medswipe.app.data.content.TableData

/**
 * Justified reading text with optional exact-phrase bolding (highlight_terms). An unambiguous
 * Markdown pipe table inside the text is drawn as real cells; any other text is shown unchanged.
 */
@Composable
fun RichTextContent(
    text: String,
    highlightTermsJson: String = "[]",
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    if (text.isBlank()) return
    val terms = remember(highlightTermsJson) { ContentRules.parseTerms(highlightTermsJson) }
    val parts = remember(text) { ContentRules.parseMarkdownTable(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (parts == null) {
            JustifiedText(text, terms, style)
        } else {
            if (parts.before.isNotBlank()) JustifiedText(parts.before, terms, style)
            QuestionDataTable(parts.table)
            if (parts.after.isNotBlank()) JustifiedText(parts.after, terms, style)
        }
    }
}

@Composable
private fun JustifiedText(text: String, terms: List<String>, style: TextStyle) {
    Text(highlighted(text, terms), style = style, textAlign = TextAlign.Justify)
}

/** Optional content_blocks for one phase. Blocks with no explicit display_phase are never shown. */
@Composable
fun StructuredContentBlocks(contentBlocksJson: String, displayPhase: String, highlightTermsJson: String = "[]") {
    val blocks = remember(contentBlocksJson, displayPhase) {
        ContentRules.blocksFor(ContentRules.parseBlocks(contentBlocksJson), displayPhase)
    }
    if (blocks.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block.type.lowercase()) {
                "paragraph" -> block.text?.let { RichTextContent(it, highlightTermsJson) }
                "table" -> {
                    block.caption?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    val table = TableData(block.headers, block.rows)
                    if (table.isWellFormed) {
                        QuestionDataTable(table)
                    } else {
                        // Malformed table data: show the supplied text as-is, never reconstruct cells.
                        block.text?.let { RichTextContent(it, highlightTermsJson) }
                    }
                }
                // Images are resolved only through the audited media manifest, never from blocks.
                else -> block.text?.let { RichTextContent(it, highlightTermsJson) }
            }
        }
    }
}

/** Clinical data table: shows only values, units, ranges and interpretations supplied in the record. */
@Composable
fun ClinicalDataInterpretation(clinicalDataJson: String, highlightTermsJson: String = "[]") {
    val values = remember(clinicalDataJson) { ContentRules.parseClinicalData(clinicalDataJson) }
    if (values.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Interpretasi Data Klinis", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        QuestionDataTable(
            TableData(
                headers = listOf("Parameter", "Nilai pada soal", "Nilai rujukan", "Interpretasi"),
                rows = ContentRules.clinicalRows(values),
            ),
        )
        values.mapNotNull { it.referenceNote?.takeIf(String::isNotBlank) }.distinct().forEach {
            RichTextContent(it, highlightTermsJson, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val CELL_WIDTH = 150.dp

/** A real grid: equal-width columns, visible 1dp separators, wrapped cells, horizontal scroll. */
@Composable
fun QuestionDataTable(table: TableData) {
    if (!table.isWellFormed) return
    val scroll = rememberScrollState()
    val separator = MaterialTheme.colorScheme.outlineVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, separator),
            color = separator, // shows through the 1dp gaps as grid lines
        ) {
            Column(Modifier.horizontalScroll(scroll), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                DataTableRow(table.headers, isHeader = true)
                table.rows.forEach { DataTableRow(it, isHeader = false) }
            }
        }
        if (table.headers.size > 2) {
            Text(
                "Geser tabel ke samping bila kolom terpotong",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DataTableRow(cells: List<String>, isHeader: Boolean) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        cells.forEach { cell ->
            Box(
                Modifier
                    .width(CELL_WIDTH)
                    .fillMaxHeight()
                    .background(if (isHeader) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    cell,
                    style = if (isHeader) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                    color = if (isHeader) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

private fun highlighted(text: String, terms: List<String>): AnnotatedString {
    val ranges = ContentRules.highlightRanges(text, terms)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return AnnotatedString.Builder(text).apply {
        ranges.forEach { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.start, it.end) }
    }.toAnnotatedString()
}
