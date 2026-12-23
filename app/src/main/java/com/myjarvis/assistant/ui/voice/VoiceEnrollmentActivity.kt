package com.myjarvis.assistant.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import com.myjarvis.assistant.voice.VoskModelManager
import kotlinx.coroutines.launch

class VoiceEnrollmentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                VoiceBiometricsScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun VoiceBiometricsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val phrases = listOf(
        "\"Hey Jarvis, wake up\"",
        "\"Jarvis, turn on the flashlight\"",
        "\"Jarvis, what is the weather today?\""
    )

    var enforceOwner by remember { mutableStateOf(prefs.enforceOwnerVoice) }
    var strictness by remember { mutableStateOf(prefs.voiceStrictness) }
    var hasEnrolled by remember { mutableStateOf(prefs.ownerVoiceVector != null) }
    val samples = remember { mutableStateListOf<FloatArray?>(null, null, null) }
    var currentStep by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var liveLevel by remember { mutableFloatStateOf(0f) }
    var feedback by remember { mutableStateOf("Tap to start recording sample 1") }
    var testResult by remember { mutableStateOf<String?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok -> if (!ok) Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show() }

    fun ensureMic(): Boolean {
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!ok) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        return ok
    }

    JarvisSubScaffold(
        title = "VOICE BIOMETRICS",
        onBack = onBack,
        trailing = {
            JarvisSwitch(checked = enforceOwner) {
                enforceOwner = it
                prefs.enforceOwnerVoice = it
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Owner Voice Status Card
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (hasEnrolled) Color(0xFF2563EB) else p.accent)
                    )
                    Text(
                        text = if (hasEnrolled && enforceOwner) "OWNER VOICE: ACTIVE"
                        else if (hasEnrolled) "OWNER VOICE: ENROLLED"
                        else "OWNER VOICE: NOT ENROLLED",
                        fontFamily = JarvisSerif,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2563EB)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (hasEnrolled) "Jarvis is calibrated to your voice. Any speech or commands from other people are automatically blocked."
                    else "Enroll 3 voice samples below. Once saved, Jarvis will respond ONLY to you and ignore anyone else.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textPrimary,
                    lineHeight = 20.sp
                )
            }

            // 3-Step Training Card
            JarvisCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TRAIN STEP ${currentStep + 1} OF 3",
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = p.accent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Say clearly into your phone:",
                        fontFamily = JarvisSerif,
                        fontSize = 14.sp,
                        color = p.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = phrases[currentStep],
                        fontFamily = JarvisSerif,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    Surface(
                        onClick = {
                            if (busy || !ensureMic()) return@Surface
                            busy = true
                            feedback = "Listening (3 sec)... Speak clearly!"
                            scope.launch {
                                val res = VoskModelManager.recordSpeakerSample(context) { liveLevel = it }
                                busy = false
                                if (res.success && res.vector != null) {
                                    samples[currentStep] = res.vector
                                    if (currentStep < 2) {
                                        currentStep++
                                        feedback = "Sample $currentStep saved! Tap for Sample ${currentStep + 1}."
                                    } else {
                                        val avg = VoskModelManager.averageVectors(samples.filterNotNull())
                                        prefs.ownerVoiceVector = avg
                                        prefs.enforceOwnerVoice = true
                                        enforceOwner = true
                                        hasEnrolled = true
                                        feedback = "All 3 samples enrolled! Owner Voice Lock is ACTIVE."
                                        Toast.makeText(context, "Owner Voice Profile Saved!", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    feedback = res.error ?: "Try speaking clearly again."
                                }
                            }
                        },
                        shape = CircleShape,
                        color = p.accent,
                        modifier = Modifier.height(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 32.dp)) {
                            Text(
                                text = if (busy) "LISTENING..." else "TAP & SPEAK PHRASE",
                                fontFamily = JarvisSerif,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }

                    if (busy) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { liveLevel.coerceIn(0.08f, 1f) },
                            modifier = Modifier.fillMaxWidth(0.75f).height(6.dp).clip(CircleShape),
                            color = p.accent,
                            trackColor = p.cardBgSoft
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = feedback,
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("① Sample 1", "② Sample 2", "③ Sample 3").forEachIndexed { idx, lbl ->
                            val done = samples[idx] != null
                            val active = currentStep == idx
                            Text(
                                text = lbl,
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                fontWeight = if (active || done) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    done -> p.badgeGreenText
                                    active -> p.accent
                                    else -> p.textSecondary
                                },
                                modifier = Modifier.clickable { currentStep = idx }
                            )
                        }
                    }
                }
            }

            // Live Recognition Test Card
            JarvisCard {
                Text(
                    text = "LIVE RECOGNITION TEST",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = p.accent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Test your voice or let a friend speak to verify that Jarvis accepts you and denies them.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textPrimary,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                JarvisPillButton(
                    text = if (busy) "ANALYZING VOICE..." else "TEST VOICE MATCH (SPEAK NOW)",
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = {
                        val owner = prefs.ownerVoiceVector
                        if (owner == null) {
                            Toast.makeText(context, "Enroll 3 samples first", Toast.LENGTH_SHORT).show()
                            return@JarvisPillButton
                        }
                        if (busy || !ensureMic()) return@JarvisPillButton
                        busy = true
                        testResult = "Analyzing vocal acoustic signature..."
                        scope.launch {
                            val res = VoskModelManager.recordSpeakerSample(context) { liveLevel = it }
                            busy = false
                            if (res.success && res.vector != null) {
                                val dist = VoskModelManager.cosineDistance(owner, res.vector)
                                val ok = dist <= prefs.voiceMatchThreshold
                                testResult = if (ok) "VOICE MATCHED! Owner verified (dist ${"%.3f".format(dist)})"
                                else "NON-OWNER BLOCKED! (dist ${"%.3f".format(dist)} > ${"%.2f".format(prefs.voiceMatchThreshold)})"
                            } else {
                                testResult = res.error ?: "Could not verify voice."
                            }
                        }
                    }
                )
                testResult?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = msg,
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (msg.startsWith("VOICE MATCHED")) p.badgeGreenText else p.danger
                    )
                }
            }

            // Sensitivity / Strictness Card
            JarvisCard {
                Text(
                    text = "SENSITIVITY / STRICTNESS",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = p.accent
                )
                Spacer(modifier = Modifier.height(8.dp))
                listOf(
                    "strict" to "Strict (High Security - Zero False Accepts)",
                    "balanced" to "Balanced (Recommended - Optimal Everyday)",
                    "relaxed" to "Relaxed (Forgiving - Best if you have a cold)"
                ).forEach { (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                strictness = id
                                prefs.voiceStrictness = id
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = strictness == id,
                            onClick = { strictness = id; prefs.voiceStrictness = id },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Text(label, fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                    }
                }
            }

            // Reset Button
            JarvisPillButton(
                text = "RESET / RE-ENROLL VOICE PROFILE",
                color = p.danger,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    prefs.ownerVoiceVector = null
                    prefs.enforceOwnerVoice = false
                    enforceOwner = false
                    hasEnrolled = false
                    currentStep = 0
                    for (i in 0..2) samples[i] = null
                    feedback = "Voice profile cleared. Tap to record Sample 1."
                    testResult = null
                    Toast.makeText(context, "Voice profile reset", Toast.LENGTH_SHORT).show()
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
