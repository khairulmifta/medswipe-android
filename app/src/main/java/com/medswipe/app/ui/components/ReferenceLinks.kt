package com.medswipe.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.medswipe.app.data.content.ContentRules

/**
 * Citation title, organization/author and year below the explanation. "Buka Referensi" appears only
 * for validated http/https URLs and hands off to an external browser; the app itself stays offline.
 */
@Composable
fun ReferenceLinks(referencesJson: String) {
    val refs = remember(referencesJson) { ContentRules.parseReferences(referencesJson) }
    if (refs.isEmpty()) return
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Referensi", style = MaterialTheme.typography.titleSmall)
        refs.forEach { ref ->
            Text(ref.title, style = MaterialTheme.typography.bodyMedium)
            val source = listOfNotNull(ref.organization, ref.year).joinToString(" · ")
            if (source.isNotBlank()) {
                Text(source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val url = ref.url
            if (url != null && ContentRules.isSafeWebUrl(url)) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addCategory(Intent.CATEGORY_BROWSABLE)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            context.startActivity(intent)
                        } catch (e: ActivityNotFoundException) {
                            // No browser installed: nothing to open; the citation text remains visible.
                        }
                    },
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buka referensi ${ref.title} di browser" },
                ) { Text("Buka Referensi") }
            }
        }
    }
}
