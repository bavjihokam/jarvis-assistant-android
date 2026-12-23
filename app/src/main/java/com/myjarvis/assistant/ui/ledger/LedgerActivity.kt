package com.myjarvis.assistant.ui.ledger

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.ReminderReceiver
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LedgerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                LedgerScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun LedgerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    var tab by remember { mutableIntStateOf(0) }
    var reminders by remember { mutableStateOf(db.getReminders()) }
    var expenses by remember { mutableStateOf(db.getExpenses()) }
    var showAdd by remember { mutableStateOf(false) }

    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    if (showAdd) {
        if (tab == 0) {
            var title by remember { mutableStateOf("") }
            var mins by remember { mutableStateOf("15") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                containerColor = p.cardBg,
                shape = RoundedCornerShape(24.dp),
                title = { Text("New Reminder", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("What to remind?", fontFamily = JarvisSerif) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mins,
                            onValueChange = { mins = it.filter { c -> c.isDigit() } },
                            label = { Text("In how many minutes?", fontFamily = JarvisSerif) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val m = mins.toLongOrNull()?.coerceAtLeast(1L) ?: 10L
                        if (title.isNotBlank()) {
                            val t = System.currentTimeMillis() + m * 60_000L
                            val id = db.addReminder(title.trim(), t)
                            ReminderReceiver.schedule(context, id, title.trim(), t)
                            reminders = db.getReminders()
                            showAdd = false
                            Toast.makeText(context, "Reminder set in $m min", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Schedule", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showAdd = false }) { Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary) }
                }
            )
        } else {
            var amount by remember { mutableStateOf("") }
            var note by remember { mutableStateOf("") }
            var cat by remember { mutableStateOf("Food") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                containerColor = p.cardBg,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Log Expense (₹)", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Amount (₹)", fontFamily = JarvisSerif) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Food", "Travel", "Bills", "Shopping", "General").forEach { c ->
                                val sel = cat == c
                                Surface(
                                    onClick = { cat = c },
                                    shape = CircleShape,
                                    color = if (sel) p.badgeAccentBg else p.cardBgSoft,
                                    border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                                ) {
                                    Text(
                                        c, fontFamily = JarvisSerif, fontSize = 12.sp,
                                        color = if (sel) p.accent else p.textPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Note (e.g. Chai & snacks)", fontFamily = JarvisSerif) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val a = amount.toDoubleOrNull() ?: 0.0
                        if (a > 0) {
                            db.addExpense(a, cat, note.ifBlank { cat })
                            expenses = db.getExpenses()
                            showAdd = false
                        }
                    }) { Text("Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showAdd = false }) { Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary) }
                }
            )
        }
    }

    JarvisSubScaffold(
        title = "Reminders & Ledger",
        subtitle = "Voice Reminders • Daily INR Expense Tracker",
        onBack = onBack,
        trailing = {
            Text(
                text = "+ ADD",
                fontFamily = JarvisSerif,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.accent,
                modifier = Modifier
                    .clickable { showAdd = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(0 to "Reminders (${reminders.size})", 1 to "Expenses (${expenses.size})").forEach { (idx, label) ->
                    val sel = tab == idx
                    Surface(
                        onClick = { tab = idx },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.2.dp, if (sel) p.accent else p.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) p.accent else p.textPrimary
                            )
                        }
                    }
                }
            }

            if (tab == 0) {
                if (reminders.isEmpty()) {
                    JarvisCard {
                        Text(
                            "No reminders yet. Say \"Remind me in 10 minutes to drink water\" or tap + ADD.",
                            fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(reminders, key = { it.id }) { rem ->
                            JarvisCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            db.toggleReminderDone(rem.id, !rem.done)
                                            reminders = db.getReminders()
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            if (rem.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            null,
                                            tint = if (rem.done) p.badgeGreenText else p.accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rem.title,
                                            fontFamily = JarvisSerif,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            textDecoration = if (rem.done) TextDecoration.LineThrough else TextDecoration.None,
                                            color = if (rem.done) p.textSecondary else p.textPrimary
                                        )
                                        Text(
                                            text = fmt.format(Date(rem.triggerAt)),
                                            fontFamily = JarvisSerif,
                                            fontSize = 12.sp,
                                            color = p.textSecondary
                                        )
                                    }
                                    IconButton(onClick = {
                                        db.deleteReminder(rem.id)
                                        reminders = db.getReminders()
                                    }) {
                                        Icon(Icons.Rounded.Delete, "Delete", tint = p.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val todayTotal = db.getTodayExpenseTotal()
                val allTotal = expenses.sumOf { it.amount }
                JarvisCard(modifier = Modifier.padding(bottom = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("TODAY'S SPEND", fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                            Text("₹${"%.0f".format(todayTotal)}", fontFamily = JarvisSerif, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("TOTAL LOGGED", fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                            Text("₹${"%.0f".format(allTotal)}", fontFamily = JarvisSerif, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        }
                    }
                }
                if (expenses.isEmpty()) {
                    JarvisCard {
                        Text(
                            "No expenses logged yet. Say \"Spent 250 on chai\" or \"300 rupaye petrol par kharch huye\".",
                            fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(expenses, key = { it.id }) { exp ->
                            JarvisCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${exp.note} (${exp.category})",
                                            fontFamily = JarvisSerif,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = p.textPrimary
                                        )
                                        Text(
                                            text = fmt.format(Date(exp.createdAt)),
                                            fontFamily = JarvisSerif,
                                            fontSize = 12.sp,
                                            color = p.textSecondary
                                        )
                                    }
                                    Text(
                                        text = "₹${"%.0f".format(exp.amount)}",
                                        fontFamily = JarvisSerif,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.accent
                                    )
                                    IconButton(onClick = {
                                        db.deleteExpense(exp.id)
                                        expenses = db.getExpenses()
                                    }) {
                                        Icon(Icons.Rounded.Delete, "Delete", tint = p.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
