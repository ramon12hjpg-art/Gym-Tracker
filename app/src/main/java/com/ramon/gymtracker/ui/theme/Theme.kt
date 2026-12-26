package com.ramon.gymtracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramon.gymtracker.data.model.BodyRegion
import com.ramon.gymtracker.data.model.MuscleGroup

// Paleta
val Background = Color(0xFF0B0B0D)
val Surface = Color(0xFF141417)
val SurfaceHigh = Color(0xFF1F1F24)
val SurfaceHighest = Color(0xFF2A2A31)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA0A0A8)
val Purple = Color(0xFFA78BFA)
val Green = Color(0xFF4ADE80)
val Blue = Color(0xFF60A5FA)
val Amber = Color(0xFFFBBF24)
val Red = Color(0xFFF87171)

/** Colores de los rangos por músculo (1.15.0), de Bronce a Heroico. */
val RankColors: List<Color> = listOf(
    Color(0xFFB0793F), // Bronce
    Color(0xFFB8BEC8), // Plata
    Color(0xFFE5B83B), // Oro
    Color(0xFF5ED3C4), // Platino
    Color(0xFF6AA8FF), // Diamante
    Color(0xFFF0506E), // Heroico
)

private val GymColorScheme = darkColorScheme(
    primary = Purple,
    onPrimary = Color(0xFF1A1033),
    primaryContainer = Color(0xFF3B2F63),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Green,
    onSecondary = Color(0xFF05250F),
    secondaryContainer = Color(0xFF1C4A2B),
    onSecondaryContainer = Color(0xFFC8F7D6),
    tertiary = Blue,
    onTertiary = Color(0xFF071B33),
    tertiaryContainer = Color(0xFF1D3A5F),
    onTertiaryContainer = Color(0xFFD6E7FF),
    background = Background,
    onBackground = TextPrimary,
    surface = Background,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Background,
    surfaceContainerLow = Surface,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    // Contorno con contraste de 3:1 sobre el fondo (accesibilidad, 1.16.0).
    outline = Color(0xFF636370),
    outlineVariant = Color(0xFF232329),
    error = Red,
    onError = Color(0xFF3B0A0A),
)

private val GymTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Estilo para números grandes de estadísticas. */
val StatNumberStyle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)

// Esquinas discretas: la app se apoya en listas y separadores, no en tarjetas muy redondeadas.
private val GymShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

fun MuscleGroup.color(): Color = when (region) {
    BodyRegion.UPPER -> Purple
    BodyRegion.LOWER -> Green
    BodyRegion.CORE -> Blue
    BodyRegion.CARDIO -> Amber
}

@Composable
fun GymTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GymColorScheme,
        typography = GymTypography,
        shapes = GymShapes,
        content = content,
    )
}
