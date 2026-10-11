package cz.recapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cz.recapp.R

val Pangolin = FontFamily(Font(R.font.pangolin_regular, FontWeight.Normal))
val Sans = FontFamily.Default


object RecappTypography {
    val display = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.02).em
    )

    val noteTitle = TextStyle(
        fontFamily = Pangolin, fontWeight = FontWeight.Normal,
        fontSize = 23.sp, lineHeight = 29.sp
    )
    val noteBody = TextStyle(
        fontFamily = Pangolin, fontWeight = FontWeight.Normal,
        fontSize = 19.sp, lineHeight = 30.sp
    )
    val notePreview = TextStyle(
        fontFamily = Pangolin, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 23.sp
    )

    val ui = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 22.sp
    )
    val uiStrong = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp
    )
    val uiSmall = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp
    )
    val label = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.06.em
    )

    val timer = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Medium,
        fontSize = 44.sp, lineHeight = 48.sp, fontFeatureSettings = "tnum"
    )
    val timestamp = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"
    )
}

// Set of Material typography styles to start with
val Typography = Typography(
    headlineLarge = RecappTypography.display,
    titleLarge = RecappTypography.noteTitle,
    bodyLarge = RecappTypography.ui,
    bodyMedium = RecappTypography.uiSmall,
    bodySmall = RecappTypography.timestamp,
    labelLarge = RecappTypography.uiStrong,
    labelSmall = RecappTypography.label
    )