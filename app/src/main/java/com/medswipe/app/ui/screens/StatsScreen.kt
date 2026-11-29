package com.medswipe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.data.repo.OverallStats
import com.medswipe.app.data.repo.QuizRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class StatsViewModel(repo: QuizRepository) : ViewModel() {
    /** All-time statistics from AnswerAttempt, VERIFIED questions only (staging never recorded). */
    val stats: StateFlow<OverallStats?> = repo.observeStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun StatsScreen(vm: StatsViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    MedSwipeScaffold(title = "Statistik", onBack = onBack) { padding ->
        val s = stats
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (s != null) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Seluruh waktu", style = MaterialTheme.typography.titleMedium)
                            Text("Dijawab: ${s.answered}")
                            Text("Benar: ${s.correct}")
                            Text("Salah: ${s.wrong}")
                            Text("Akurasi: ${if (s.answered == 0) "-" else percent(s.accuracy)}")
                        }
                    }
                }
                if (s.perCategory.isEmpty()) {
                    item { Text("Belum ada jawaban. Mulai latihan untuk melihat performa per kategori.") }
                } else {
                    item { Text("Per kategori", style = MaterialTheme.typography.titleMedium) }
                }
                items(s.perCategory, key = { it.categoryId }) { c ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(c.name, style = MaterialTheme.typography.titleSmall)
                            Text("${c.answered} dijawab · ${c.correct} benar · ${c.wrong} salah · ${percent(c.accuracy)}")
                        }
                    }
                }
                item {
                    Text(
                        "Statistik hanya menghitung soal terverifikasi pada sesi kuis. Soal dalam review tidak dihitung.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
