package cz.recapp.ui.debug

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder

/** Release builds ship no debug tools: the real implementation lives in the debug source set. */
const val DEBUG_ROUTE = "debug"

fun NavGraphBuilder.debugDestinations(onBack: () -> Unit, onReplayIntro: () -> Unit) = Unit

@Composable
fun DebugToolsButton(onClick: () -> Unit) = Unit
