package com.myjarvis.assistant.ui.scanner

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.gson.JsonParser
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.ReminderReceiver
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class ScanExtraction(
    val docType: String,
    val title: String,
    val summary: String,
    val extractedText: String,
    val amount: Double,
    val category: String,
    val contactName: String,
    val phone: String,
    val reminderTitle: String,
    val reminderMinutes: Int
)

class DocumentScannerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                DocumentScannerScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun DocumentScannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val modes = listOf("Auto Smart", "Bill / Receipt", "Visiting Card", "Notes OCR")
    var selectedMode by remember { mutableStateOf(modes.first()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var jpegBytes by remember { mutableStateOf<ByteArray?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ScanExtraction?>(null) }

    fun encodeBitmap(bmp: Bitmap): ByteArray {
        val maxDim = 1280
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
        val scaled = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return out.toByteArray()
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            previewBitmap = bmp
            jpegBytes = encodeBitmap(bmp)
            result = null
            errorMsg = null
        }
    }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraLauncher.launch(null)
        else Toast.makeText(context, "Camera permission required to snap receipts", Toast.LENGTH_SHORT).show()
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        previewBitmap = bmp
                        jpegBytes = encodeBitmap(bmp)
                        result = null
                        errorMsg = null
                    }
                }
            } catch (e: Exception) {
                errorMsg = "Could not load image: ${e.message}"
            }
        }
    }

    fun parseResult(raw: String): ScanExtraction {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            val jsonStr = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
            val o = JsonParser.parseString(jsonStr).asJsonObject
            ScanExtraction(
                docType = o.get("docType")?.asString ?: "NOTE",
                title = o.get("title")?.asString?.ifBlank { "Scanned Document" } ?: "Scanned Document",
                summary = o.get("summary")?.asString ?: "",
                extractedText = o.get("extractedText")?.asString ?: cleaned,
                amount = o.get("amount")?.asDouble ?: 0.0,
                category = o.get("category")?.asString?.ifBlank { "General" } ?: "General",
                contactName = o.get("contactName")?.asString ?: "",
                phone = o.get("phone")?.asString ?: "",
                reminderTitle = o.get("reminderTitle")?.asString ?: "",
                reminderMinutes = o.get("reminderMinutes")?.asInt?.coerceIn(5, 10080) ?: 60
            )
        } catch (_: Exception) {
            ScanExtraction(
                docType = "NOTE",
                title = "Scanned Document",
                summary = cleaned.take(260),
                extractedText = cleaned,
                amount = 0.0,
                category = "General",
                contactName = "",
                phone = "",
                reminderTitle = "",
                reminderMinutes = 60
            )
        }
    }

    JarvisSubScaffold(
        title = "Smart Doc & Bill Scanner",
        subtitle = "Gemini Vision OCR → Auto Expense, Contact & Notes",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                modes.forEach { m ->
                    val sel = selectedMode == m
                    Surface(
                        onClick = { selectedMode = m },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = m.substringBefore(" "),
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) p.accent else p.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Capture / Pick Card
            JarvisCard {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = "Document preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.DocumentScanner,
                            null,
                            tint = p.accent,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Snap a Receipt, UPI Bill, Card or Page",
                            fontFamily = JarvisSerif,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                        Text(
                            "Direct Gemini Vision extracts totals, phone numbers & text",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                cameraLauncher.launch(null)
                            } else {
                                camPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = CircleShape,
                        color = p.badgeAccentBg,
                        border = BorderStroke(1.dp, p.accent)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.CameraAlt, null, tint = p.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Camera Snap", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        }
                    }

                    Surface(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = CircleShape,
                        color = p.cardBgSoft,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, tint = p.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        }
                    }
                }
            }

            // Scan trigger
            JarvisGradientButton(
                text = if (scanning) "Analyzing with Gemini Vision..." else "Scan & Extract Smart Actions",
                enabled = jpegBytes != null && !scanning,
                onClick = {
                    val bytes = jpegBytes ?: return@JarvisGradientButton
                    scanning = true
                    errorMsg = null
                    scope.launch {
                        val (ok, raw) = GeminiRestChatClient.analyzeDocumentImage(prefs, bytes, selectedMode)
                        scanning = false
                        if (ok) {
                            result = parseResult(raw)
                        } else {
                            errorMsg = raw
                        }
                    }
                }
            )

            if (scanning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Reading document with direct Gemini Vision...", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                }
            }

            errorMsg?.let { err ->
                JarvisCard {
                    Text(err, fontFamily = JarvisSerif, fontSize = 13.sp, color = Color(0xFFE11D48))
                }
            }

            // Extracted Results & 1-Tap Action Buttons
            result?.let { r ->
                JarvisCard {
                    Surface(
                        shape = CircleShape,
                        color = p.badgeAccentBg,
                        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "${r.docType} DETECTED",
                            fontFamily = JarvisSerif,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(r.title, fontFamily = JarvisSerif, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    if (r.summary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(r.summary, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary, lineHeight = 19.sp)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("1-TAP SMART ACTIONS", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.amount > 0.0) {
                            JarvisGradientButton(
                                text = "Log ₹${"%.0f".format(r.amount)} (${r.category}) to Expense Ledger",
                                onClick = {
                                    db.addExpense(r.amount, r.category, r.title)
                                    Toast.makeText(context, "Logged ₹${"%.0f".format(r.amount)} to Expense Ledger!", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                        if (r.phone.isNotBlank()) {
                            JarvisPillButton(
                                text = "Save Contact: ${r.contactName.ifBlank { r.title }} (${r.phone})",
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                onClick = {
                                    val name = r.contactName.ifBlank { r.title }
                                    db.addContactAlias(name, name, r.phone)
                                    Toast.makeText(context, "Saved $name to Contact Aliases!", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val remTitle = r.reminderTitle.ifBlank { r.title }
                                    val trigger = System.currentTimeMillis() + r.reminderMinutes * 60_000L
                                    val id = db.addReminder(remTitle, trigger)
                                    ReminderReceiver.schedule(context, id, remTitle, trigger)
                                    Toast.makeText(context, "Reminder set in ${r.reminderMinutes}m!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = CircleShape,
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.border)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Rounded.NotificationsActive, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Remind Me", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                }
                            }

                            Surface(
                                onClick = {
                                    db.addMemory("Scanned Doc", "${r.title}: ${r.summary.ifBlank { r.extractedText.take(240) }}")
                                    Toast.makeText(context, "Saved to JARVIS Memory Core!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = CircleShape,
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.border)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Rounded.BookmarkAdd, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Memory", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("JARVIS Scan", r.extractedText))
                                Toast.makeText(context, "Copied extracted OCR text!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Full Extracted Text", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            }
                        }
                    }

                    if (r.extractedText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("RAW OCR TEXT", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.textSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(r.extractedText, fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
