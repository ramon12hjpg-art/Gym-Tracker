package com.ramon.gymtracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramon.gymtracker.data.model.BodyRegion
import com.ramon.gymtracker.data.model.MuscleGroup

// Paleta
val Background = Color(0xFF121110)
val Surface = Color(0xFF1B1A18)
val SurfaceHigh = Color(0xFF262421)
val SurfaceHighest = Color(0xFF322F2B)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFAAA49A)
val Purple = Color(0xFFA78BFA)
val Green = Color(0xFF4ADE80)
val Blue = Color(0xFF60A5FA)
val Amber = Color(0xFFFBBF24)
val Red = Color(0xFFF87171)

/** Figura anatómica: relleno de músculo sin color y contorno (grafito cálido, 1.18.0). */
val BodyFill = Color(0xFF34312D)
val BodyLine = Color(0xFF57524B)

/** Celdas del calendario de actividad: día sin entreno y día futuro (1.18.0). */
val CellEmpty = SurfaceHigh
val CellFuture = Surface

/** Escala de espacios (1.18.0). Usar estos valores en lugar de números sueltos en código nuevo. */
object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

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
    // Propuesta de identidad: el verde de acción es el único acento de marca.
    primary = Green,
    onPrimary = Color(0xFF05250F),
    primaryContainer = Color(0xFF1C3A26),
    onPrimaryContainer = Color(0xFFC8F7D6),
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
    outline = Color(0xFF6E685F),
    outlineVariant = Color(0xFF2A2825),
    error = Red,
    onError = Color(0xFF3B0A0A),
)

/** Letra condensada del sistema para títulos y números (propuesta de identidad; no se descarga nada). */
val Condensed = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))

private val GymTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 34.sp),
        headlineMedium = headlineMedium.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 30.sp),
        headlineSmall = headlineSmall.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 26.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Estilo para números grandes de estadísticas. */
val StatNumberStyle = TextStyle(fontFamily = Condensed, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp, fontFeatureSettings = "tnum")

/** Números medianos (series, listas) con cifras de ancho fijo. */
val NumericMediumStyle = TextStyle(fontFamily = Condensed, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, fontFeatureSettings = "tnum")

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
