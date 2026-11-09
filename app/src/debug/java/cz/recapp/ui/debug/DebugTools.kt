package cz.recapp.ui.debug

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

/** Debug-only entry points, the release source set has empty versions of these. */
const val DEBUG_ROUTE = "debug"

fun NavGraphBuilder.debugDestinations(onBack: () -> Unit, onReplayIntro: () -> Unit) {
    composable(DEBUG_ROUTE) { DebugScreen(onBack = onBack, onReplayIntro = onReplayIntro) }
}

@Composable
fun DebugToolsButton(onClick: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text("Debug tools")
    }
}
