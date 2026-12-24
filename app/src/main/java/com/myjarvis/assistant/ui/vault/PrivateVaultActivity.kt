package com.myjarvis.assistant.ui.vault

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.security.VaultCrypto
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class PrivateVaultActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                PrivateVaultScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun PrivateVaultScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    var unlocked by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(prefs.vaultPinHash.isNotBlank()) }
    var pinBuffer by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var revealedIds by remember { mutableStateOf(setOf<Long>()) }

    val deviceUnlockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            unlocked = true
            pinError = null
        } else {
            pinError = "Device verification cancelled"
        }
    }

    fun tryDeviceBiometricUnlock() {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        @Suppress("DEPRECATION")
        val intent = km.createConfirmDeviceCredentialIntent(
            "Unlock JARVIS Private Vault",
            "Verify your fingerprint, face, or screen lock"
        )
        if (intent != null) {
            deviceUnlockLauncher.launch(intent)
        } else {
            Toast.makeText(context, "Set a device screen lock or use your 4-digit Vault PIN", Toast.LENGTH_SHORT).show()
        }
    }

    fun onPinDigit(d: String) {
        if (pinBuffer.length >= 4) return
        pinError = null
        val next = pinBuffer + d
        pinBuffer = next
        if (next.length == 4) {
            if (!hasPin) {
                prefs.vaultPinHash = VaultCrypto.hashPin(next)
                hasPin = true
                unlocked = true
                pinBuffer = ""
                Toast.makeText(context, "4-digit Vault PIN created & encrypted!", Toast.LENGTH_SHORT).show()
            } else {
                if (VaultCrypto.hashPin(next) == prefs.vaultPinHash) {
                    unlocked = true
                    pinBuffer = ""
                } else {
                    pinError = "Incorrect PIN. Try again."
                    pinBuffer = ""
                }
            }
        }
    }

    JarvisSubScaffold(
        title = "Private Encrypted Vault",
        subtitle = "AES-256-GCM Local Safe • Zero AI / Cloud Exposure",
        onBack = onBack
    ) {
        if (!unlocked) {
            // LOCK SCREEN
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = CircleShape,
                    color = p.badgeAccentBg,
                    border = BorderStroke(1.5.dp, p.accent),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Lock, null, tint = p.accent, modifier = Modifier.size(34.dp))
                    }
                }
                Text(
                    text = if (hasPin) "Enter 4-Digit Vault PIN" else "Create Your 4-Digit Vault PIN",
                    fontFamily = JarvisSerif,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Encrypted with AES-256-GCM inside Android Keystore. Never sent to Gemini or the internet.",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    color = p.textSecondary,
                    textAlign = TextAlign.Center
                )

                // 4 PIN Dots
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (i in 0 until 4) {
                        val filled = i < pinBuffer.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (filled) p.accent else Color.Transparent)
                                .border(1.5.dp, if (filled) p.accent else p.border, CircleShape)
                        )
                    }
                }

                pinError?.let {
                    Text(it, fontFamily = JarvisSerif, fontSize = 13.sp, color = Color(0xFFE11D48), fontWeight = FontWeight.Bold)
                }

                // Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            row.forEach { key ->
                                Surface(
                                    onClick = {
                                        when (key) {
                                            "DEL" -> if (pinBuffer.isNotEmpty()) pinBuffer = pinBuffer.dropLast(1)
                                            "BIO" -> tryDeviceBiometricUnlock()
                                            else -> onPinDigit(key)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = p.cardBg,
                                    border = BorderStroke(1.dp, p.border),
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (key) {
                                            "DEL" -> Icon(Icons.Rounded.Backspace, "Delete", tint = p.textSecondary, modifier = Modifier.size(22.dp))
                                            "BIO" -> Icon(Icons.Rounded.Fingerprint, "Biometric", tint = p.accent, modifier = Modifier.size(28.dp))
                                            else -> Text(key, fontFamily = JarvisSerif, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                JarvisPillButton(
                    text = "Unlock with Fingerprint / Screen Lock",
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = { tryDeviceBiometricUnlock() }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else {
            // UNLOCKED VAULT CONTENT
            val entries = remember(refreshTick) { db.getVaultEntries() }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                JarvisCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, null, tint = p.badgeGreenText, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vault Unlocked • Zero AI Leak", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            Text("${entries.size} AES-256 encrypted local item(s)", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                        }
                        Surface(
                            onClick = { unlocked = false; revealedIds = emptySet() },
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LockOpen, null, tint = p.accent, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Lock", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                            }
                        }
                    }
                }

                JarvisGradientButton(
                    text = "+ Add Encrypted Secret",
                    onClick = { showAddDialog = true }
                )

                if (entries.isEmpty()) {
                    JarvisCard {
                        Text(
                            "Your private vault is empty. Store Wi-Fi passwords, PAN/Aadhaar notes, bank PIN reminders, or private thoughts — 100% encrypted offline.",
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            color = p.textSecondary,
                            lineHeight = 19.sp
                        )
                    }
                } else {
                    entries.forEach { item ->
                        val isVisible = item.id in revealedIds
                        val decrypted = remember(item.id, isVisible) {
                            if (isVisible) VaultCrypto.decrypt(prefs, item.encryptedBlob) else "••••••••••••••"
                        }
                        JarvisCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.category.uppercase(), fontFamily = JarvisSerif, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = p.accent)
                                    Text(item.title, fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                }
                                IconButton(onClick = {
                                    revealedIds = if (isVisible) revealedIds - item.id else revealedIds + item.id
                                }) {
                                    Icon(
                                        if (isVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        "Toggle Reveal",
                                        tint = p.accent
                                    )
                                }
                                IconButton(onClick = {
                                    val secret = VaultCrypto.decrypt(prefs, item.encryptedBlob)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText(item.title, secret))
                                    Toast.makeText(context, "Copied decrypted secret", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = p.textPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    db.deleteVaultEntry(item.id)
                                    refreshTick++
                                }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = p.textMuted, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = decrypted,
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                color = if (isVisible) p.textPrimary else p.textMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.cardBgSoft)
                                    .clickable {
                                        revealedIds = if (isVisible) revealedIds - item.id else revealedIds + item.id
                                    }
                                    .padding(10.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var secret by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Password") }
        val cats = listOf("Password", "ID Card", "Wi-Fi Key", "Secret Note")

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = p.cardBg,
            title = { Text("Add Encrypted Secret", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        cats.forEach { c ->
                            val sel = category == c
                            Surface(
                                onClick = { category = c },
                                shape = CircleShape,
                                color = if (sel) p.badgeAccentBg else p.cardBgSoft,
                                border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                            ) {
                                Text(c.substringBefore(" "), fontFamily = JarvisSerif, fontSize = 11.sp, color = if (sel) p.accent else p.textSecondary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. Home Wi-Fi)") }, singleLine = true)
                    OutlinedTextField(value = secret, onValueChange = { secret = it }, label = { Text("Secret Value / Note") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank() && secret.isNotBlank()) {
                        val enc = VaultCrypto.encrypt(prefs, secret)
                        db.addVaultEntry(title, category, enc)
                        refreshTick++
                        showAddDialog = false
                    }
                }) {
                    Text("Encrypt & Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }
}
