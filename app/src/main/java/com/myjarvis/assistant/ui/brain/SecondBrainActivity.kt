package com.myjarvis.assistant.ui.brain

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.rag.SecondBrainEngine
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch

class SecondBrainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                SecondBrainScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun SecondBrainScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    var refreshTick by remember { mutableIntStateOf(0) }
    var busyImport by remember { mutableStateOf(false) }
    var noteTitle by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }

    val docs = remember(refreshTick) { db.getKnowledgeDocs() }

    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            busyImport = true
            scope.launch {
                val (ok, msg) = SecondBrainEngine.importDocumentFromUri(context, uri)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                busyImport = false
                if (ok) refreshTick++
            }
        }
    }

    JarvisSubScaffold(
        title = "Second Brain (RAG)",
        subtitle = "Personal PDF & Docs Knowledge Library",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // 1. Ask Second Brain Q&A
            JarvisSectionHeader("Ask Your Documents")
            JarvisCard {
                Text(
                    "Ask anything across all imported PDFs, resumes & study notes — or by voice: \"Mere resume me last project kya tha?\"",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ask a question about your docs...", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                JarvisGradientButton(
                    text = if (asking) "Searching Second Brain..." else "Search & Answer with Citations",
                    enabled = question.isNotBlank() && !asking,
                    onClick = {
                        asking = true
                        answer = ""
                        scope.launch {
                            val (_, ans) = SecondBrainEngine.askSecondBrain(question)
                            answer = ans
                            asking = false
                        }
                    }
                )
                if (asking) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = p.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Retrieving local chunks & synthesizing...", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                }
                if (answer.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.cardBgSoft, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SECOND BRAIN ANSWER", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(answer, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary, lineHeight = 19.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            // 2. Import PDF/Text or Paste Study Note
            JarvisSectionHeader("Import Knowledge")
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.UploadFile, null, tint = p.accent, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (busyImport) "Indexing PDF/File..." else "Import PDF or Text File",
                            fontFamily = JarvisSerif,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                    }
                    JarvisPillButton(
                        text = if (busyImport) "Busy..." else "Pick File",
                        onClick = {
                            if (!busyImport) {
                                docPicker.launch(arrayOf("application/pdf", "text/plain", "text/markdown", "text/csv"))
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = noteTitle,
                    onValueChange = { noteTitle = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Or quick-add Study Note / Resume Title", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = noteContent,
                    onValueChange = { noteContent = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Paste text, formulas, or personal notes...", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    minLines = 3,
                    maxLines = 6,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                JarvisPillButton(
                    text = "Save Note to Second Brain",
                    onClick = {
                        if (noteContent.isNotBlank()) {
                            db.addKnowledgeDoc(noteTitle.ifBlank { "Study Note" }, "NOTE", noteContent)
                            Toast.makeText(context, "Saved to Second Brain!", Toast.LENGTH_SHORT).show()
                            noteTitle = ""; noteContent = ""; refreshTick++
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            JarvisSectionHeader("Indexed Documents (${docs.size})")
            if (docs.isEmpty()) {
                JarvisCard {
                    Text(
                        "No documents indexed yet. Pick a PDF/text file or paste your notes above.",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary
                    )
                }
            } else {
                docs.forEach { doc ->
                    JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, null, tint = p.accent, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text(
                                    "${doc.sourceType} • ${doc.content.length} chars indexed",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = p.textSecondary
                                )
                            }
                            IconButton(onClick = { db.deleteKnowledgeDoc(doc.id); refreshTick++ }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
