package com.myjarvis.assistant.ui.habits

import android.os.Bundle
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class HabitsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                HabitsScreen(onBack = { finish() })
            }
        }
    }
}

object HabitDateHelper {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayFmt = SimpleDateFormat("EEE", Locale.US)

    fun todayKey(): String = fmt.format(Calendar.getInstance().time)

    fun last7DaysKeysAsc(): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            list.add(fmt.format(cal.time) to dayFmt.format(cal.time).take(1))
        }
        return list
    }

    fun last30DaysKeysDesc(): List<String> {
        val list = mutableListOf<String>()
        for (i in 0 until 30) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            list.add(fmt.format(cal.time))
        }
        return list
    }
}

@Composable
private fun HabitsScreen(onBack: () -> Unit) {
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    remember { db.ensureStarterHabits() }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }

    val today = remember { HabitDateHelper.todayKey() }
    val last7 = remember { HabitDateHelper.last7DaysKeysAsc() }
    val last30Desc = remember { HabitDateHelper.last30DaysKeysDesc() }
    val habits = remember(refreshTick) { db.getHabits() }
    val doneToday = habits.count { db.getHabitCount(it.id, today) >= it.targetPerDay }
    val progress = if (habits.isNotEmpty()) doneToday.toFloat() / habits.size.toFloat() else 0f

    JarvisSubScaffold(
        title = "Daily Habits & Streaks",
        subtitle = "Voice-Loggable Routine Tracker • 7-Day Heatmap",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Today's Progress Summary Card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("TODAY'S PROGRESS", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        Text(
                            "$doneToday of ${habits.size} Habits Done",
                            fontFamily = JarvisSerif,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                        Text(
                            "Say \"Jarvis workout done\" or \"drank water\"",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textSecondary
                        )
                    }
                    Text(
                        "${(progress * 100).toInt()}%",
                        fontFamily = JarvisSerif,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.accent
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = p.accent,
                    trackColor = p.border.copy(alpha = 0.35f)
                )
            }

            // Habit Cards with 7-day heatmap
            habits.forEach { h ->
                val cnt = db.getHabitCount(h.id, today)
                val completed = cnt >= h.targetPerDay
                val streak = db.getHabitStreak(h, last30Desc)

                JarvisCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(h.emoji, fontSize = 28.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                h.name,
                                fontFamily = JarvisSerif,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "$cnt / ${h.targetPerDay} today",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = if (completed) p.badgeGreenText else p.textSecondary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFF97316), modifier = Modifier.size(14.dp))
                                    Text(
                                        "${streak}d streak",
                                        fontFamily = JarvisSerif,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF97316)
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = {
                                if (completed && h.targetPerDay == 1) {
                                    db.incrementHabit(h.id, today, -1)
                                } else {
                                    db.incrementHabit(h.id, today, 1)
                                }
                                refreshTick++
                            },
                            shape = CircleShape,
                            color = if (completed) p.badgeGreenBg else p.badgeAccentBg,
                            border = BorderStroke(1.2.dp, if (completed) p.badgeGreenText else p.accent),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (completed) Icons.Rounded.Check else Icons.Rounded.Add,
                                    null,
                                    tint = if (completed) p.badgeGreenText else p.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (completed) "Done" else if (h.targetPerDay > 1) "+1" else "Mark",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (completed) p.badgeGreenText else p.accent
                                )
                            }
                        }
                        IconButton(onClick = {
                            db.deleteHabit(h.id)
                            refreshTick++
                        }) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = p.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    // 7-day heatmap pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        last7.forEach { (dk, dayInitial) ->
                            val c = db.getHabitCount(h.id, dk)
                            val hit = c >= h.targetPerDay
                            val partial = c > 0 && !hit
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                hit -> p.accent
                                                partial -> p.accent.copy(alpha = 0.35f)
                                                else -> p.cardBgSoft
                                            }
                                        )
                                        .border(1.dp, if (dk == today) p.accent else p.border, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (hit) "✓" else dayInitial,
                                        fontFamily = JarvisSerif,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hit) Color.White else p.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            JarvisGradientButton(
                text = "+ Create Custom Habit",
                onClick = { showAdd = true }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var emoji by remember { mutableStateOf("🔥") }
        var target by remember { mutableStateOf("1") }
        val emojis = listOf("🔥", "💧", "🏋️", "📖", "💻", "🧘", "🚶", "🎯")

        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = p.cardBg,
            title = { Text("New Daily Habit", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Habit Name (e.g. Meditation)") }, singleLine = true)
                    OutlinedTextField(value = target, onValueChange = { target = it.filter { ch -> ch.isDigit() } }, label = { Text("Daily Goal Count (e.g. 1 or 8)") }, singleLine = true)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        emojis.forEach { e ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (emoji == e) p.badgeAccentBg else p.cardBgSoft)
                                    .border(1.dp, if (emoji == e) p.accent else p.border, CircleShape)
                                    .clickable { emoji = e },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(e, fontSize = 16.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        db.addHabit(name, emoji, target.toIntOrNull() ?: 1)
                        refreshTick++
                        showAdd = false
                    }
                }) {
                    Text("Create", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }
}
