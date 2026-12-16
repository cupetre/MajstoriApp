package mk.rapportino.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// "Workshop" look from the design canvas: dark ink on warm paper, one safety-orange accent.
// High contrast and big type because it is used outdoors, in sunlight, with gloves.
object Palette {
    val Ink = Color(0xFF16181A)
    val Paper = Color(0xFFF4F1EA)
    val Card = Color(0xFFFFFFFF)
    val Muted = Color(0xFF52525B)
    val Line = Color(0xFFD6D3CB)
    val Divider = Color(0xFFE4E1D8)
    val Chip = Color(0xFFE7E5DE)
    val Accent = Color(0xFFC2410C)
    val AccentDim = Color(0xFF9A3412)
    val AccentSoft = Color(0xFFFED7AA)
    val WarnBg = Color(0xFFFEF3C7)
    val WarnBorder = Color(0xFFD97706)
    val WarnText = Color(0xFF92400E)
    val Error = Color(0xFFB91C1C)
    val OkBg = Color(0xFFDCFCE7)
    val OkText = Color(0xFF166534)
    val Ok = Color(0xFF15803D)
    val Link = Color(0xFF1D4ED8)
    val Night = Color(0xFF26292D)
    val NightMuted = Color(0xFFA1A1AA)
    val Level = Color(0xFFFB923C)
    val RecDot = Color(0xFFF87171)
    val NightText = Color(0xFFD4D4D8)
}

private val colors = lightColorScheme(
    primary = Palette.Accent,
    onPrimary = Color.White,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    onSurfaceVariant = Palette.Muted,
    outline = Palette.Line,
    error = Palette.Error,
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun RapportinoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type, content = content)
}
