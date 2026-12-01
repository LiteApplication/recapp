package cz.recapp.ui.components

import cz.recapp.ui.LocalIsWide
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Frame of the two main screens: top bar, bottom navigation bar and an optional floating button. */
@Composable
fun MainScreen(
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    selectedTab: Int = 0,
    onTabSelected: (Int) -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = topBar,
        // The real bar is drawn once above the NavHost (RecappApp), this invisible copy only reserves its space
        bottomBar = { if (!LocalIsWide.current) Box(Modifier.alpha(0f).clearAndSetSemantics {}) { BottomBar(selectedIndex = selectedTab) } },
        floatingActionButton = floatingActionButton,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            content = content,
        )
    }
}
