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
data class FinancialColors(
    val debit: Color,
    val credit: Color,
    val warning: Color,
    val info: Color,
    val goldAccent: Color,
    val goldSurface: Color,
    val subtleBorder: Color
)

val LocalFinancialColors = staticCompositionLocalOf {
    FinancialColors(
        debit = DebitGreenLight,
        credit = CreditCrimsonLight,
        warning = WarningAmberLight,
        info = InfoBlueLight,
        goldAccent = AntiqueGold,
        goldSurface = GoldContainer,
        subtleBorder = SubtleBorderLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = SovereignEmerald,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = AntiqueGold,
    onSecondary = Color.White,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = OnGoldContainer,
    tertiary = SlateTeal,
    onTertiary = Color.White,
    tertiaryContainer = SlateTealContainer,
    onTertiaryContainer = OnSlateTealContainer,
    background = WarmIvoryBackground,
    onBackground = InkPrimaryLight,
    surface = LedgerPaperWhite,
    onSurface = InkPrimaryLight,
    surfaceVariant = SoftSageSurface,
    onSurfaceVariant = InkSecondaryLight,
    outline = SubtleBorderLight,
    outlineVariant = Color(0xFFE5E9E3),
    error = CreditCrimsonLight,
    onError = Color.White,
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A)
)

private val DarkColorScheme = darkColorScheme(
    primary = MintEmeraldDark,
    onPrimary = OnEmeraldDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = WarmGoldDark,
    onSecondary = OnGoldDark,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = OnGoldContainerDark,
    tertiary = Color(0xFF81D4D4),
    onTertiary = Color(0xFF003737),
    tertiaryContainer = Color(0xFF1A4F50),
    onTertiaryContainer = Color(0xFFCDEEEE),
    background = ObsidianBackground,
    onBackground = InkPrimaryDark,
    surface = ObsidianSurface,
    onSurface = InkPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = InkSecondaryDark,
    outline = SubtleBorderDark,
    outlineVariant = Color(0xFF22302B),
    error = CreditCrimsonDark,
    onError = Color(0xFF55110E),
    errorContainer = Color(0xFF6E1A16),
    onErrorContainer = Color(0xFFFEE4E2)
)

private val LedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun KeToan99Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financialColors = if (darkTheme) {
        FinancialColors(
            debit = DebitGreenDark,
            credit = CreditCrimsonDark,
            warning = WarningAmberDark,
            info = InfoBlueDark,
            goldAccent = WarmGoldDark,
            goldSurface = GoldContainerDark,
            subtleBorder = SubtleBorderDark
        )
    } else {
        FinancialColors(
            debit = DebitGreenLight,
            credit = CreditCrimsonLight,
            warning = WarningAmberLight,
            info = InfoBlueLight,
            goldAccent = AntiqueGold,
            goldSurface = GoldContainer,
            subtleBorder = SubtleBorderLight
        )
    }

    CompositionLocalProvider(LocalFinancialColors provides financialColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = LedgerShapes,
            content = content
        )
    }
}
