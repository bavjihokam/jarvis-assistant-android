package com.myjarvis.assistant.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.data.model.OverlayAvatarType
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class OverlayAvatarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                OverlayAvatarScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun OverlayAvatarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var enabled by remember { mutableStateOf(prefs.overlayEnabled) }
    var visibilityMode by remember { mutableStateOf(prefs.avatarVisibilityMode) }
    var dockEdge by remember { mutableStateOf(prefs.overlayDockEdge) }
    var selectedAvatar by remember { mutableStateOf(prefs.overlayAvatarId) }
    var dockMenuExpanded by remember { mutableStateOf(false) }

    val orderedAvatars = listOf(
        OverlayAvatarType.ALIEN, OverlayAvatarType.BLOB, OverlayAvatarType.CAT,
        OverlayAvatarType.CIRCLE, OverlayAvatarType.CLOUD, OverlayAvatarType.DROID,
        OverlayAvatarType.DROP, OverlayAvatarType.FLOWER, OverlayAvatarType.GHOST,
        OverlayAvatarType.HEXAGON, OverlayAvatarType.MECH, OverlayAvatarType.PEBBLE,
        OverlayAvatarType.PILL, OverlayAvatarType.PUDDLE, OverlayAvatarType.SQUARE,
        OverlayAvatarType.STAR, OverlayAvatarType.TRIANGLE
    )

    JarvisSubScaffold(
        title = "Overlay Avatars",
        subtitle = "Pick the companion shown while Jarvis works",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Show floating overlay card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Show floating overlay",
                        fontFamily = JarvisSerif,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    JarvisSwitch(checked = enabled) { wantOn ->
                        if (wantOn && !Settings.canDrawOverlays(context)) {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            )
                        } else {
                            enabled = wantOn
                            prefs.overlayEnabled = wantOn
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_OVERLAY)
                        }
                    }
                }
            }

            // Avatar visibility & Dock edge card
            JarvisCard {
                Text(
                    text = "Avatar visibility",
                    fontFamily = JarvisSerif,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            visibilityMode = "working"
                            prefs.avatarVisibilityMode = "working"
                        }
                    ) {
                        RadioButton(
                            selected = visibilityMode == "working",
                            onClick = { visibilityMode = "working"; prefs.avatarVisibilityMode = "working" },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Text("While working", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            visibilityMode = "always"
                            prefs.avatarVisibilityMode = "always"
                        }
                    ) {
                        RadioButton(
                            selected = visibilityMode == "always",
                            onClick = { visibilityMode = "always"; prefs.avatarVisibilityMode = "always" },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Text("Always on", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Dock the avatar to an edge; dragging it will choose the nearest edge.",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dockMenuExpanded = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = dockEdge.replaceFirstChar { it.uppercase() },
                            fontFamily = JarvisSerif,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                        Icon(Icons.Rounded.ArrowDropDown, null, tint = p.textPrimary)
                    }
                    DropdownMenu(
                        expanded = dockMenuExpanded,
                        onDismissRequest = { dockMenuExpanded = false }
                    ) {
                        listOf("right" to "Right", "left" to "Left", "free" to "Free").forEach { (id, lbl) ->
                            DropdownMenuItem(
                                text = { Text(lbl, fontFamily = JarvisSerif) },
                                onClick = {
                                    dockEdge = id
                                    prefs.overlayDockEdge = id
                                    dockMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Text(
                text = "CHOOSE AN AVATAR",
                fontFamily = JarvisSerif,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = p.textSecondary
            )
            Text(
                text = "Tap an avatar to select it. Double-tap the floating avatar to see task progress.",
                fontFamily = JarvisSerif,
                fontSize = 13.sp,
                color = p.textSecondary
            )

            // 3-Column Cute Pastel Avatar Grid (all 17 companions)
            orderedAvatars.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { av ->
                        val selected = selectedAvatar == av.id
                        Surface(
                            onClick = {
                                selectedAvatar = av.id
                                prefs.overlayAvatarId = av.id
                                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_OVERLAY)
                                Toast.makeText(context, "Selected ${av.label}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).aspectRatio(0.92f),
                            shape = RoundedCornerShape(22.dp),
                            color = if (selected) p.badgeAccentBg else p.cardBgSoft,
                            border = BorderStroke(if (selected) 2.2.dp else 1.dp, if (selected) p.accent else p.border)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CuteAvatarCanvas(
                                    avatar = av,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = av.label,
                                    fontFamily = JarvisSerif,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = p.textPrimary
                                )
                            }
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun CuteAvatarCanvas(avatar: OverlayAvatarType, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.40f

        val (c1, c2) = when (avatar) {
            OverlayAvatarType.ALIEN -> Color(0xFFA3E635) to Color(0xFF65A30D)
            OverlayAvatarType.BLOB -> Color(0xFF6EE7B7) to Color(0xFF34D399)
            OverlayAvatarType.CAT -> Color(0xFFFDBA74) to Color(0xFFEA8C38)
            OverlayAvatarType.CIRCLE -> Color(0xFFA855F7) to Color(0xFF7E22CE)
            OverlayAvatarType.CLOUD -> Color(0xFFE2E8F0) to Color(0xFFB8C7DE)
            OverlayAvatarType.DROID -> Color(0xFFCBD5E1) to Color(0xFF94A3B8)
            OverlayAvatarType.DROP -> Color(0xFF67E8F9) to Color(0xFF22B8CF)
            OverlayAvatarType.FLOWER -> Color(0xFF86EFAC) to Color(0xFF4ADE80)
            OverlayAvatarType.GHOST -> Color(0xFFFFFFFF) to Color(0xFFE2E8F0)
            OverlayAvatarType.HEXAGON -> Color(0xFFF87171) to Color(0xFFDC2626)
            OverlayAvatarType.MECH -> Color(0xFF93C5FD) to Color(0xFF60A5FA)
            OverlayAvatarType.PEBBLE -> Color(0xFFBEF264) to Color(0xFF84CC16)
            OverlayAvatarType.PILL -> Color(0xFFC4B5FD) to Color(0xFF8B5CF6)
            OverlayAvatarType.PUDDLE -> Color(0xFFF9A8D4) to Color(0xFFEC4899)
            OverlayAvatarType.SQUARE -> Color(0xFF7DD3FC) to Color(0xFF38BDF8)
            OverlayAvatarType.STAR -> Color(0xFFFDE047) to Color(0xFFEAB308)
            OverlayAvatarType.TRIANGLE -> Color(0xFFC084FC) to Color(0xFF9333EA)
        }
        val fill = Brush.linearGradient(listOf(c1, c2), Offset(0f, 0f), Offset(w, h))

        when (avatar) {
            OverlayAvatarType.ALIEN, OverlayAvatarType.CIRCLE -> {
                drawCircle(brush = fill, radius = r, center = Offset(cx, cy))
            }
            OverlayAvatarType.BLOB -> {
                drawCircle(brush = fill, radius = r * 0.72f, center = Offset(cx - r * 0.25f, cy - r * 0.12f))
                drawCircle(brush = fill, radius = r * 0.68f, center = Offset(cx + r * 0.28f, cy - r * 0.08f))
                drawCircle(brush = fill, radius = r * 0.75f, center = Offset(cx, cy + r * 0.16f))
            }
            OverlayAvatarType.CAT -> {
                val ears = Path().apply {
                    moveTo(cx - r * 0.85f, cy - r * 0.1f)
                    lineTo(cx - r * 0.75f, cy - r * 1.0f)
                    lineTo(cx - r * 0.15f, cy - r * 0.65f)
                    lineTo(cx + r * 0.15f, cy - r * 0.65f)
                    lineTo(cx + r * 0.75f, cy - r * 1.0f)
                    lineTo(cx + r * 0.85f, cy - r * 0.1f)
                    close()
                }
                drawPath(ears, brush = fill)
                drawOval(brush = fill, topLeft = Offset(cx - r * 0.92f, cy - r * 0.65f), size = Size(r * 1.84f, r * 1.55f))
            }
            OverlayAvatarType.CLOUD -> {
                drawCircle(brush = fill, radius = r * 0.64f, center = Offset(cx, cy - r * 0.18f))
                drawCircle(brush = fill, radius = r * 0.52f, center = Offset(cx - r * 0.52f, cy + r * 0.14f))
                drawCircle(brush = fill, radius = r * 0.52f, center = Offset(cx + r * 0.52f, cy + r * 0.14f))
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 0.85f, cy), size = Size(r * 1.7f, r * 0.65f), cornerRadius = CornerRadius(r * 0.35f))
            }
            OverlayAvatarType.DROID -> {
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 0.1f, cy - r * 1.08f), size = Size(r * 0.2f, r * 0.48f), cornerRadius = CornerRadius(6f))
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 1.06f, cy - r * 0.08f), size = Size(r * 2.12f, r * 0.22f), cornerRadius = CornerRadius(8f))
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 0.82f, cy - r * 0.65f), size = Size(r * 1.64f, r * 1.48f), cornerRadius = CornerRadius(r * 0.45f))
            }
            OverlayAvatarType.DROP -> {
                val path = Path().apply {
                    moveTo(cx, cy - r * 1.05f)
                    cubicTo(cx + r * 0.95f, cy - r * 0.05f, cx + r * 1.0f, cy + r * 0.98f, cx, cy + r * 0.98f)
                    cubicTo(cx - r * 1.0f, cy + r * 0.98f, cx - r * 0.95f, cy - r * 0.05f, cx, cy - r * 1.05f)
                    close()
                }
                drawPath(path, brush = fill)
            }
            OverlayAvatarType.FLOWER -> {
                for (i in 0 until 5) {
                    val ang = (i * 72.0 - 90.0) * PI / 180.0
                    drawCircle(
                        brush = fill,
                        radius = r * 0.48f,
                        center = Offset(cx + (r * 0.54f * cos(ang)).toFloat(), cy + (r * 0.54f * sin(ang)).toFloat())
                    )
                }
                drawCircle(brush = fill, radius = r * 0.55f, center = Offset(cx, cy))
            }
            OverlayAvatarType.GHOST -> {
                val path = Path().apply {
                    moveTo(cx - r * 0.78f, cy + r * 0.88f)
                    lineTo(cx - r * 0.78f, cy - r * 0.15f)
                    cubicTo(cx - r * 0.78f, cy - r * 1.05f, cx + r * 0.78f, cy - r * 1.05f, cx + r * 0.78f, cy - r * 0.15f)
                    lineTo(cx + r * 0.78f, cy + r * 0.88f)
                    lineTo(cx + r * 0.45f, cy + r * 0.68f)
                    lineTo(cx + r * 0.18f, cy + r * 0.9f)
                    lineTo(cx, cy + r * 0.68f)
                    lineTo(cx - r * 0.18f, cy + r * 0.9f)
                    lineTo(cx - r * 0.45f, cy + r * 0.68f)
                    close()
                }
                drawPath(path, brush = fill)
            }
            OverlayAvatarType.HEXAGON -> {
                val path = Path().apply {
                    for (i in 0 until 6) {
                        val ang = (i * 60.0) * PI / 180.0
                        val px = cx + (r * 0.98f * cos(ang)).toFloat()
                        val py = cy + (r * 0.92f * sin(ang)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(path, brush = fill)
            }
            OverlayAvatarType.MECH -> {
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 1.08f, cy - r * 0.2f), size = Size(r * 2.16f, r * 0.24f), cornerRadius = CornerRadius(8f))
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 0.85f, cy - r * 0.78f), size = Size(r * 1.7f, r * 1.56f), cornerRadius = CornerRadius(r * 0.36f))
            }
            OverlayAvatarType.PEBBLE -> {
                drawOval(brush = fill, topLeft = Offset(cx - r * 0.98f, cy - r * 0.82f), size = Size(r * 1.96f, r * 1.64f))
            }
            OverlayAvatarType.PILL -> {
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 1.02f, cy - r * 0.62f), size = Size(r * 2.04f, r * 1.24f), cornerRadius = CornerRadius(r * 0.62f))
            }
            OverlayAvatarType.PUDDLE -> {
                drawCircle(brush = fill, radius = r * 0.65f, center = Offset(cx, cy - r * 0.22f))
                drawOval(brush = fill, topLeft = Offset(cx - r * 0.95f, cy - r * 0.45f), size = Size(r * 1.9f, r * 1.25f))
            }
            OverlayAvatarType.SQUARE -> {
                drawRoundRect(brush = fill, topLeft = Offset(cx - r * 0.88f, cy - r * 0.88f), size = Size(r * 1.76f, r * 1.76f), cornerRadius = CornerRadius(r * 0.42f))
            }
            OverlayAvatarType.STAR -> {
                val path = Path().apply {
                    for (i in 0 until 10) {
                        val rad = if (i % 2 == 0) r * 1.05f else r * 0.48f
                        val ang = (i * 36.0 - 90.0) * PI / 180.0
                        val px = cx + (rad * cos(ang)).toFloat()
                        val py = cy + (rad * sin(ang)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(path, brush = fill)
            }
            OverlayAvatarType.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(cx, cy - r * 0.96f)
                    lineTo(cx + r * 0.96f, cy + r * 0.82f)
                    lineTo(cx - r * 0.96f, cy + r * 0.82f)
                    close()
                }
                drawPath(path, brush = fill)
            }
        }

        // Cute eyes & smile
        val faceInk = Color(0xFF1E1B24)
        val eyeY = cy - r * 0.04f
        drawCircle(faceInk, radius = r * 0.11f, center = Offset(cx - r * 0.27f, eyeY))
        drawCircle(faceInk, radius = r * 0.11f, center = Offset(cx + r * 0.27f, eyeY))
        val smile = Path().apply {
            moveTo(cx - r * 0.24f, cy + r * 0.20f)
            quadraticTo(cx, cy + r * 0.46f, cx + r * 0.24f, cy + r * 0.20f)
        }
        drawPath(smile, color = faceInk, style = Stroke(width = r * 0.11f, cap = StrokeCap.Round))
    }
}
