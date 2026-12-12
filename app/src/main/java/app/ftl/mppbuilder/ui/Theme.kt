package app.ftl.mppbuilder.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E0FF),
    onPrimaryContainer = Color(0xFF16106E),
    secondary = Color(0xFF5B5B7C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E1FB),
    onSecondaryContainer = Color(0xFF181830),
    tertiary = Color(0xFF0B7A66),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC2F5E6),
    onTertiaryContainer = Color(0xFF00382D),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F4FF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFF6F4FF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE4E1EC),
    onSurfaceVariant = Color(0xFF47464F),
    outline = Color(0xFF787680),
    outlineVariant = Color(0xFFCBC8D6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF9FF),
    surfaceContainer = Color(0xFFEFEBFA),
    surfaceContainerHigh = Color(0xFFE9E5F5),
    surfaceContainerHighest = Color(0xFFE3DFF0)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val BaseType = Typography()
private val AppType = BaseType.copy(
    headlineMedium = BaseType.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = BaseType.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = BaseType.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = BaseType.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleSmall = BaseType.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = BaseType.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        shapes = AppShapes,
        typography = AppType,
        content = content
    )
}
