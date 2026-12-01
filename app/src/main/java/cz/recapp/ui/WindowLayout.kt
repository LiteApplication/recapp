package cz.recapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration

/** Screens at least this wide (dp) get the tablet layout: tablets, unfolded foldables and phones held sideways. */
const val WIDE_SCREEN_DP = 600

/** True when the window is wide enough for the navigation rail and the two panes of the notes. */
val LocalIsWide = compositionLocalOf { false }

/** True when there is little height left, a phone held sideways: the screens drop their extra spacing. */
val LocalIsShort = compositionLocalOf { false }

@Composable
fun isWideWindow(): Boolean = LocalConfiguration.current.screenWidthDp >= WIDE_SCREEN_DP

@Composable
fun isShortWindow(): Boolean = LocalConfiguration.current.screenHeightDp < 480
