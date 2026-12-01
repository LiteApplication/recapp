
package cz.recapp.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import cz.recapp.ui.components.BottomBar
import cz.recapp.ui.components.SideRail
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavBackStackEntry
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
import cz.recapp.ui.haptics.Haptics
import cz.recapp.ui.haptics.LocalHaptics

private val EnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val TabRoutes = listOf("record", "notes")

private typealias NavScope = AnimatedContentTransitionScope<NavBackStackEntry>

/** Slide direction of the incoming screen: 1 enters from the right, -1 from the left. */
private fun NavScope.slideDirection(pop: Boolean): Int {
    val from = TabRoutes.indexOf(initialState.destination.route)
    val to = TabRoutes.indexOf(targetState.destination.route)
    return when {
        from >= 0 && to >= 0 -> if (to > from) 1 else -1
        pop -> -1
        else -> 1
    }
}

private fun NavScope.enter(pop: Boolean): EnterTransition {
    val direction = slideDirection(pop)
    return slideInHorizontally(tween(320, easing = EnterEasing)) { it / 4 * direction } +
        fadeIn(tween(320, easing = EnterEasing))
}

private fun NavScope.exit(pop: Boolean): ExitTransition {
    val direction = slideDirection(pop)
    return slideOutHorizontally(tween(200)) { -it / 4 * direction } + fadeOut(tween(200))
}

/** Lives outside of the screens, so it stays put while they slide. */
@Composable
private fun BoxScope.AnimatedBottomBar(visible: Boolean, selectedIndex: Int, onSelect: (Int) -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(250, easing = EnterEasing)) { it },
        exit = slideOutVertically(tween(180)) { it },
    ) {
        BottomBar(selectedIndex = selectedIndex, onSelect = onSelect)
    }
}

@Composable
fun RecappApp(openNotes: Boolean = false, onOpenNotesHandled: () -> Unit = {}) {
    val navController = rememberNavController()

    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = androidx.compose.runtime.remember { context.getSharedPreferences("recapp", 0) }
    val firstScreen = androidx.compose.runtime.remember { if (preferences.getBoolean("onboarded", false)) "record" else "onboarding" }
    val app = context.applicationContext as cz.recapp.RecappApp
    val haptics = androidx.compose.runtime.remember {
        Haptics.create(app, { preferences.getBoolean("haptics", true) }, { app.recorder.state.value.isRecording })
    }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    // A tap on the "transcription done" notification; the first-run intro is not interrupted
    androidx.compose.runtime.LaunchedEffect(openNotes) {
        if (openNotes) {
            if (navController.currentDestination?.route != "onboarding") {
                navController.navigate("notes") {
                    popUpTo("record") { inclusive = false }
                    launchSingleTop = true
                }
            }
            onOpenNotesHandled()
        }
    }
    val tabIndex = when (currentRoute) { "record" -> 0; "notes" -> 1; else -> -1 }
    val wide = isWideWindow()
    var searchRequested by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val onTabSelect = { index: Int ->
        if (index != tabIndex) {
            if (index == 1) navController.navigate("notes") { launchSingleTop = true }
            else navController.navigate("record") { popUpTo("record") { inclusive = false }; launchSingleTop = true }
        }
    }
    CompositionLocalProvider(LocalHaptics provides haptics, LocalIsWide provides wide, LocalIsShort provides isShortWindow()) {
    Row(Modifier.fillMaxSize()) {
    // Wide screens: the navigation sits on the left, next to the screens instead of over them
    AnimatedVisibility(visible = wide && tabIndex >= 0) {
        SideRail(
            selectedIndex = tabIndex.coerceAtLeast(0),
            onSelect = onTabSelect,
            // The search lives on the notes: go there first when on the recorder
            onSearch = { searchRequested = true; onTabSelect(1) },
        )
    }
    Box(
        Modifier.weight(1f).fillMaxSize().let {
            if (wide && tabIndex >= 0) it.consumeWindowInsets(NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)) else it
        }
    ) {
    NavHost(
        navController = navController,
        startDestination = firstScreen,
        enterTransition = { enter(pop = false) },
        exitTransition = { exit(pop = false) },
        popEnterTransition = { enter(pop = true) },
        popExitTransition = { exit(pop = true) }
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
                searchRequested = searchRequested,
                onSearchHandled = { searchRequested = false },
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
    AnimatedBottomBar(visible = tabIndex >= 0 && !wide, selectedIndex = tabIndex.coerceAtLeast(0), onSelect = onTabSelect)
    }
    }
    }
}
