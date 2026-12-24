package com.myjarvis.assistant.ui.focus

import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay
import java.util.Locale

class FocusActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                FocusCompanionScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun FocusCompanionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    val presets = listOf(25 to "Pomodoro", 50 to "Deep Work", 15 to "Sprint", 5 to "Break")
    var totalSeconds by remember { mutableIntStateOf(25 * 60) }
    var remainingSeconds by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }
    var autoDnd by remember { mutableStateOf(true) }
    var completedCount by remember { mutableIntStateOf(prefs.focusSessionsCount) }
    var totalFocusMins by remember { mutableIntStateOf(prefs.focusTotalMinutes) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(context.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        tts = engine
        onDispose {
            try { engine.shutdown() } catch (_: Exception) {}
        }
    }

    fun applyFocusGuard(active: Boolean) {
        if (!autoDnd) return
        prefs.silentExecutionMode = active
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                nm.setInterruptionFilter(
                    if (active) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(running, remainingSeconds) {
        if (running && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        } else if (running && remainingSeconds == 0) {
            running = false
            applyFocusGuard(false)
            val mins = (totalSeconds / 60).coerceAtLeast(1)
            prefs.focusSessionsCount = prefs.focusSessionsCount + 1
            prefs.focusTotalMinutes = prefs.focusTotalMinutes + mins
            completedCount = prefs.focusSessionsCount
            totalFocusMins = prefs.focusTotalMinutes
            tts?.speak("Focus session complete! Great work ${prefs.preferredUserName}.", TextToSpeech.QUEUE_FLUSH, null, "focus_done")
            Toast.makeText(context, "Focus session completed! (+${mins}m)", Toast.LENGTH_LONG).show()
        }
    }

    val progress = if (totalSeconds > 0) remainingSeconds.toFloat() / totalSeconds.toFloat() else 0f
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60

    JarvisSubScaffold(
        title = "Focus Companion",
        subtitle = "Pomodoro Timer • Auto DND • Study Streak",
        onBack = {
            if (running) applyFocusGuard(false)
            onBack()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Streak stats card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SESSIONS", fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                        Text("$completedCount", fontFamily = JarvisSerif, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.accent)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL FOCUS", fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                        Text("${totalFocusMins}m", fontFamily = JarvisSerif, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    }
                }
            }

            // Preset pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (m, label) ->
                    val sel = totalSeconds == m * 60
                    Surface(
                        onClick = {
                            if (!running) {
                                totalSeconds = m * 60
                                remainingSeconds = m * 60
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.2.dp, if (sel) p.accent else p.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("${m}m", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (sel) p.accent else p.textPrimary)
                            Text(label, fontFamily = JarvisSerif, fontSize = 10.sp, color = p.textSecondary)
                        }
                    }
                }
            }

            // Glowing Circular Progress Ring
            Box(
                modifier = Modifier.size(240.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 14.dp.toPx()
                    val pad = strokeW / 2f + 8.dp.toPx()
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                    drawArc(
                        color = p.border.copy(alpha = 0.35f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = p.accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%02d:%02d".format(mins, secs),
                        fontFamily = JarvisSerif,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Text(
                        text = if (running) "DEEP FOCUS ACTIVE" else "READY TO FOCUS",
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        color = p.accent
                    )
                }
            }

            // Auto DND Toggle Card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto DND & Silent Mode", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Mutes distractions automatically while timer runs", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    JarvisSwitch(checked = autoDnd) { autoDnd = it }
                }
            }

            // Start / Pause + Reset buttons
            JarvisGradientButton(
                text = if (running) "Pause Focus Session" else "Start Focus Session",
                onClick = {
                    running = !running
                    applyFocusGuard(running)
                }
            )
            JarvisPillButton(
                text = "Reset Timer",
                modifier = Modifier.fillMaxWidth().height(46.dp),
                onClick = {
                    running = false
                    applyFocusGuard(false)
                    remainingSeconds = totalSeconds
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
