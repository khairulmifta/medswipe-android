package com.medswipe.app.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.data.bank.OPTION_KEYS
import com.medswipe.app.data.bank.Taxonomy
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.ModeType
import com.medswipe.app.data.db.MediaDisplayPhase
import com.medswipe.app.data.db.SessionQuestionEntity
import com.medswipe.app.data.db.SessionStatus
import com.medswipe.app.data.prefs.AppSettings
import com.medswipe.app.data.prefs.SettingsRepository
import com.medswipe.app.data.repo.QuestionWithMedia
import com.medswipe.app.data.repo.QuizRepository
import com.medswipe.app.ui.components.ClinicalDataInterpretation
import com.medswipe.app.ui.components.FeedbackBanner
import com.medswipe.app.ui.components.OptionCard
import com.medswipe.app.ui.components.OptionVisual
import com.medswipe.app.ui.components.ReferenceLinks
import com.medswipe.app.ui.components.RichTextContent
import com.medswipe.app.ui.components.StructuredContentBlocks
import com.medswipe.app.ui.components.QuestionMapGrid
import com.medswipe.app.ui.components.QuestionMediaView
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuizUiState(
    val loading: Boolean = true,
    val modeType: String = ModeType.NORMAL,
    val title: String = "",
    val items: List<SessionQuestionEntity> = emptyList(),
    val position: Int = 0,
    val current: QuestionWithMedia? = null,
    val sessionCompleted: Boolean = false,
    val error: String? = null,
) {
    val currentItem: SessionQuestionEntity? get() = items.getOrNull(position)
    val answered: Boolean get() = currentItem?.latestStatus?.let { it != AnswerStatus.UNANSWERED } == true
    val answeredCount: Int get() = items.count { it.latestStatus != AnswerStatus.UNANSWERED }
}

sealed interface QuizEvent {
    data object WrongAnswer : QuizEvent
    data class Finished(val sessionId: Long) : QuizEvent
}

