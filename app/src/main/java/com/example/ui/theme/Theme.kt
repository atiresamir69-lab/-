package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ScannerExtendedColors(
    val heroStart: Color,
    val heroEnd: Color,
    val printAction: Color,
    val pdfAction: Color,
    val successText: Color,
    val noticeBackground: Color,
    val noticeBorder: Color,
    val noticeText: Color,
    val subtleDeleteBg: Color,
    val subtleDeleteText: Color,
    val subtleDeleteBorder: Color,
    val cardBorder: Color,
    val secondaryActionBg: Color,
    val secondaryActionText: Color,
    val pageCanvasBg: Color,
)

private val LightExtendedColors = ScannerExtendedColors(
    heroStart = InkNavy,
    heroEnd = CobaltBlue,
    printAction = EmeraldPrint,
    pdfAction = CrimsonPdf,
    successText = EmeraldSuccess,
    noticeBackground = AmberNoticeBg,
    noticeBorder = AmberNoticeBorder,
    noticeText = AmberNoticeInk,
    subtleDeleteBg = RoseDeleteBg,
    subtleDeleteText = RoseDeleteInk,
    subtleDeleteBorder = RoseBorder,
    cardBorder = HairlineBorder,
    secondaryActionBg = SoftButtonBg,
    secondaryActionText = SoftButtonInk,
    pageCanvasBg = Color(0xFFF8FAFC),
)

private val DarkExtendedColors = ScannerExtendedColors(
    heroStart = Color(0xFF0F2C59),
    heroEnd = Color(0xFF1D4ED8),
    printAction = Color(0xFF0D9488),
    pdfAction = Color(0xFFEF4444),
    successText = Color(0xFF4ADE80),
    noticeBackground = DarkAmberBg,
    noticeBorder = DarkAmberBorder,
    noticeText = DarkAmberInk,
    subtleDeleteBg = DarkRoseBg,
    subtleDeleteText = DarkRoseInk,
    subtleDeleteBorder = Color(0xFF6B1D2F),
    cardBorder = DarkBorder,
    secondaryActionBg = DarkSurfaceVariant,
    secondaryActionText = Color(0xFFDBEAFE),
    pageCanvasBg = Color(0xFF0F172A),
)

val LocalScannerColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = CobaltBlue,
    onPrimary = PaperWhite,
    primaryContainer = SkyTint,
    onPrimaryContainer = DeepCobalt,
    secondary = EmeraldPrint,
    onSecondary = PaperWhite,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldPrint,
    background = SoftSlateBg,
    onBackground = InkText,
    surface = PaperWhite,
    onSurface = InkText,
    surfaceVariant = SoftSlateBg,
    onSurfaceVariant = MutedSlate,
    outline = HairlineBorder,
    error = CrimsonPdf,
    onError = PaperWhite,
)

private val DarkColorScheme = darkColorScheme(
    primary = LightCobalt,
    onPrimary = DarkSlateBg,
    primaryContainer = LightCobaltContainer,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF2DD4BF),
    onSecondary = DarkSlateBg,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFF99F6E4),
    background = DarkSlateBg,
    onBackground = DarkInkText,
    surface = DarkCardBg,
    onSurface = DarkInkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedText,
    outline = DarkBorder,
    error = Color(0xFFF87171),
    onError = DarkSlateBg,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun WorksheetScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalScannerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
