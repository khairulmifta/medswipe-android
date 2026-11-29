package com.medswipe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.AppContainer
import com.medswipe.app.data.bank.ImportResult
import com.medswipe.app.data.db.QuizSessionEntity
import com.medswipe.app.ui.components.InfoCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ImportState {
    data object Loading : ImportState
    data class Ready(val verified: Int, val staging: Int) : ImportState
    data class Failed(val errors: List<String>) : ImportState
}

data class HomeUiState(
    val importState: ImportState = ImportState.Loading,
    val activeSession: QuizSessionEntity? = null,
    val wrongCount: Int = 0,
    val error: String? = null,
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val importState = MutableStateFlow<ImportState>(ImportState.Loading)
    private val error = MutableStateFlow<String?>(null)
    private val repo = container.repository

    init {
        viewModelScope.launch {
            importState.value = when (val r = container.importResult.await()) {
                is ImportResult.Success -> ImportState.Ready(r.verifiedPlayable, r.staging)
                is ImportResult.Failure -> ImportState.Failed(r.errors)
            }
        }
    }

    val state: StateFlow<HomeUiState> = combine(
        importState,
        repo.observeLatestActiveSession(),
        repo.observeHistoricalWrongCount(),
        error,
    ) { imp, active, wrong, err -> HomeUiState(imp, active, wrong, err) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun startReviewAllWrong(onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.startReviewOfAllWrong() }
                .onSuccess(onStarted)
                .onFailure { error.value = it.message }
        }
    }
}

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onStart: () -> Unit,
    onResume: (Long) -> Unit,
    onReviewStarted: (Long) -> Unit,
    onStats: () -> Unit,
    onStaging: () -> Unit,
    onSettings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("MedSwipe", style = MaterialTheme.typography.headlineLarge)
            Text("Latihan soal Ilmu Penyakit Dalam", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(4.dp))
            when (val imp = state.importState) {
                ImportState.Loading -> CircularProgressIndicator()
                is ImportState.Failed -> InfoCard(
                    title = "Bank soal tidak dapat dimuat",
                    text = imp.errors.take(5).joinToString("\n") +
                        if (imp.errors.size > 5) "\n…dan ${imp.errors.size - 5} masalah lain" else "",
                )
                is ImportState.Ready -> {
                    Text(
                        "${imp.verified} soal terverifikasi · ${imp.staging} soal dalam review",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val ready = imp.verified > 0
                    Button(onClick = onStart, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Mulai") }
                    state.activeSession?.let { s ->
                        Button(onClick = { onResume(s.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Lanjutkan sesi (soal ${s.currentPosition + 1})")
                        }
                    }
                    if (state.wrongCount > 0) {
                        OutlinedButton(onClick = { vm.startReviewAllWrong(onReviewStarted) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Ulangi kesalahan (${state.wrongCount})")
                        }
                    }
                    OutlinedButton(onClick = onStats, modifier = Modifier.fillMaxWidth()) { Text("Statistik") }
                    OutlinedButton(onClick = onStaging, modifier = Modifier.fillMaxWidth()) { Text("Soal Dalam Review (Preview Staging)") }
                }
            }
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Pengaturan") }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Alat belajar mandiri; bukan untuk diagnosis atau keputusan klinis pasien nyata.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
