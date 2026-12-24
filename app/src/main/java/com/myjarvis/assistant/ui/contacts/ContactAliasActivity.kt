package com.myjarvis.assistant.ui.contacts

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class ContactAliasActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                ContactAliasScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ContactAliasScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    var aliases by remember { mutableStateOf(db.getContactAliases()) }
    var showAdd by remember { mutableStateOf(false) }

    if (showAdd) {
        var alias by remember { mutableStateOf("") }
        var realName by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = p.cardBg,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Add Contact Alias", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = alias,
                        onValueChange = { alias = it },
                        label = { Text("Voice Nickname (e.g. Mummy, Bhai, Boss)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = realName,
                        onValueChange = { realName = it },
                        label = { Text("Full Name (optional)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number (e.g. +9198...)", fontFamily = JarvisSerif) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (alias.isNotBlank() && phone.isNotBlank()) {
                        db.addContactAlias(alias, realName.ifBlank { alias }, phone)
                        aliases = db.getContactAliases()
                        showAdd = false
                        Toast.makeText(context, "Saved alias \"$alias\"", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary) }
            }
        )
    }

    JarvisSubScaffold(
        title = "Contact Aliases",
        subtitle = "Nicknames for 100% Accurate Voice Calls & WhatsApp",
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
            if (aliases.isEmpty()) {
                JarvisCard {
                    Text(
                        "Add nicknames like \"Mummy\", \"Papa\", \"Bhai\", or \"Boss\" so JARVIS instantly knows who to call or message on WhatsApp even if saved under another name.",
                        fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary, lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(aliases, key = { it.id }) { item ->
                        JarvisCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("\"${item.alias}\"", fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.accent)
                                    Text("${item.contactName} • ${item.phoneNumber}", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                                }
                                Surface(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(item.phoneNumber)}")))
                                    },
                                    shape = CircleShape,
                                    color = p.badgeGreenBg,
                                    border = BorderStroke(1.dp, p.badgeGreenText.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Call, "Call", tint = p.badgeGreenText, modifier = Modifier.padding(8.dp))
                                }
                                Spacer(modifier = Modifier.size(8.dp))
                                Surface(
                                    onClick = {
                                        val clean = item.phoneNumber.replace(Regex("[^0-9+]"), "").removePrefix("+")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$clean")))
                                    },
                                    shape = CircleShape,
                                    color = p.badgeAccentBg,
                                    border = BorderStroke(1.dp, p.accent.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Rounded.ChatBubble, "WhatsApp", tint = p.accent, modifier = Modifier.padding(8.dp))
                                }
                                IconButton(onClick = {
                                    db.deleteContactAlias(item.id)
                                    aliases = db.getContactAliases()
                                }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