class QuizViewModel(
    private val sessionId: Long,
    startPosition: Int?,
    private val repo: QuizRepository,
    settingsRepo: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(QuizUiState())
    val state: StateFlow<QuizUiState> = _state.asStateFlow()
    private val _events = Channel<QuizEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private var shownAt = SystemClock.elapsedRealtime()
    private var submitting = false

    init {
        viewModelScope.launch {
            val session = repo.session(sessionId)
            if (session == null) {
                _state.update { it.copy(loading = false, error = "Sesi tidak ditemukan.") }
                return@launch
            }
            val items = repo.sessionQuestions(sessionId)
            val title = when {
                session.modeType == ModeType.REVIEW_WRONG -> "Ulangi kesalahan"
                session.categoryId == null -> "Mode Gabungan"
                else -> Taxonomy.nameOf(session.categoryId)
            }
            val pos = (startPosition ?: session.currentPosition).coerceIn(0, (items.size - 1).coerceAtLeast(0))
            _state.update {
                it.copy(
                    loading = false,
                    modeType = session.modeType,
                    title = title,
                    items = items,
                    sessionCompleted = session.status == SessionStatus.COMPLETED,
                )
            }
            show(pos)
        }
    }

    private suspend fun show(position: Int) {
        val item = _state.value.items.getOrNull(position) ?: return
        val q = repo.question(item.questionId)
        _state.update { it.copy(position = position, current = q) }
        shownAt = SystemClock.elapsedRealtime()
        if (!_state.value.sessionCompleted) repo.setPosition(sessionId, position)
    }

    fun select(option: String) {
        val s = _state.value
        val item = s.currentItem ?: return
        if (s.answered || submitting || s.sessionCompleted) return // locked after one answer
        submitting = true
        viewModelScope.launch {
            try {
                val outcome = repo.submitAnswer(sessionId, item.questionId, option, SystemClock.elapsedRealtime() - shownAt)
                val updated = item.copy(
                    latestStatus = if (outcome.isCorrect) AnswerStatus.CORRECT else AnswerStatus.WRONG,
                    latestSelectedOption = option,
                    answeredAt = System.currentTimeMillis(),
                )
                _state.update { st -> st.copy(items = st.items.map { if (it.id == item.id) updated else it }) }
                if (!outcome.isCorrect) _events.send(QuizEvent.WrongAnswer)
                if (settings.value.autoNext && outcome.isCorrect) {
                    delay(AUTO_NEXT_DELAY_MS)
                    if (_state.value.position == s.position) next()
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
            } finally {
                submitting = false
            }
        }
    }

    /** Navigate to the previous question without submitting another attempt. */
    fun previous() {
        val previousPosition = _state.value.position - 1
        if (previousPosition >= 0) {
            viewModelScope.launch { show(previousPosition) }
        }
    }

    /** Lanjut: next question; at the end jump to the first unanswered, else finish the session. */
    fun next() {
        val s = _state.value
        viewModelScope.launch {
            when {
                s.position < s.items.lastIndex -> show(s.position + 1)
                else -> {
                    val firstOpen = s.items.indexOfFirst { it.latestStatus == AnswerStatus.UNANSWERED }
                    if (firstOpen >= 0 && !s.sessionCompleted) show(firstOpen) else finish()
                }
            }
        }
    }

    fun jumpTo(position: Int) {
        viewModelScope.launch { show(position) }
    }

    fun finish() {
        viewModelScope.launch {
            if (!_state.value.sessionCompleted) repo.completeSession(sessionId)
            _events.send(QuizEvent.Finished(sessionId))
        }
    }

    private companion object {
        const val AUTO_NEXT_DELAY_MS = 1500L
    }
}

@Composable
fun QuizScreen(vm: QuizViewModel, onBack: () -> Unit, onFinished: (Long) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var showMap by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                // Short haptic on wrong answers when enabled; visual feedback is always shown.
                QuizEvent.WrongAnswer -> if (settings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                is QuizEvent.Finished -> onFinished(event.sessionId)
            }
        }
    }

    MedSwipeScaffold(
        title = state.title,
        onBack = onBack,
        actions = {
            IconButton(
                onClick = vm::previous,
                enabled = state.position > 0 && !state.loading,
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Soal sebelumnya")
            }
            TextButton(onClick = { showMap = true }) { Text("Peta soal") }
        },
        bottomBar = {
            if (!state.loading && state.items.isNotEmpty()) {
                QuizActionBar(
                    finishLabel = if (state.sessionCompleted) "Hasil" else "Selesai",
                    nextEnabled = state.answered,
                    onFinish = { confirmFinish = true },
                    onNext = vm::next,
                )
            }
        },
    ) { padding ->
        when {
            state.loading -> CircularProgressIndicator(Modifier.padding(padding).padding(24.dp))
            state.error != null && state.current == null -> Text(state.error.orEmpty(), Modifier.padding(padding).padding(24.dp))
            else -> QuizBody(state, Modifier.padding(padding), vm::select)
        }
    }

    if (showMap) {
        AlertDialog(
            onDismissRequest = { showMap = false },
            title = { Text("Peta soal") },
            text = {
                Column {
                    Text("✓ hijau = benar · ✗ merah = salah · – abu-abu = belum dijawab", style = MaterialTheme.typography.bodySmall)
                    QuestionMapGrid(state.items, state.position, onTap = { vm.jumpTo(it); showMap = false })
                }
            },
            confirmButton = { TextButton(onClick = { showMap = false }) { Text("Tutup") } },
        )
    }
    if (confirmFinish) {
        val open = state.items.size - state.answeredCount
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(if (state.sessionCompleted) "Lihat hasil" else "Selesaikan sesi?") },
            text = { if (open > 0 && !state.sessionCompleted) Text("$open soal belum dijawab dan akan dihitung sebagai belum dijawab.") },
            confirmButton = { TextButton(onClick = { confirmFinish = false; vm.finish() }) { Text("Ya") } },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun QuizBody(state: QuizUiState, modifier: Modifier, onSelect: (String) -> Unit) {
    val current = state.current ?: return
    val q = current.question
    val item = state.currentItem ?: return
    val selected = item.latestSelectedOption
    val answered = state.answered
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LinearProgressIndicator(
            progress = { if (state.items.isEmpty()) 0f else state.answeredCount.toFloat() / state.items.size },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Soal ${state.position + 1} dari ${state.items.size} · ${Taxonomy.nameOf(q.categoryId)}",
            style = MaterialTheme.typography.labelLarge,
        )
        RichTextContent(q.stem, q.highlightTermsJson, style = MaterialTheme.typography.bodyLarge)
        StructuredContentBlocks(
            contentBlocksJson = q.contentBlocksJson,
            displayPhase = MediaDisplayPhase.BEFORE_ANSWER,
            highlightTermsJson = q.highlightTermsJson,
        )
        QuestionMediaView(current.media, displayPhase = MediaDisplayPhase.BEFORE_ANSWER)
        OPTION_KEYS.forEach { key ->
            val visual = when {
                !answered -> OptionVisual.NEUTRAL
                key == q.correctOption -> OptionVisual.CORRECT
                key == selected -> OptionVisual.WRONG
                else -> OptionVisual.NEUTRAL
            }
            OptionCard(key, q.option(key), visual, enabled = !answered && !state.sessionCompleted, onClick = { onSelect(key) })
        }
        if (answered) {
            val isCorrect = item.latestStatus == AnswerStatus.CORRECT
            FeedbackBanner(isCorrect)
            if (!isCorrect) Text("Jawaban benar: ${q.correctOption}", fontWeight = FontWeight.Bold)
            q.explanation?.let {
                Text("Pembahasan", style = MaterialTheme.typography.titleMedium)
                RichTextContent(it, q.highlightTermsJson)
            }
            StructuredContentBlocks(
                contentBlocksJson = q.contentBlocksJson,
                displayPhase = MediaDisplayPhase.AFTER_ANSWER,
                highlightTermsJson = q.highlightTermsJson,
            )
            ClinicalDataInterpretation(q.clinicalDataJson, q.highlightTermsJson)
            QuestionMediaView(current.media, displayPhase = MediaDisplayPhase.AFTER_ANSWER)
            ReferenceLinks(q.referencesJson)
            if (!isCorrect) {
                HorizontalDivider()
                Text("Alasan per opsi", style = MaterialTheme.typography.titleMedium)
                OPTION_KEYS.forEach { key ->
                    q.optionExplanation(key)?.let { RichTextContent("$key. $it", q.highlightTermsJson) }
                }
            }
        } else if (state.sessionCompleted) {
            Text("Soal ini tidak dijawab pada sesi tersebut.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * SELESAI / LANJUT: equal-width, >= 56dp tall. The Scaffold bottomBar slot does not consume insets, so
 * the navigation-bar inset (gesture pill or 3-button bar, bottom and side in landscape) is applied
 * exactly once, here. Scaffold then pads the content by this bar's measured height, so nothing overlaps.
 * The bar has no fixed height, so large font scales or long labels grow it instead of clipping.
 */
@Composable
private fun QuizActionBar(finishLabel: String, nextEnabled: Boolean, onFinish: () -> Unit, onNext: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onFinish, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Text(finishLabel.uppercase(), textAlign = TextAlign.Center)
            }
            Button(onClick = onNext, enabled = nextEnabled, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Text("LANJUT", textAlign = TextAlign.Center)
            }
        }
    }
}
