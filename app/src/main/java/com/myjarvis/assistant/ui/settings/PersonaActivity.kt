package com.myjarvis.assistant.ui.settings

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.model.JarvisPersona
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class PersonaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                PersonaScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun PersonaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var selectedPersona by remember { mutableStateOf(prefs.personaId) }
    var userName by remember { mutableStateOf(prefs.preferredUserName) }
    var selectedVoice by remember { mutableStateOf(prefs.voiceName) }

    val personaCards = listOf(
        Triple(JarvisPersona.JARVIS_PRO, Icons.Rounded.Home, Color(0xFF2563EB)) to "DEFAULT AI",
        Triple(JarvisPersona.GIRLFRIEND, Icons.Rounded.ChatBubble, Color(0xFFDB2777)) to null,
        Triple(JarvisPersona.BOYFRIEND, Icons.Rounded.VerifiedUser, Color(0xFF2563EB)) to null,
        Triple(JarvisPersona.VISIONARY, Icons.Rounded.Code, Color(0xFF16A34A)) to "NEURAL",
        Triple(JarvisPersona.EXECUTIVE, Icons.Rounded.WorkOutline, Color(0xFF7C3AED)) to null
    )

    val voiceTones = listOf(
        "Aoede" to "Aoede (Warm, expressive female voice)",
        "Kore" to "Kore (Gentle, calm female voice)",
        "Fenrir" to "Fenrir (Deep, protective charismatic male voice)",
        "Puck" to "Puck (Crisp, modern dynamic male voice)",
        "Charon" to "Charon (Distinguished butler male voice)"
    )

    val previewShortName = when (selectedPersona) {
        JarvisPersona.GIRLFRIEND.id -> "Pari"
        JarvisPersona.BOYFRIEND.id -> "Kabir"
        JarvisPersona.VISIONARY.id -> "Jarvis Neural"
        JarvisPersona.EXECUTIVE.id -> "Jarvis Executive"
        else -> "Jarvis"
    }

    JarvisSubScaffold(
        title = "AI Persona",
        subtitle = "Choose your companion personality",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Operator Profile Live Preview Card
            JarvisCard {
                Text(
                    text = "YOUR OPERATOR PROFILE",
                    fontFamily = JarvisSerif,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = p.accent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$previewShortName • $selectedVoice",
                    fontFamily = JarvisSerif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Ready to help, ${userName.ifBlank { "Sir" }}.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textSecondary
                )
            }

            // Persona Selection Cards
            personaCards.forEach { (meta, badge) ->
                val (persona, icon, tint) = meta
                val selected = selectedPersona == persona.id
                Surface(
                    onClick = { selectedPersona = persona.id },
                    shape = RoundedCornerShape(22.dp),
                    color = p.cardBg,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) p.accent else p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.cardBgSoft)
                                .border(1.2.dp, p.accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = persona.title,
                                    fontFamily = JarvisSerif,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary
                                )
                                if (badge != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = p.cardBgSoft,
                                        border = BorderStroke(1.dp, p.border)
                                    ) {
                                        Text(
                                            text = badge,
                                            fontFamily = JarvisSerif,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tint,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = persona.subtitle,
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                color = p.textSecondary,
                                lineHeight = 18.sp
                            )
                        }
                        RadioButton(
                            selected = selected,
                            onClick = { selectedPersona = persona.id },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("User Name", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
            JarvisCard {
                Text(
                    "How should this persona address you?",
                    fontFamily = JarvisSerif,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it },
                    label = { Text("Preferred Name", fontFamily = JarvisSerif) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.border
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("Voice Tone", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
            JarvisCard {
                voiceTones.forEachIndexed { idx, (id, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedVoice = id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedVoice == id,
                            onClick = { selectedVoice = id },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(desc, fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                    }
                    if (idx < voiceTones.lastIndex) {
                        HorizontalDivider(color = p.border.copy(alpha = 0.45f))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            JarvisGradientButton(
                text = "Activate Persona",
                onClick = {
                    prefs.personaId = selectedPersona
                    prefs.voiceName = selectedVoice
                    prefs.preferredUserName = userName
                    Toast.makeText(context, "Persona activated: $previewShortName", Toast.LENGTH_SHORT).show()
                    onBack()
                }
            )
        }
    }
}
