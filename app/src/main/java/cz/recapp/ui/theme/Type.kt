package cz.recapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Material 3 type scale (Roboto). Only the styles the design deviates from are overridden.
val Typography = Typography().let {
    it.copy(
        // Note card title (18/24 medium)
        titleMedium = it.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    )
}

// Recording timer: displayLarge with tabular digits so the width does not jump
val TimerStyle = TextStyle(
    fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = (-0.25).sp, fontFeatureSettings = "tnum"
)
