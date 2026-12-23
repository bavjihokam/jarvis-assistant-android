package com.myjarvis.assistant.ui.theme

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.myjarvis.assistant.JarvisApp

data class JarvisPalette(
    val id: String,
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val cardBg: Color,
    val cardBgSoft: Color,
    val border: Color,
    val accent: Color,
    val accentGradientStart: Color,
    val accentGradientEnd: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val badgeGreenBg: Color,
    val badgeGreenText: Color,
    val badgeAccentBg: Color,
    val badgeAccentText: Color,
    val danger: Color
)

object JarvisPalettes {
    val Sunset = JarvisPalette(
        id = "sunset",
        isDark = false,
        bgTop = Color(0xFFFDF3EC),
        bgBottom = Color(0xFFF9ECE5),
        cardBg = Color(0xFFFFFBF8),
        cardBgSoft = Color(0xFFF9EFEA),
        border = Color(0xFFCBBFB9),
        accent = Color(0xFFE66D42),
        accentGradientStart = Color(0xFFEC4D65),
        accentGradientEnd = Color(0xFFEA7641),
        textPrimary = Color(0xFF23161D),
        textSecondary = Color(0xFF7B5B69),
        textMuted = Color(0xFF9A808B),
        badgeGreenBg = Color(0xFFE5F6ED),
        badgeGreenText = Color(0xFF2E9E66),
        badgeAccentBg = Color(0xFFFCEEE6),
        badgeAccentText = Color(0xFFD9643A),
        danger = Color(0xFFD9434E)
    )

    val Light = JarvisPalette(
        id = "light",
        isDark = false,
        bgTop = Color(0xFFF7F9FC),
        bgBottom = Color(0xFFEEF2FA),
        cardBg = Color(0xFFFFFFFF),
        cardBgSoft = Color(0xFFF1F5FB),
        border = Color(0xFFCBD5E1),
        accent = Color(0xFF4F46E5),
        accentGradientStart = Color(0xFF3B82F6),
        accentGradientEnd = Color(0xFF7C3AED),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF64748B),
        badgeGreenBg = Color(0xFFDCFCE7),
        badgeGreenText = Color(0xFF15803D),
        badgeAccentBg = Color(0xFFE0E7FF),
        badgeAccentText = Color(0xFF4338CA),
        danger = Color(0xFFDC2626)
    )

    val Dark = JarvisPalette(
        id = "dark",
        isDark = true,
        bgTop = Color(0xFF060E1F),
        bgBottom = Color(0xFF040812),
        cardBg = Color(0xFF0E182D),
        cardBgSoft = Color(0xFF13203A),
        border = Color(0xFF23385E),
        accent = Color(0xFF00E5FF),
        accentGradientStart = Color(0xFF06B6D4),
        accentGradientEnd = Color(0xFF8B5CF6),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        textMuted = Color(0xFF64748B),
        badgeGreenBg = Color(0xFF0E2F26),
        badgeGreenText = Color(0xFF34D399),
        badgeAccentBg = Color(0xFF0E293D),
        badgeAccentText = Color(0xFF00E5FF),
        danger = Color(0xFFEF4444)
    )

    val Red = JarvisPalette(
        id = "red",
        isDark = true,
        bgTop = Color(0xFF1A070C),
        bgBottom = Color(0xFF0E0407),
        cardBg = Color(0xFF240C12),
        cardBgSoft = Color(0xFF2F1219),
        border = Color(0xFF5A212D),
        accent = Color(0xFFF43F5E),
        accentGradientStart = Color(0xFFE11D48),
        accentGradientEnd = Color(0xFFF97316),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFDA4AF),
        textMuted = Color(0xFFBE7480),
        badgeGreenBg = Color(0xFF123026),
        badgeGreenText = Color(0xFF34D399),
        badgeAccentBg = Color(0xFF3E121D),
        badgeAccentText = Color(0xFFFB7185),
        danger = Color(0xFFFF4D6D)
    )

    fun resolve(themeId: String, customHex: String): JarvisPalette {
        return when (themeId.lowercase()) {
            "light" -> Light
            "dark" -> Dark
            "red" -> Red
            "custom" -> {
                val parsed = parseHexColor(customHex) ?: Sunset.bgTop
                val dark = parsed.luminance() < 0.4f
                val base = if (dark) Dark else Sunset
                base.copy(id = "custom", bgTop = parsed, bgBottom = parsed)
            }
            else -> Sunset
        }
    }

    fun parseHexColor(hex: String): Color? {
        return try {
            val clean = hex.trim().removePrefix("#")
            if (clean.length != 6) return null
            Color(android.graphics.Color.parseColor("#$clean"))
        } catch (_: Exception) {
            null
        }
    }
}

val LocalJarvisPalette = staticCompositionLocalOf { JarvisPalettes.Sunset }

val JarvisSerif = FontFamily.Serif

private val JarvisTypography = Typography(
    headlineLarge = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    headlineMedium = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = JarvisSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    val themeId by JarvisApp.instance.prefs.themeFlow.collectAsState()
    val customHex by JarvisApp.instance.prefs.customBgFlow.collectAsState()
    val palette = JarvisPalettes.resolve(themeId, customHex)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = palette.bgTop.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = palette.bgBottom.toArgb()
                val ctrl = WindowCompat.getInsetsController(window, view)
                ctrl.isAppearanceLightStatusBars = !palette.isDark
                ctrl.isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.bgTop,
            surface = palette.cardBg,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.bgTop,
            surface = palette.cardBg,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = JarvisTypography,
            content = content
        )
    }
}

