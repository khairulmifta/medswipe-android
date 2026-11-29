package com.medswipe.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Dialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.QuestionMediaEntity
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.db.SessionQuestionEntity
import com.medswipe.app.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class OptionVisual { NEUTRAL, SELECTED_NEUTRAL, CORRECT, WRONG }

@Composable
fun OptionCard(
    key: String,
    text: String,
    visual: OptionVisual,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fb = LocalFeedbackColors.current
    val (container, content, border) = when (visual) {
        OptionVisual.NEUTRAL -> Triple(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.outlineVariant)
        OptionVisual.SELECTED_NEUTRAL -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, MaterialTheme.colorScheme.primary)
        OptionVisual.CORRECT -> Triple(fb.correctContainer, fb.onCorrectContainer, fb.correct)
        OptionVisual.WRONG -> Triple(fb.wrongContainer, fb.onWrongContainer, fb.wrong)
    }
    val stateLabel = when (visual) {
        OptionVisual.CORRECT -> ", jawaban benar"
        OptionVisual.WRONG -> ", pilihan salah"
        OptionVisual.SELECTED_NEUTRAL -> ", dipilih"
        OptionVisual.NEUTRAL -> ""
    }
    OutlinedCard(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Opsi $key: $text$stateLabel" },
        colors = CardDefaults.outlinedCardColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
        border = BorderStroke(if (visual == OptionVisual.NEUTRAL) 1.dp else 2.dp, border),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Text("$key.", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            when (visual) {
                OptionVisual.CORRECT -> Icon(Icons.Filled.Check, contentDescription = null, tint = fb.correct)
                OptionVisual.WRONG -> Icon(Icons.Filled.Close, contentDescription = null, tint = fb.wrong)
                else -> {}
            }
        }
    }
}

@Composable
fun FeedbackBanner(isCorrect: Boolean, modifier: Modifier = Modifier) {
    val fb = LocalFeedbackColors.current
    Surface(
        color = if (isCorrect) fb.correctContainer else fb.wrongContainer,
        contentColor = if (isCorrect) fb.onCorrectContainer else fb.onWrongContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (isCorrect) Icons.Filled.Check else Icons.Filled.Close, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isCorrect) "Benar" else "Salah", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun InfoCard(text: String, modifier: Modifier = Modifier, title: String? = null) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Question map: green = correct, red = wrong, grey = unanswered. Text marker for colour-blind users. */
@Composable
fun QuestionMapGrid(items: List<SessionQuestionEntity>, currentPosition: Int?, onTap: (Int) -> Unit, modifier: Modifier = Modifier) {
    val fb = LocalFeedbackColors.current
    LazyVerticalGrid(columns = GridCells.Adaptive(52.dp), modifier = modifier.heightIn(max = 420.dp)) {
        itemsIndexed(items) { index, sq ->
            val (bg, fg, mark, label) = when (sq.latestStatus) {
                AnswerStatus.CORRECT -> Quad(fb.correctContainer, fb.onCorrectContainer, "✓", "benar")
                AnswerStatus.WRONG -> Quad(fb.wrongContainer, fb.onWrongContainer, "✗", "salah")
                else -> Quad(fb.neutralContainer, MaterialTheme.colorScheme.onSurface, "–", "belum dijawab")
            }
            Surface(
                onClick = { onTap(index) },
                color = bg,
                contentColor = fg,
                shape = RoundedCornerShape(8.dp),
                border = if (index == currentPosition) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .padding(4.dp)
                    .size(48.dp)
                    .semantics { contentDescription = "Soal ${index + 1}, $label" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge)
                        Text(mark, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private data class Quad(val a: Color, val b: Color, val c: String, val d: String)

/**
 * Shows only media explicitly audited for the current answer phase.
 * Unknown/unclassified assets stay hidden instead of leaking a possible answer image.
 */
@Composable
fun QuestionMediaView(
    media: List<QuestionMediaEntity>,
    displayPhase: String,
    modifier: Modifier = Modifier,
) {
    val visibleMedia = media.filter {
        it.displayPhase == MediaDisplayPhase.BOTH || it.displayPhase == displayPhase
    }
    if (visibleMedia.isEmpty()) return

    val context = LocalContext.current
    var enlarged by remember { mutableStateOf<ImageBitmap?>(null) }
    var enlargedDescription by remember { mutableStateOf("") }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleMedia.forEach { m ->
            var bitmap by remember(m.assetPath) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(m.assetPath) {
                bitmap = withContext(Dispatchers.IO) { loadAssetBitmap(context, m.assetPath) }
            }
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = m.description ?: "Gambar soal ${m.mediaRef}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            enlarged = image
                            enlargedDescription = m.description ?: "Gambar soal ${m.mediaRef}"
                        },
                )
                Text("Ketuk gambar untuk memperbesar", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (!m.available) {
                Text("Gambar ${m.filename} tidak tersedia.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    enlarged?.let { image ->
        Dialog(
            onDismissRequest = { enlarged = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { enlarged = null },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = image,
                    contentDescription = enlargedDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Ketuk untuk menutup",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
                )
            }
        }
    }
}

internal fun loadAssetBitmap(context: Context, path: String, maxDim: Int = 2048): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}.getOrNull()
