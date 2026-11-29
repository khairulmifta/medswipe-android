package com.medswipe.app.ui.components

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private data class ReferenceItem(
    val title: String,
    val organization: String?,
    val year: String?,
    val url: String?,
)

@Composable
fun ReferenceLinks(referencesJson: String) {
    val refs = remember(referencesJson) {
        runCatching {
            val array = Json.parseToJsonElement(referencesJson) as? JsonArray ?: JsonArray(emptyList())
            array.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                fun value(key: String): String? = obj[key]?.jsonPrimitive?.contentOrNull
                val title = value("title")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                ReferenceItem(
                    title = title,
                    organization = value("organization_or_author"),
                    year = value("year"),
                    url = value("url")?.takeIf(::isSafeWebUrl),
                )
            }
        }.getOrDefault(emptyList())
    }
    if (refs.isEmpty()) return
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Referensi", style = MaterialTheme.typography.titleSmall)
        refs.forEach { ref ->
            val source = listOfNotNull(ref.organization, ref.year).joinToString(" · ")
            Text(
                if (source.isBlank()) ref.title else "${ref.title}\n$source",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Justify,
            )
            ref.url?.let { url ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addCategory(Intent.CATEGORY_BROWSABLE)
                            })
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Buka Referensi")
                }
            }
        }
    }
}

private fun isSafeWebUrl(value: String): Boolean = runCatching {
    val uri = Uri.parse(value)
    (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()
}.getOrDefault(false)