@Composable
fun JarvisSubScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(16.dp),
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = p.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = JarvisSerif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
        }
        Column(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
fun JarvisCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalJarvisPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = p.cardBg,
        border = BorderStroke(1.dp, p.border)
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun JarvisSectionHeader(text: String, modifier: Modifier = Modifier) {
    val p = LocalJarvisPalette.current
    Text(
        text = text.uppercase(),
        fontFamily = JarvisSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        color = p.textSecondary,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp, top = 4.dp)
    )
}

@Composable
fun JarvisWordmark(fontSizeSp: Int = 34) {
    val p = LocalJarvisPalette.current
    val brush = Brush.horizontalGradient(
        listOf(Color(0xFF1D4ED8), p.textPrimary, Color(0xFF2563EB))
    )
    Text(
        text = "Jarvis",
        style = TextStyle(
            brush = brush,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = fontSizeSp.sp,
            letterSpacing = 2.sp
        )
    )
}

@Composable
fun JarvisGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val p = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .background(
                if (enabled) Brush.horizontalGradient(listOf(p.accentGradientStart, p.accentGradientEnd))
                else Brush.horizontalGradient(listOf(p.border, p.border))
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = JarvisSerif,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
fun JarvisPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = null
) {
    val p = LocalJarvisPalette.current
    val c = color ?: p.accent
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, c)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 18.dp)) {
            Text(
                text = text,
                fontFamily = JarvisSerif,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = c
            )
        }
    }
}

@Composable
fun JarvisSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val p = LocalJarvisPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = p.accent,
            uncheckedThumbColor = p.textSecondary,
            uncheckedTrackColor = p.cardBgSoft,
            uncheckedBorderColor = p.border
        )
    )
}

@Composable
fun JarvisSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String? = null,
    badgeGreen: Boolean = false,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val p = LocalJarvisPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(p.cardBgSoft)
                    .border(1.dp, p.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = p.accent, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = JarvisSerif,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary,
                    lineHeight = 18.sp
                )
            }
            if (!badge.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (badgeGreen) p.badgeGreenBg else p.badgeAccentBg,
                    border = BorderStroke(1.dp, (if (badgeGreen) p.badgeGreenText else p.badgeAccentText).copy(alpha = 0.4f))
                ) {
                    Text(
                        text = badge,
                        fontFamily = JarvisSerif,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeGreen) p.badgeGreenText else p.badgeAccentText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                Icon(Icons.Rounded.ChevronRight, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(color = p.border.copy(alpha = 0.5f), thickness = 0.8.dp)
        }
    }
}

@Composable
fun CurvedBottomNavBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    isMicLive: Boolean,
    isMicMuted: Boolean,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(86.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Main floating pill bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = CircleShape,
            color = p.cardBg,
            border = BorderStroke(1.dp, p.border.copy(alpha = 0.7f)),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NavTabItem(Icons.Rounded.Home, "Home", selectedTab == 0) { onSelectTab(0) }
                NavTabItem(Icons.Rounded.ChatBubble, "Chat", selectedTab == 1) { onSelectTab(1) }
                Spacer(modifier = Modifier.width(68.dp))
                NavTabItem(Icons.Rounded.Settings, "Settings", selectedTab == 2) { onSelectTab(2) }
                NavTabItem(Icons.Rounded.Notifications, "Updates", selectedTab == 3, showDot = true) { onSelectTab(3) }
            }
        }

        // Smooth coral wave crest hugging the top edge of the pill and arching cleanly over the center mic
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .align(Alignment.TopCenter)
                .offset(y = 2.dp)
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val baseY = h * 0.68f
            val peakY = h * 0.08f
            val path = Path().apply {
                moveTo(w * 0.14f, baseY)
                lineTo(cx - 56.dp.toPx(), baseY)
                cubicTo(cx - 38.dp.toPx(), baseY, cx - 26.dp.toPx(), peakY, cx, peakY)
                cubicTo(cx + 26.dp.toPx(), peakY, cx + 38.dp.toPx(), baseY, cx + 56.dp.toPx(), baseY)
                lineTo(w * 0.86f, baseY)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, p.accent.copy(alpha = 0.25f), p.accent.copy(alpha = 0.55f), p.accent.copy(alpha = 0.25f), Color.Transparent)
                ),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, p.accent.copy(alpha = 0.65f), p.accent, p.accent.copy(alpha = 0.65f), Color.Transparent)
                ),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Center Raised Mic Circle Button
        Surface(
            onClick = onMicClick,
            shape = CircleShape,
            color = if (isMicLive) p.accent else Color(0xFFD5DCE4),
            border = BorderStroke(2.dp, if (isMicLive) p.accentGradientStart else Color(0xFF6B7B8C)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(68.dp)
                .align(Alignment.BottomCenter)
                .offset(y = (-4).dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = "Voice",
                    tint = if (isMicLive) Color.White else Color(0xFF7B90A6),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun NavTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val p = LocalJarvisPalette.current
    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .then(
                if (selected) Modifier
                    .background(p.cardBgSoft)
                    .border(1.dp, p.border, CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) p.textPrimary else p.textSecondary,
                    modifier = Modifier.size(21.dp)
                )
                if (showDot) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(p.danger)
                            .align(Alignment.TopEnd)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontFamily = JarvisSerif,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) p.textPrimary else p.textSecondary
            )
        }
    }
}
