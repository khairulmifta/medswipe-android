package com.medswipe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.medswipe.app.ui.screens.CategoryScreen
import com.medswipe.app.ui.screens.CategoryViewModel
import com.medswipe.app.ui.screens.HomeScreen
import com.medswipe.app.ui.screens.HomeViewModel
import com.medswipe.app.ui.screens.QuizScreen
import com.medswipe.app.ui.screens.QuizViewModel
import com.medswipe.app.ui.screens.ResultScreen
import com.medswipe.app.ui.screens.ResultViewModel
import com.medswipe.app.ui.screens.SettingsScreen
import com.medswipe.app.ui.screens.SettingsViewModel
import com.medswipe.app.ui.screens.StagingAdminScreen
import com.medswipe.app.ui.screens.StagingListScreen
import com.medswipe.app.ui.screens.StagingListViewModel
import com.medswipe.app.ui.screens.StagingPreviewScreen
import com.medswipe.app.ui.screens.StagingPreviewViewModel
import com.medswipe.app.ui.screens.StatsScreen
import com.medswipe.app.ui.screens.StatsViewModel
import com.medswipe.app.ui.theme.MedSwipeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MedSwipeApp).container
        setContent {
            MedSwipeTheme {
                MedSwipeNavHost(container)
            }
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val CATEGORIES = "categories"
    const val QUIZ = "quiz/{sessionId}?position={position}"
    const val RESULT = "result/{sessionId}"
    const val STATS = "stats"
    const val STAGING = "staging"
    const val STAGING_ADMIN = "staging_admin"
    const val STAGING_PREVIEW = "staging_preview/{questionId}"
    const val SETTINGS = "settings"

    fun quiz(sessionId: Long, position: Int? = null) =
        if (position == null) "quiz/$sessionId" else "quiz/$sessionId?position=$position"
    fun result(sessionId: Long) = "result/$sessionId"
    fun stagingPreview(id: String) = "staging_preview/$id"
}

private fun NavHostController.openQuiz(sessionId: Long) {
    navigate(Routes.quiz(sessionId)) { popUpTo(Routes.HOME) }
}

@Composable
private fun MedSwipeNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val repo = container.repository
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(container) } })
            HomeScreen(
                vm = vm,
                onStart = { nav.navigate(Routes.CATEGORIES) },
                onResume = { nav.openQuiz(it) },
                onReviewStarted = { nav.openQuiz(it) },
                onStats = { nav.navigate(Routes.STATS) },
                onStaging = { nav.navigate(Routes.STAGING) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.CATEGORIES) {
            val vm: CategoryViewModel = viewModel(factory = viewModelFactory { initializer { CategoryViewModel(repo) } })
            CategoryScreen(vm, onBack = { nav.popBackStack() }, onSession = { nav.openQuiz(it) })
        }
        composable(
            Routes.QUIZ,
            arguments = listOf(
                navArgument("sessionId") { type = NavType.LongType },
                navArgument("position") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) { entry ->
            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
            val position = entry.arguments?.getInt("position")?.takeIf { it >= 0 }
            val vm: QuizViewModel = viewModel(
                key = "quiz-$sessionId-${position ?: "resume"}",
                factory = viewModelFactory { initializer { QuizViewModel(sessionId, position, repo, container.settings) } },
            )
            QuizScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onFinished = { id ->
                    nav.navigate(Routes.result(id)) { popUpTo(Routes.HOME) }
                },
            )
        }
        composable(Routes.RESULT, arguments = listOf(navArgument("sessionId") { type = NavType.LongType })) { entry ->
            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
            val vm: ResultViewModel = viewModel(
                key = "result-$sessionId",
                factory = viewModelFactory { initializer { ResultViewModel(sessionId, repo) } },
            )
            ResultScreen(
                vm = vm,
                onHome = { nav.popBackStack(Routes.HOME, inclusive = false) },
                onOpenQuestion = { pos -> nav.navigate(Routes.quiz(sessionId, pos)) },
                onReviewStarted = { nav.openQuiz(it) },
            )
        }
        composable(Routes.STATS) {
            val vm: StatsViewModel = viewModel(factory = viewModelFactory { initializer { StatsViewModel(repo) } })
            StatsScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.STAGING) {
            val vm: StagingListViewModel = viewModel(
                key = "staging-preview-list",
                factory = viewModelFactory { initializer { StagingListViewModel(repo, adminList = false) } },
            )
            StagingListScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onOpen = { nav.navigate(Routes.stagingPreview(it)) },
                onAdmin = { nav.navigate(Routes.STAGING_ADMIN) },
            )
        }
        composable(Routes.STAGING_ADMIN) {
            val vm: StagingListViewModel = viewModel(
                key = "staging-admin-list",
                factory = viewModelFactory { initializer { StagingListViewModel(repo, adminList = true) } },
            )
            StagingAdminScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.STAGING_PREVIEW, arguments = listOf(navArgument("questionId") { type = NavType.StringType })) { entry ->
            val id = entry.arguments?.getString("questionId").orEmpty()
            val vm: StagingPreviewViewModel = viewModel(
                key = "staging-$id",
                factory = viewModelFactory { initializer { StagingPreviewViewModel(id, repo) } },
            )
            StagingPreviewScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(container.settings) } })
            SettingsScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}
