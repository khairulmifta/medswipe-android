package com.medswipe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.medswipe.app.data.db.AnswerStatus
import com.medswipe.app.data.db.SessionQuestionEntity
import com.medswipe.app.data.repo.QuizRepository
import com.medswipe.app.ui.components.QuestionMapGrid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResultViewModel(private val sessionId: Long, private val repo: QuizRepository) : ViewModel() {
    val items: StateFlow<List<SessionQuestionEntity>> =
        repo.observeSessionQuestions(sessionId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val error = MutableStateFlow<String?>(null)

    fun reviewWrong(onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.startReviewFromSession(sessionId) }
                .onSuccess(onStarted)
                .onFailure { error.value = it.message }
        }
    }
}

@Composable
fun ResultScreen(
    vm: ResultViewModel,
    onHome: () -> Unit,
    onOpenQuestion: (Int) -> Unit,
    onReviewStarted: (Long) -> Unit,
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val correct = items.count { it.latestStatus == AnswerStatus.CORRECT }
    val wrong = items.count { it.latestStatus == AnswerStatus.WRONG }
    val answered = correct + wrong
    MedSwipeScaffold(title = "Hasil sesi", onBack = onHome) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Benar $correct · Salah $wrong · Belum dijawab ${items.size - answered}", style = MaterialTheme.typography.titleMedium)
            Text("Akurasi: ${if (answered == 0) "-" else percent(correct.toDouble() / answered)}", style = MaterialTheme.typography.bodyLarge)
            Text("Ketuk nomor untuk melihat kembali soal.", style = MaterialTheme.typography.bodySmall)
            QuestionMapGrid(items, currentPosition = null, onTap = onOpenQuestion, modifier = Modifier.weight(1f, fill = false))
            if (wrong > 0) {
                Button(onClick = { vm.reviewWrong(onReviewStarted) }, modifier = Modifier.fillMaxWidth()) { Text("Ulangi kesalahan ($wrong)") }
            }
            OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("Kembali ke Home") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
