package com.myjarvis.assistant.ui.memory

import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import java.io.File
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.myjarvis.assistant.data.model.MemoryItem
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MemoryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                MemoryCoreScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun MemoryCoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    var memories by remember { mutableStateOf(db.getAllMemories()) }
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val categories = listOf("All", "Personal", "Preferences", "Contacts", "Routines")
    val fmt = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()) }

    val filtered = memories.filter { item ->
        val catOk = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
        val searchOk = search.isBlank() || item.content.contains(search, ignoreCase = true)
        catOk && searchOk
    }

    if (showAddDialog || editingItem != null) {
        val isEdit = editingItem != null
        var textVal by remember(editingItem) { mutableStateOf(editingItem?.content.orEmpty()) }
        var catVal by remember(editingItem) { mutableStateOf(editingItem?.category ?: "Preferences") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false; editingItem = null },
            containerColor = p.cardBg,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    if (isEdit) "Edit Memory" else "Add New Memory",
                    fontFamily = JarvisSerif,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Personal", "Preferences", "Contacts", "Routines").forEach { c ->
                            val sel = catVal.equals(c, ignoreCase = true)
                            Surface(
                                onClick = { catVal = c },
                                shape = CircleShape,
                                color = if (sel) p.badgeAccentBg else p.cardBgSoft,
                                border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                            ) {
                                Text(
                                    c,
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = if (sel) p.accent else p.textSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = textVal,
                        onValueChange = { textVal = it },
                        label = { Text("Memory Fact", fontFamily = JarvisSerif) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (textVal.isNotBlank()) {
                        if (isEdit) db.updateMemory(editingItem!!.id, textVal, catVal)
                        else db.addMemory(catVal, textVal)
                        memories = db.getAllMemories()
                    }
                    showAddDialog = false
                    editingItem = null
                }) {
                    Text("Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false; editingItem = null }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }

    JarvisSubScaffold(
        title = "MEMORY CORE",
        onBack = onBack,
        trailing = {
            Text(
                text = "+ ADD",
                fontFamily = JarvisSerif,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.accent,
                modifier = Modifier
                    .clickable { showAddDialog = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search memories...", fontFamily = JarvisSerif, color = p.textSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.border,
                    focusedContainerColor = p.cardBg,
                    unfocusedContainerColor = p.cardBg
                )
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    val sel = selectedCategory == cat
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.2.dp, if (sel) p.accent else p.border)
                    ) {
                        Text(
                            text = cat,
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) p.accent else p.textPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        try {
                            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                            val file = File(dir, "jarvis-backup.json")
                            file.writeText(db.exportBackupJson(JarvisApp.instance.prefs))
                            Toast.makeText(context, "Backup exported to Downloads/jarvis-backup.json", Toast.LENGTH_LONG).show()
                        } catch (e: Exception) {
                            val f = File(context.getExternalFilesDir(null), "jarvis-backup.json")
                            f.writeText(db.exportBackupJson(JarvisApp.instance.prefs))
                            Toast.makeText(context, "Backup saved: ${f.name}", Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = CircleShape,
                    color = p.cardBg,
                    border = BorderStroke(1.dp, p.accent)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Export Backup", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent)
                    }
                }
                Surface(
                    onClick = {
                        try {
                            val dlFile = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "jarvis-backup.json")
                            val fallback = File(context.getExternalFilesDir(null), "jarvis-backup.json")
                            val src = when {
                                dlFile.exists() -> dlFile
                                fallback.exists() -> fallback
                                else -> null
                            }
                            if (src == null) {
                                Toast.makeText(context, "No jarvis-backup.json found in Downloads", Toast.LENGTH_SHORT).show()
                            } else {
                                val msg = db.importBackupJson(JarvisApp.instance.prefs, src.readText())
                                memories = db.getAllMemories()
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Restore failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = CircleShape,
                    color = p.cardBg,
                    border = BorderStroke(1.dp, p.border)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Restore Backup", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "SAVED MEMORIES (${filtered.size})",
                fontFamily = JarvisSerif,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = p.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                JarvisCard {
                    Text(
                        text = "My memory core is currently clear. Tell Jarvis \"Remember that...\" or tap + ADD above.",
                        fontFamily = JarvisSerif,
                        fontSize = 14.sp,
                        color = p.textSecondary,
                        lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { item ->
                        JarvisCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = p.badgeAccentBg,
                                    border = BorderStroke(1.dp, p.accent.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = item.category.uppercase(),
                                        fontFamily = JarvisSerif,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF2563EB),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = fmt.format(Date(item.createdAt)),
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = p.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { editingItem = item },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, "Edit", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        db.deleteMemory(item.id)
                                        memories = db.getAllMemories()
                                        Toast.makeText(context, "Memory removed", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = item.content,
                                fontFamily = JarvisSerif,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                                lineHeight = 22.sp
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
