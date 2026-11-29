package com.medswipe.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.QuestionMediaEntity
import com.medswipe.app.data.content.ContentRules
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
 * Shows only media whose audited role/phase pair matches [displayPhase] (see ContentRules.visibleMedia).
 * Unclassified or inconsistent media is never drawn, so an answer image cannot leak before submission.
 * Tap an image for a full-screen view with pinch-to-zoom.
 */
@Composable
fun QuestionMediaView(
    media: List<QuestionMediaEntity>,
    displayPhase: String,
    modifier: Modifier = Modifier,
    showHiddenNotice: Boolean = false,
) {
    val visibleMedia = remember(media, displayPhase) { ContentRules.visibleMedia(media, displayPhase) }
    val hiddenCount = media.count { !ContentRules.isConsistent(it.role, it.displayPhase) }
    if (visibleMedia.isEmpty() && !(showHiddenNotice && hiddenCount > 0)) return

    val context = LocalContext.current
    var enlarged by remember { mutableStateOf<Pair<ImageBitmap, String>?>(null) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleMedia.forEach { m ->
            val description = m.description ?: "Gambar soal ${m.mediaRef}"
            var bitmap by remember(m.assetPath) { mutableStateOf<ImageBitmap?>(null) }
            var failed by remember(m.assetPath) { mutableStateOf(false) }
            LaunchedEffect(m.assetPath) {
                bitmap = withContext(Dispatchers.IO) { loadAssetBitmap(context, m.assetPath) }
                failed = bitmap == null
            }
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = description,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Perbesar gambar") { enlarged = image to description },
                )
                Text(
                    "Ketuk gambar untuk memperbesar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!m.available || failed) {
                Text(
                    "Gambar ${m.filename} tidak tersedia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (showHiddenNotice && hiddenCount > 0) {
            Text(
                "$hiddenCount gambar belum diklasifikasi dan disembunyikan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    enlarged?.let { (image, description) ->
        ZoomableImageDialog(image, description, onDismiss = { enlarged = null })
    }
}

@Composable
private fun ZoomableImageDialog(image: ImageBitmap, description: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Image(
                bitmap = image,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(transform)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Tutup gambar", tint = Color.White)
            }
            Text(
                "Cubit untuk memperbesar",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(16.dp),
            )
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
