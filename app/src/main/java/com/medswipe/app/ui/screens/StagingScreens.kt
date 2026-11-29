package com.medswipe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.Taxonomy
import com.medswipe.app.data.bank.VerificationStatus
import com.medswipe.app.data.db.QuestionEntity
import com.medswipe.app.data.repo.QuestionWithMedia
import com.medswipe.app.data.repo.QuizRepository
import com.medswipe.app.ui.components.InfoCard
import com.medswipe.app.ui.components.OptionCard
import com.medswipe.app.ui.components.OptionVisual
import com.medswipe.app.ui.components.QuestionMediaView
import com.medswipe.app.ui.components.RichTextContent
import com.medswipe.app.data.db.MediaDisplayPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val STAGING_NOTICE = "Kunci jawaban masih dalam proses verifikasi; soal ini tidak dihitung dalam statistik."

class StagingListViewModel(private val repo: QuizRepository, private val adminList: Boolean) : ViewModel() {
    private val _items = MutableStateFlow<List<QuestionEntity>?>(null)
    val items: StateFlow<List<QuestionEntity>?> = _items.asStateFlow()

    init {
        viewModelScope.launch {
            _items.value = if (adminList) repo.allStagingQuestions() else repo.previewStagingQuestions()
        }
    }
}

@Composable
fun StagingListScreen(vm: StagingListViewModel, onBack: () -> Unit, onOpen: (String) -> Unit, onAdmin: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    MedSwipeScaffold(
        title = "Soal Dalam Review",
        onBack = onBack,
        actions = { TextButton(onClick = onAdmin) { Text("Daftar review") } },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                InfoCard(
                    title = "Preview Staging",
                    text = "Soal di sini belum terverifikasi. Anda dapat membaca dan berlatih, tetapi tidak ada penilaian benar/salah. $STAGING_NOTICE",
                )
            }
            val list = items
            if (list != null) {
                item { Text("${list.size} soal dapat dipratinjau", style = MaterialTheme.typography.labelLarge) }
                items(list, key = { it.id }) { q ->
                    Card(onClick = { onOpen(q.id) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${q.id} · ${Taxonomy.nameOf(q.categoryId)}", style = MaterialTheme.typography.labelMedium)
                            Text(VerificationStatus.label(q.verificationStatus), style = MaterialTheme.typography.labelSmall)
                            Text(q.stem.take(160) + if (q.stem.length > 160) "…" else "", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Admin/review list: every staging record incl. hidden ones; metadata only. */
@Composable
fun StagingAdminScreen(vm: StagingListViewModel, onBack: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    MedSwipeScaffold(title = "Daftar review (admin)", onBack = onBack) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val list = items.orEmpty()
            item {
                val hidden = list.count { !it.previewVisible }
                Text("${list.size} soal staging · $hidden disembunyikan dari preview", style = MaterialTheme.typography.labelLarge)
            }
            items(list, key = { it.id }) { q ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "${q.id} · hal. ${q.sourcePage} · no. ${q.sourceQuestionNumber ?: "-"} · ${q.categoryId}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            "${q.verificationStatus} · ${if (q.previewVisible) "tampil di preview" else "DISEMBUNYIKAN"}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        q.reviewNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

class StagingPreviewViewModel(questionId: String, repo: QuizRepository) : ViewModel() {
    private val _question = MutableStateFlow<QuestionWithMedia?>(null)
    val question: StateFlow<QuestionWithMedia?> = _question.asStateFlow()
    private val _missing = MutableStateFlow(false)
    val missing: StateFlow<Boolean> = _missing.asStateFlow()

    init {
        viewModelScope.launch {
            val q = repo.previewQuestion(questionId)
            _question.value = q
            _missing.value = q == null
        }
    }
}

/**
 * Staging preview: stem + options only. Selecting an option NEVER reveals correctness or a key,
 * and nothing is written to sessions, attempts or statistics.
 */
@Composable
fun StagingPreviewScreen(vm: StagingPreviewViewModel, onBack: () -> Unit) {
    val current by vm.question.collectAsStateWithLifecycle()
    val missing by vm.missing.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    MedSwipeScaffold(title = "Preview Staging", onBack = onBack) { padding ->
        val cq = current
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (missing) {
                Text("Soal ini tidak tersedia untuk preview.")
            } else if (cq != null) {
                val q = cq.question
                Text("${q.id} · ${VerificationStatus.label(q.verificationStatus)}", style = MaterialTheme.typography.labelLarge)
                RichTextContent(q.stem, style = MaterialTheme.typography.bodyLarge)
                // Staging is never answered here, so only audited question-phase media is shown.
                QuestionMediaView(cq.media, displayPhase = MediaDisplayPhase.BEFORE_ANSWER, showHiddenNotice = true)
                OPTION_KEYS.forEach { key ->
                    OptionCard(
                        key = key,
                        text = q.option(key),
                        visual = if (key == selected) OptionVisual.SELECTED_NEUTRAL else OptionVisual.NEUTRAL,
                        enabled = true,
                        onClick = { selected = key },
                    )
                }
                if (selected != null) InfoCard(text = STAGING_NOTICE)
            }
        }
    }
}
