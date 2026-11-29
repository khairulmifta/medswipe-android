package com.medswipe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.data.db.QuizSessionEntity
import com.medswipe.app.data.repo.CategoryOption
import com.medswipe.app.data.repo.QuizRepository
import com.medswipe.app.ui.components.CategoryGlyph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoryUiState(
    val loading: Boolean = true,
    val options: List<CategoryOption> = emptyList(),
    /** Set when the chosen scope already has an active session: offer Lanjutkan / Mulai Ulang. */
    val pendingChoice: Pair<CategoryOption, QuizSessionEntity>? = null,
    val error: String? = null,
)

class CategoryViewModel(private val repo: QuizRepository) : ViewModel() {
    private val _state = MutableStateFlow(CategoryUiState())
    val state: StateFlow<CategoryUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.observeCategoryOptions().collect { options ->
                _state.update { it.copy(loading = false, options = options) }
            }
        }
    }

    fun choose(option: CategoryOption, onSession: (Long) -> Unit) {
        viewModelScope.launch {
            val active = repo.activeSession(option.code)
            if (active != null) _state.update { it.copy(pendingChoice = option to active) }
            else startNew(option, onSession)
        }
    }

    fun resume(onSession: (Long) -> Unit) {
        val choice = _state.value.pendingChoice ?: return
        _state.update { it.copy(pendingChoice = null) }
        onSession(choice.second.id)
    }

    fun restart(onSession: (Long) -> Unit) {
        val choice = _state.value.pendingChoice ?: return
        _state.update { it.copy(pendingChoice = null) }
        viewModelScope.launch { startNew(choice.first, onSession) }
    }

    fun dismiss() = _state.update { it.copy(pendingChoice = null) }

    private suspend fun startNew(option: CategoryOption, onSession: (Long) -> Unit) {
        runCatching { repo.startNormalSession(option.code) }
            .onSuccess(onSession)
            .onFailure { e -> _state.update { it.copy(error = e.message) } }
    }
}

@Composable
fun CategoryScreen(vm: CategoryViewModel, onBack: () -> Unit, onSession: (Long) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    MedSwipeScaffold(title = "Pilih mode", onBack = onBack) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.error?.let { err -> item { Text(err, color = MaterialTheme.colorScheme.error) } }
            items(state.options, key = { it.code ?: "ALL" }) { option ->
                val completed = option.isComplete
                Card(
                    onClick = { vm.choose(option, onSession) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (completed) Color(0xFFE3F2E8) else MaterialTheme.colorScheme.surface,
                        contentColor = if (completed) Color(0xFF174D2B) else MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryGlyph(option.code ?: "OTHER", Modifier.size(32.dp))
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(option.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (option.code == null) "${option.questionCount} soal dari seluruh kategori" else "${option.questionCount} soal",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (option.answeredCount > 0) {
                                Text(
                                    "${option.answeredCount}/${option.questionCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (completed) Color(0xFF176B38) else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (completed) {
                            Text("Selesai", style = MaterialTheme.typography.labelMedium, color = Color(0xFF176B38))
                        }
                    }
                }
            }
        }
    }
    state.pendingChoice?.let { (option, session) ->
        AlertDialog(
            onDismissRequest = vm::dismiss,
            title = { Text(option.name) },
            text = { Text("Ada sesi yang belum selesai (soal ${session.currentPosition + 1}). Mulai Ulang membuat sesi baru; riwayat lama tetap tersimpan.") },
            confirmButton = { TextButton(onClick = { vm.resume(onSession) }) { Text("Lanjutkan") } },
            dismissButton = { TextButton(onClick = { vm.restart(onSession) }) { Text("Mulai Ulang") } },
        )
    }
}
