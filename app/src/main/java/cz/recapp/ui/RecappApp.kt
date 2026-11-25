
package cz.recapp.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

import cz.recapp.ui.record.RecordScreen
import cz.recapp.ui.notes.NotesScreen
import cz.recapp.ui.notes.NoteDetailScreen
import cz.recapp.ui.settings.LicensesScreen
import cz.recapp.ui.settings.SettingsScreen
import cz.recapp.ui.debug.DEBUG_ROUTE
import cz.recapp.ui.debug.debugDestinations

@Composable
fun RecappApp() {
    val navController = rememberNavController()

    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = androidx.compose.runtime.remember { context.getSharedPreferences("recapp", 0) }
    val firstScreen = androidx.compose.runtime.remember { if (preferences.getBoolean("onboarded", false)) "record" else "onboarding" }
    NavHost(
        navController = navController,
        startDestination = firstScreen
    ) {

        composable("onboarding") {
            OnboardingScreen { download ->
                preferences.edit().putBoolean("onboarded", true).apply()
                navController.navigate("record") { popUpTo("onboarding") { inclusive = true } }
                if (download) navController.navigate("settings")
            }
        }
        composable("record") {
            RecordScreen(
                onNotesClick = {
                    navController.navigate("notes") {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable("notes") {
            NotesScreen(
                onRecordClick = {
                    navController.navigate("record") {
                        popUpTo("record") {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                },
                onNoteClick = { noteId ->
                    navController.navigate("detail/$noteId")
                },
                onSettingsClick = {
                    navController.navigate("settings")
                }
            )
        }

        composable("detail/{noteId}") { entry ->
            val noteId = entry.arguments
                ?.getString("noteId")
                ?.toLongOrNull()

            if (noteId != null) {
                NoteDetailScreen(
                    noteId = noteId,
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable("settings") {
            SettingsScreen(
                onBack = {
                    navController.popBackStack()
                },
                onDebugClick = { navController.navigate(DEBUG_ROUTE) },
                onLicensesClick = { navController.navigate("licenses") }
            )
        }

        composable("licenses") {
            LicensesScreen(onBack = { navController.popBackStack() })
        }

        // Only does something in debug builds
        debugDestinations(
            onBack = { navController.popBackStack() },
            onReplayIntro = { navController.navigate("onboarding") }
        )
    }
}
