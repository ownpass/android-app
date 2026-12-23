package io.github.ownpass.android.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ownpass.android.R

// Colours from the OwnPass brand kit.
val Green = Color(0xFF15B588)
val Navy = Color(0xFF00263E)
val Porcelain = Color(0xFFEEF0F3)
val Line = Color(0xFFD8DCE4)
val Muted = Color(0xFF586179)
val GreenDark = Color(0xFF11826D)
val GreenTint = Color(0xFFE0F4EE)
val Amber = Color(0xFF855F10)
val Red = Color(0xFFB3362B)

private val RedHatDisplay = FontFamily(Font(R.font.red_hat_display_bold, FontWeight.Bold))

private val RedHatText = FontFamily(
    Font(R.font.red_hat_text_regular),
    Font(R.font.red_hat_text_medium, FontWeight.Medium),
    Font(R.font.red_hat_text_bold, FontWeight.Bold),
)

val SourceCodePro = FontFamily(
    Font(R.font.source_code_pro_regular),
    Font(R.font.source_code_pro_medium, FontWeight.Medium),
)

/** Corners of buttons and other controls. */
val ControlShape = RoundedCornerShape(8.dp)
private val PanelShape = RoundedCornerShape(14.dp)

private val colors = lightColorScheme(
    primary = GreenDark,
    onPrimary = Color.White,
    primaryContainer = GreenTint,
    onPrimaryContainer = Navy,
    secondary = Navy,
    onSecondary = Color.White,
    secondaryContainer = GreenTint,
    onSecondaryContainer = Navy,
    background = Porcelain,
    onBackground = Navy,
    surface = Porcelain,
    onSurface = Navy,
    surfaceVariant = Porcelain,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Muted,
    outlineVariant = Line,
    error = Red,
    onError = Color.White,
)

private val shapes = Shapes(
    extraSmall = ControlShape,
    small = ControlShape,
    medium = PanelShape,
    large = PanelShape,
    extraLarge = PanelShape,
)

private fun typography(): Typography {
    val base = Typography()
    fun TextStyle.display() = copy(fontFamily = RedHatDisplay, fontWeight = FontWeight.Bold)
    fun TextStyle.text() = copy(fontFamily = RedHatText)
    return Typography(
        displayLarge = base.displayLarge.display(),
        displayMedium = base.displayMedium.display(),
        displaySmall = base.displaySmall.display(),
        headlineLarge = base.headlineLarge.display(),
        headlineMedium = base.headlineMedium.display(),
        headlineSmall = base.headlineSmall.display(),
        titleLarge = base.titleLarge.display(),
        titleMedium = base.titleMedium.text(),
        titleSmall = base.titleSmall.text(),
        bodyLarge = base.bodyLarge.text(),
        bodyMedium = base.bodyMedium.text(),
        bodySmall = base.bodySmall.text(),
        labelLarge = base.labelLarge.text(),
        labelMedium = base.labelMedium.text(),
        labelSmall = base.labelSmall.text(),
    )
}

@Composable
fun OwnPassTheme(background: Color = Porcelain, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography(), shapes = shapes) {
        Surface(color = background, contentColor = Navy, content = content)
    }
}
