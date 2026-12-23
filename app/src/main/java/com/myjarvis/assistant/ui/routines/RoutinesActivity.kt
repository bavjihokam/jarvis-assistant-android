package com.myjarvis.assistant.ui.routines

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.RoutineScheduler
import com.myjarvis.assistant.data.routines.RoutineAction
import com.myjarvis.assistant.data.routines.RoutineRepository
import com.myjarvis.assistant.data.routines.VoiceRoutine
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class RoutinesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                RoutinesScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutinesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var routines by remember { mutableStateOf(RoutineRepository.getRoutines(prefs)) }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var phrase by remember { mutableStateOf("") }
        var scheduleTime by remember { mutableStateOf("") }
        var lowBatteryTrigger by remember { mutableStateOf(false) }
        val chosenActions = remember { mutableStateListOf<RoutineAction>() }
        val presets = listOf(
            "Brightness 15%" to RoutineAction("brightness", "15"),
            "Brightness 80%" to RoutineAction("brightness", "80"),
            "Volume Mute" to RoutineAction("volume", "0"),
            "Volume 75%" to RoutineAction("volume", "75"),
            "Torch ON" to RoutineAction("flashlight", "on"),
            "Torch OFF" to RoutineAction("flashlight", "off"),
            "DND ON" to RoutineAction("dnd", "on"),
            "DND OFF" to RoutineAction("dnd", "off"),
            "Silent Mode ON" to RoutineAction("silent_mode", "on"),
            "25m Timer" to RoutineAction("timer", "25"),
            "Open Spotify" to RoutineAction("open_app", "Spotify")
        )

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = p.cardBg,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Create Voice Routine", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Routine Name (e.g. Gym Mode)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phrase,
                        onValueChange = { phrase = it },
                        label = { Text("Voice Trigger (e.g. gym mode)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = scheduleTime,
                        onValueChange = { scheduleTime = it },
                        label = { Text("Auto Schedule 24h (optional e.g. 23:00)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-run on Low Battery (<15%)", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                        JarvisSwitch(checked = lowBatteryTrigger) { lowBatteryTrigger = it }
                    }
                    Text("Tap actions to chain:", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (label, act) ->
                            val selected = chosenActions.contains(act)
                            Surface(
                                onClick = {
                                    if (selected) chosenActions.remove(act) else chosenActions.add(act)
                                },
                                shape = CircleShape,
                                color = if (selected) p.badgeAccentBg else p.cardBgSoft,
                                border = BorderStroke(1.dp, if (selected) p.accent else p.border)
                            ) {
                                Text(
                                    label,
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = if (selected) p.accent else p.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && chosenActions.isNotEmpty()) {
                        val r = VoiceRoutine(
                            id = "r_${System.currentTimeMillis()}",
                            name = name.trim(),
                            triggerPhrase = phrase.trim().ifBlank { name.trim().lowercase() },
                            enabled = true,
                            actions = chosenActions.toList(),
                            scheduleTime = scheduleTime.trim().ifBlank { null },
                            triggerOnLowBattery = lowBatteryTrigger
                        )
                        val updated = routines + r
                        RoutineRepository.saveRoutines(prefs, updated)
                        RoutineScheduler.rescheduleAll(context)
                        routines = updated
                        showCreateDialog = false
                    } else {
                        Toast.makeText(context, "Enter a name and select at least 1 action", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }

    JarvisSubScaffold(
        title = "Voice Routines",
        subtitle = "One-Phrase Multi-Action Macros",
        onBack = onBack,
        trailing = {
            Text(
                text = "+ NEW",
                fontFamily = JarvisSerif,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.accent,
                modifier = Modifier
                    .clickable { showCreateDialog = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            routines.forEach { routine ->
                JarvisCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = routine.name,
                                fontFamily = JarvisSerif,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            Text(
                                text = buildString {
                                    append("Say: \"${routine.triggerPhrase}\"")
                                    if (!routine.scheduleTime.isNullOrBlank()) append(" • Daily ${routine.scheduleTime}")
                                    if (routine.triggerOnLowBattery) append(" • Low Battery")
                                },
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                color = p.accent
                            )
                        }
                        JarvisSwitch(checked = routine.enabled) { en ->
                            val updated = routines.map { if (it.id == routine.id) it.copy(enabled = en) else it }
                            RoutineRepository.saveRoutines(prefs, updated)
                            RoutineScheduler.rescheduleAll(context)
                            routines = updated
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        routine.actions.forEach { act ->
                            Surface(
                                shape = CircleShape,
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.border)
                            ) {
                                Text(
                                    text = "${act.type.replace('_', ' ').replaceFirstChar { it.uppercase() }}: ${act.value}",
                                    fontFamily = JarvisSerif,
                                    fontSize = 11.sp,
                                    color = p.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                val res = RoutineRepository.executeRoutine(context, prefs, routine)
                                Toast.makeText(context, res, Toast.LENGTH_LONG).show()
                            },
                            shape = CircleShape,
                            color = p.accent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run Now", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        IconButton(onClick = {
                            val updated = routines.filterNot { it.id == routine.id }
                            RoutineRepository.saveRoutines(prefs, updated)
                            routines = updated
                        }) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = p.danger)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
