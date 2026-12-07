package com.ali.swipeclean

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tokens from the Google Stitch "Sunlit Pixel" design system
object C {
    val ink = Color(0xFF271814)
    val bg = Color(0xFFFFF8F6)
    val white = Color(0xFFFFFFFF)
    val low = Color(0xFFFFF1ED)
    val container = Color(0xFFFFE9E3)
    val high = Color(0xFFFEE2DA)
    val variant = Color(0xFF5A4139)
    val outline = Color(0xFFE3BFB4)
    val primary = Color(0xFFAA3000)
    val soft = Color(0xFFFFDBD0)
    val onSoft = Color(0xFF3A0B00)
    val keep = Color(0xFF006C53)
    val keepBox = Color(0xFF95F1D0)
    val onKeepBox = Color(0xFF00382A)
    val delete = Color(0xFFB70A3F)
    val deleteBox = Color(0xFFFFDADC)
    val onDeleteBox = Color(0xFF400010)
    val streak = Color(0xFFB45309)
    val streakBox = Color(0xFFFEF3C7)
    val onStreakBox = Color(0xFF78350F)
    val dark = Color(0xFF1E100C)
    val darkBox = Color(0xFF2B1C17)
    val darkHigh = Color(0xFF362621)
    val onDark = Color(0xFFF8DDD5)
    val onDarkVariant = Color(0xFFE3BFB4)
    val darkPrimary = Color(0xFFFFB59E)
    val onDarkPrimary = Color(0xFF5E1700)
}

private val outfit = FontFamily(
    Font(R.font.outfit_bold, FontWeight.Bold),
    Font(R.font.outfit_extrabold, FontWeight.ExtraBold)
)
private val jakarta = FontFamily(
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_bold, FontWeight.Bold)
)
private val jetbrains = FontFamily(Font(R.font.mono_semibold, FontWeight.SemiBold))

private fun style(f: FontFamily, size: Int, line: Int, w: FontWeight) =
    TextStyle(fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = w)

object T {
    val display = style(outfit, 32, 36, FontWeight.ExtraBold)
    val headline = style(outfit, 22, 28, FontWeight.Bold)
    val headlineSm = style(outfit, 18, 24, FontWeight.Bold)
    val title = style(jakarta, 16, 22, FontWeight.Bold)
    val bodyLg = style(jakarta, 16, 24, FontWeight.Medium)
    val body = style(jakarta, 14, 20, FontWeight.Medium)
    val labelLg = style(jakarta, 15, 20, FontWeight.Bold)
    val label = style(jakarta, 13, 16, FontWeight.Bold)
    val labelSm = style(jakarta, 12, 16, FontWeight.Bold)
    val mono = style(jetbrains, 13, 18, FontWeight.SemiBold)
    val monoSm = style(jetbrains, 12, 16, FontWeight.SemiBold)
}

@Composable
fun SwipeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.primary, onPrimary = C.white, background = C.bg, surface = C.bg,
            onSurface = C.ink, onBackground = C.ink
        ),
        content = content
    )
}

fun Modifier.soft(shape: Shape, elevation: Int = 8) = shadow(
    elevation.dp, shape,
    ambientColor = C.ink.copy(alpha = 0.35f), spotColor = C.ink.copy(alpha = 0.35f)
)

@Composable
fun Pill(
    text: String, bg: Color, fg: Color, modifier: Modifier = Modifier,
    icon: ImageVector? = null, textStyle: TextStyle = T.labelSm
) {
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = fg)
        Text(text, color = fg, style = textStyle, maxLines = 1)
    }
}

@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, bg: Color = C.primary, fg: Color = C.white, enabled: Boolean = true
) {
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).soft(CircleShape, 4).background(bg)
            .clickable(enabled = enabled, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp),
        Arrangement.Center, Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, style = T.labelLg)
    }
}

@Composable
fun CircleButton(
    icon: ImageVector, label: String, bg: Color, fg: Color, size: Int,
    enabled: Boolean = true, onClick: () -> Unit
) {
    Box(
        Modifier.size(size.dp).alpha(if (enabled) 1f else 0.4f).soft(CircleShape, 6).background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        Alignment.Center
    ) { Icon(icon, label, Modifier.size((size * 0.46f).dp), tint = fg) }
}

val cardShape = RoundedCornerShape(28.dp)
val mediaShape = RoundedCornerShape(18.dp)
