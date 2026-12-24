package com.myjarvis.assistant.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.location.LocationManager
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.text.font.FontFamily
import com.myjarvis.assistant.automation.LocalFastPathRouter
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.routines.RoutinesActivity
import java.io.ByteArrayOutputStream
import java.util.Locale
import androidx.core.content.ContextCompat
import com.google.gson.JsonParser
import com.myjarvis.assistant.BuildConfig
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.data.model.JarvisPersona
import com.myjarvis.assistant.ui.memory.MemoryActivity
import com.myjarvis.assistant.ui.permission.PermissionActivity
import com.myjarvis.assistant.ui.settings.ApiConnectionActivity
import com.myjarvis.assistant.ui.settings.HandsFreeActivity
import com.myjarvis.assistant.ui.settings.OverlayAvatarActivity
import com.myjarvis.assistant.ui.settings.PersonaActivity
import com.myjarvis.assistant.ui.settings.PrivacyShieldActivity
import com.myjarvis.assistant.ui.theme.CurvedBottomNavBar
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisPalettes
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSettingsRow
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.JarvisWordmark
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.speech.tts.TextToSpeech
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.runtime.DisposableEffect
import com.myjarvis.assistant.automation.DailyBriefingData
import com.myjarvis.assistant.automation.DailyBriefingEngine
import com.myjarvis.assistant.automation.RoutineScheduler
import com.myjarvis.assistant.ui.battery.BatteryHealthActivity
import com.myjarvis.assistant.ui.clipboard.ClipboardActivity
import com.myjarvis.assistant.ui.composer.ComposerActivity
import com.myjarvis.assistant.ui.contacts.ContactAliasActivity
import com.myjarvis.assistant.ui.driving.DrivingHudActivity
import com.myjarvis.assistant.ui.focus.FocusActivity
import com.myjarvis.assistant.ui.habits.HabitsActivity
import com.myjarvis.assistant.ui.agent.AutonomousAgentActivity
import com.myjarvis.assistant.ui.brain.SecondBrainActivity
import com.myjarvis.assistant.ui.diagnostics.CyberDiagnosticsActivity
import com.myjarvis.assistant.ui.interpreter.FaceToFaceInterpreterActivity
import com.myjarvis.assistant.ui.ledger.LedgerActivity
import com.myjarvis.assistant.ui.macros.MacroStudioActivity
import com.myjarvis.assistant.ui.memos.VoiceMemoActivity
import com.myjarvis.assistant.ui.scanner.DocumentScannerActivity
import com.myjarvis.assistant.ui.sensors.SensorGuardianActivity
import com.myjarvis.assistant.ui.sos.SosGuardianActivity
import com.myjarvis.assistant.ui.translator.TranslatorActivity
import com.myjarvis.assistant.ui.triggers.SmartTriggersActivity
import com.myjarvis.assistant.ui.usage.UsageStatsActivity
import com.myjarvis.assistant.ui.vault.PrivateVaultActivity
import com.myjarvis.assistant.ui.voice.VoiceEnrollmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)
    private var initialTabRequest by mutableIntStateOf(-1)
    private var sharedPrompt by mutableStateOf<String?>(null)
    private var sharedImageJpeg by mutableStateOf<ByteArray?>(null)

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RoutineScheduler.rescheduleAll(this)
        handleIncomingIntent(intent)
        setContent {
            JarvisTheme {
                JarvisRootShell(
                    resumeTick = resumeTick,
                    requestedTab = initialTabRequest,
                    onConsumeRequestedTab = { initialTabRequest = -1 },
                    sharedPrompt = sharedPrompt,
                    sharedImageJpeg = sharedImageJpeg,
                    onConsumeShared = { sharedPrompt = null; sharedImageJpeg = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val tabReq = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
        if (tabReq in 0..3) initialTabRequest = tabReq

        when (intent.action) {
            Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND -> {
                if (JarvisApp.instance.prefs.geminiApiKey.isNotBlank()) {
                    JarvisConversationService.sendAction(this, JarvisConversationService.ACTION_START_CONVERSATION)
                }
            }
            Intent.ACTION_SEND -> {
                initialTabRequest = 1 // Jump straight to Chat tab
                val type = intent.type.orEmpty()
                if (type.startsWith("text/")) {
                    val txt = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    if (txt.isNotBlank()) {
                        sharedPrompt = "Summarize and explain this:\n$txt"
                    }
                } else if (type.startsWith("image/")) {
                    @Suppress("DEPRECATION")
                    val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    if (uri != null) {
                        sharedImageJpeg = decodeUriToJpeg(uri)
                        sharedPrompt = "Analyze and explain this image"
                    }
                } else if (type == "application/pdf") {
                    @Suppress("DEPRECATION")
                    val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    if (uri != null) {
                        sharedImageJpeg = renderPdfFirstPageToJpeg(uri)
                        sharedPrompt = "Summarize and explain this shared PDF document"
                    }
                }
            }
        }
    }

    private fun decodeUriToJpeg(uri: Uri): ByteArray? = try {
        contentResolver.openInputStream(uri)?.use { stream ->
            val bmp = BitmapFactory.decodeStream(stream) ?: return null
            val scale = minOf(1f, 1024f / maxOf(bmp.width, bmp.height))
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            out.toByteArray()
        }
    } catch (_: Exception) { null }

    private fun renderPdfFirstPageToJpeg(uri: Uri): ByteArray? = try {
        val pfd: ParcelFileDescriptor = contentResolver.openFileDescriptor(uri, "r") ?: return null
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val w = page.width.coerceAtMost(1024)
                    val h = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * w).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AndroidColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    bmp.recycle()
                    out.toByteArray()
                }
            }
        }
    } catch (_: Exception) { null }

    companion object {
        const val EXTRA_OPEN_TAB = "extra_open_tab"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JarvisRootShell(
    resumeTick: Int,
    requestedTab: Int = -1,
    onConsumeRequestedTab: () -> Unit = {},
    sharedPrompt: String? = null,
    sharedImageJpeg: ByteArray? = null,
    onConsumeShared: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var selectedTab by remember { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        if (requestedTab in 0..3) {
            selectedTab = requestedTab
            onConsumeRequestedTab()
        }
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showIdentityDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showBriefingDialog by remember { mutableStateOf(false) }
    var refreshLocal by remember { mutableIntStateOf(0) }

    val state by JarvisRuntimeState.state.collectAsState()
    val isMicMuted by JarvisRuntimeState.isMicMuted.collectAsState()

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            if (prefs.geminiApiKey.isBlank()) {
                Toast.makeText(context, "Add your Gemini API Key first", Toast.LENGTH_SHORT).show()
                context.startActivity(Intent(context, ApiConnectionActivity::class.java))
            } else {
                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CONVERSATION)
            }
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_SCREEN_SHARE) {
                putExtra(JarvisConversationService.EXTRA_PROJECTION_CODE, res.resultCode)
                putExtra(JarvisConversationService.EXTRA_PROJECTION_DATA, res.data)
            }
        }
    }

    fun handleMicOrOrbTap() {
        when (state) {
            ConversationState.OFF, ConversationState.ERROR -> {
                val needed = buildList {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (needed.isNotEmpty()) {
                    micPermLauncher.launch(needed.toTypedArray())
                } else if (prefs.geminiApiKey.isBlank()) {
                    Toast.makeText(context, "Configure Gemini API Key to go live", Toast.LENGTH_SHORT).show()
                    context.startActivity(Intent(context, ApiConnectionActivity::class.java))
                } else {
                    JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CONVERSATION)
                }
            }
            ConversationState.STANDBY -> {
                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CONVERSATION)
            }
            else -> {
                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_ENTER_STANDBY)
            }
        }
    }

    // Dialogs & Bottom Sheets
    if (showLanguageDialog) {
        LanguagePickerDialog(
            current = prefs.spokenLanguage,
            onSelect = { lang ->
                prefs.spokenLanguage = lang
                refreshLocal++
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = p.bgTop,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ThemePickerSheetContent(
                onDismiss = { showThemeSheet = false; refreshLocal++ }
            )
        }
    }

    if (showIdentityDialog) {
        AppIdentityDialog(context = context, onDismiss = { showIdentityDialog = false })
    }

    if (showBriefingDialog) {
        DailyBriefingDialog(onDismiss = { showBriefingDialog = false })
    }

    if (showEditNameDialog) {
        var tempName by remember { mutableStateOf(prefs.preferredUserName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = p.cardBg,
            title = { Text("Operator Name", fontFamily = JarvisSerif, color = p.textPrimary) },
            text = {
                OutlinedTextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    singleLine = true,
                    label = { Text("Preferred Name") },
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.preferredUserName = tempName
                    refreshLocal++
                    showEditNameDialog = false
                }) { Text("Save", color = p.accent, fontFamily = JarvisSerif, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = p.textSecondary, fontFamily = JarvisSerif)
                }
            }
        )
    }

    val live = state != ConversationState.OFF && state != ConversationState.ERROR

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> HomeTabScreen(
                    tick = resumeTick + refreshLocal,
                    onOpenChat = { selectedTab = 1 },
                    onOpenSettings = { selectedTab = 2 },
                    onOrbTap = { handleMicOrOrbTap() },
                    onScreenShare = {
                        if (JarvisRuntimeState.screenShareActive.value) {
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_STOP_SCREEN_SHARE)
                        } else {
                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                        }
                    },
                    onOpenMemories = { context.startActivity(Intent(context, MemoryActivity::class.java)) },
                    onOpenLanguage = { showLanguageDialog = true }
                )
                1 -> ChatTabScreen(
                    tick = resumeTick + refreshLocal,
                    incomingPrompt = sharedPrompt,
                    incomingImage = sharedImageJpeg,
                    onConsumeIncoming = onConsumeShared
                )
                2 -> SettingsTabScreen(
                    tick = resumeTick + refreshLocal,
                    onOpenLanguage = { showLanguageDialog = true },
                    onOpenTheme = { showThemeSheet = true },
                    onOpenIdentity = { showIdentityDialog = true },
                    onEditName = { showEditNameDialog = true },
                    onOpenBriefing = { showBriefingDialog = true }
                )
                3 -> UpdatesTabScreen()
            }
        }

        CurvedBottomNavBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            isMicLive = live,
            isMicMuted = isMicMuted,
            onMicClick = { handleMicOrOrbTap() }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HomeTabScreen(
    tick: Int,
    onOpenChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOrbTap: () -> Unit,
    onScreenShare: () -> Unit,
    onOpenMemories: () -> Unit,
    onOpenLanguage: () -> Unit
) {
    val p = LocalJarvisPalette.current
    val prefs = JarvisApp.instance.prefs
    val scope = rememberCoroutineScope()

    @Suppress("UNUSED_VARIABLE")
    val forceRecompose = tick

    val state by JarvisRuntimeState.state.collectAsState()
    val audioLevel by JarvisRuntimeState.audioLevel.collectAsState()
    val screenShareActive by JarvisRuntimeState.screenShareActive.collectAsState()
    val themeId by prefs.themeFlow.collectAsState()

    var tempDisplay by remember { mutableStateOf("--°C") }
    var weatherHeadline by remember { mutableStateOf("Live Weather • Tap to retry") }
    var weatherSub by remember { mutableStateOf("Tap to refresh live atmosphere") }

    val context = LocalContext.current
    val cameraVisionActive by JarvisRuntimeState.cameraVisionActive.collectAsState()
    val cameraFront by JarvisRuntimeState.cameraLensFront.collectAsState()
    val camPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CAMERA_VISION) {
                putExtra(JarvisConversationService.EXTRA_CAMERA_FRONT, false)
            }
        } else {
            Toast.makeText(context, "Camera permission required for Live Eye", Toast.LENGTH_SHORT).show()
        }
    }

    fun fetchWeather() {
        weatherHeadline = "Live Weather • Syncing..."
        scope.launch(Dispatchers.IO) {
            try {
                var lat = 28.6139
                var lon = 77.2090
                var cityLabel = "Live Atmosphere"
                val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (hasLoc) {
                    try {
                        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                            ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                        if (loc != null) {
                            lat = loc.latitude
                            lon = loc.longitude
                            @Suppress("DEPRECATION")
                            val addr = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                            cityLabel = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Local Weather"
                        }
                    } catch (_: Exception) {
                    }
                }
                val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
                val req = Request.Builder()
                    .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true")
                    .build()
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val cw = JsonParser.parseString(body).asJsonObject.getAsJsonObject("current_weather")
                    val t = cw?.get("temperature")?.asDouble?.toInt()
                    val w = cw?.get("windspeed")?.asDouble?.toInt()
                    withContext(Dispatchers.Main) {
                        if (t != null) {
                            tempDisplay = "${t}°C"
                            weatherHeadline = "$cityLabel • Clear"
                            weatherSub = "Wind ${w ?: 6} km/h • Tap to refresh"
                        } else {
                            weatherHeadline = "Live Weather • Tap to retry"
                        }
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    weatherHeadline = "Live Weather • Tap to retry"
                    weatherSub = "Tap to refresh live atmosphere"
                }
            }
        }
    }

    LaunchedEffect(Unit) { fetchWeather() }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        // Top Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = onOpenChat,
                shape = RoundedCornerShape(16.dp),
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ChatBubbleOutline, "Chat", tint = p.textPrimary, modifier = Modifier.size(22.dp))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                JarvisWordmark(fontSizeSp = 34)
                Text(
                    text = "$greeting, ${prefs.preferredUserName}",
                    fontFamily = JarvisSerif,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
            }
            Surface(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(16.dp),
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = p.textPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Centerpiece Native 120fps 3D Sparkling Particle Orb (zero WebView blank bug!)
        JarvisParticleOrb(
            themeId = themeId,
            state = state,
            audioLevel = audioLevel,
            onClick = onOrbTap,
            modifier = Modifier.size(236.dp)
        )

        // Status Pill
        Surface(
            onClick = onOrbTap,
            shape = CircleShape,
            color = p.cardBg,
            border = BorderStroke(1.dp, p.border)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (state == ConversationState.OFF) Color(0xFF6B7B8C) else p.accent)
                )
                Text(
                    text = state.badgeText,
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = if (state == ConversationState.OFF) Color(0xFF7A8B9C) else p.accent
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (state == ConversationState.OFF) "Tap mic or orb to power on" else JarvisRuntimeState.lastJarvisText.collectAsState().value,
            fontFamily = JarvisSerif,
            fontSize = 13.sp,
            color = p.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Live Weather Card
        Surface(
            onClick = { fetchWeather() },
            shape = RoundedCornerShape(22.dp),
            color = p.cardBg,
            border = BorderStroke(1.dp, p.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tempDisplay,
                    fontFamily = JarvisSerif,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = weatherHeadline,
                        fontFamily = JarvisSerif,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = weatherSub,
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        color = p.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Icon(Icons.Rounded.WbSunny, null, tint = p.accent, modifier = Modifier.size(30.dp))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3 Quick Action Cards Row (Screen | Memories | Language)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickTileCard(
                icon = Icons.Rounded.ScreenShare,
                title = "Screen",
                subtitle = if (screenShareActive) "Live ON" else "Share screen",
                active = screenShareActive,
                modifier = Modifier.weight(1f),
                onClick = onScreenShare
            )
            QuickTileCard(
                icon = Icons.Rounded.Layers,
                title = "Memories",
                subtitle = "Recall Core",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onOpenMemories
            )
            QuickTileCard(
                icon = Icons.Rounded.Language,
                title = "Language",
                subtitle = prefs.spokenLanguage.substringBefore(" "),
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onOpenLanguage
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Power Strip: Live Camera Vision + Voice Routines
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = {
                    if (cameraVisionActive) {
                        JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_STOP_CAMERA_VISION)
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CAMERA_VISION) {
                            putExtra(JarvisConversationService.EXTRA_CAMERA_FRONT, false)
                        }
                    } else {
                        camPermLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier.weight(1f).height(46.dp),
                shape = CircleShape,
                color = if (cameraVisionActive) p.badgeAccentBg else p.cardBg,
                border = BorderStroke(1.dp, if (cameraVisionActive) p.accent else p.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.CameraAlt, null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (cameraVisionActive) "Camera ON (${if (cameraFront) "Front" else "Rear"})" else "Camera Eye",
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (cameraVisionActive) {
                Surface(
                    onClick = {
                        JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_FLIP_CAMERA_VISION)
                    },
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    color = p.cardBg,
                    border = BorderStroke(1.dp, p.accent)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.FlipCameraAndroid, "Flip Camera", tint = p.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Surface(
                onClick = { context.startActivity(Intent(context, RoutinesActivity::class.java)) },
                modifier = Modifier.weight(1f).height(46.dp),
                shape = CircleShape,
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Routines",
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun JarvisParticleOrb(
    themeId: String,
    state: ConversationState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    ConversationState.OFF -> 18000
                    ConversationState.STANDBY -> 12000
                    ConversationState.LISTENING, ConversationState.SPEAKING -> 6500
                    ConversationState.THINKING, ConversationState.EXECUTING -> 4800
                    else -> 9000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rotation"
    )

    data class OrbPt(val x: Float, val y: Float, val z: Float, val seed: Float, val outer: Boolean)
    val points = remember {
        val list = ArrayList<OrbPt>(1450)
        val mainCount = 1380
        val golden = (PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until mainCount) {
            val y = 1f - (i.toFloat() / (mainCount - 1)) * 2f
            val rad = sqrt((1f - y * y).coerceAtLeast(0f))
            val jitter = ((i * 37 % 100) / 100f - 0.5f) * 0.24f
            val theta = golden * i + jitter
            val rJitter = 0.94f + ((i * 53 % 100) / 100f) * 0.12f
            list.add(
                OrbPt(
                    x = cos(theta) * rad * rJitter,
                    y = y * rJitter,
                    z = sin(theta) * rad * rJitter,
                    seed = (i * 19 % 360) * (PI.toFloat() / 180f),
                    outer = false
                )
            )
        }
        // Subtle outer floating dust sparks
        for (i in 0 until 55) {
            val y = 1f - (i.toFloat() / 54f) * 2f
            val rad = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = golden * (i + 17)
            val r = 1.15f + ((i * 29 % 100) / 100f) * 0.34f
            list.add(OrbPt(cos(theta) * rad * r, y * r, sin(theta) * rad * r, i.toFloat(), true))
        }
        list
    }

    data class OrbPalette(
        val c1: Color, val c2: Color, val c3: Color,
        val auraA: Color, val ringOuter: Color, val ringInner: Color
    )
    val pal = when (themeId.lowercase()) {
        "light" -> OrbPalette(
            Color(0xFF3B82F6), Color(0xFF7C3AED), Color(0xFF06B6D4),
            Color(0x3660A5FA), Color(0x55818CF8), Color(0x3838BDF8)
        )
        "dark" -> OrbPalette(
            Color(0xFF00E5FF), Color(0xFFA855F7), Color(0xFF38BDF8),
            Color(0x3800E5FF), Color(0x6600E5FF), Color(0x44A855F7)
        )
        "red" -> OrbPalette(
            Color(0xFFF43F5E), Color(0xFFF97316), Color(0xFFFB7185),
            Color(0x38F43F5E), Color(0x66F43F5E), Color(0x44FB923C)
        )
        else -> OrbPalette(
            Color(0xFFC9507A), Color(0xFFE07152), Color(0xFF9C59B6),
            Color(0x38E592BA), Color(0x66B985D4), Color(0x40E28B82)
        )
    }
    val c1 = pal.c1; val c2 = pal.c2; val c3 = pal.c3
    val auraA = pal.auraA; val ringOuter = pal.ringOuter; val ringInner = pal.ringInner

    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseR = minOf(size.width, size.height) * 0.355f
            val breathe = 1f + sin(phase * 2f) * 0.018f + audioLevel * 0.16f
            val sphereR = baseR * breathe

            // Soft luminous pastel aura behind the sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auraA, auraA.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = baseR * 1.42f
                ),
                radius = baseR * 1.42f,
                center = Offset(cx, cy)
            )

            // Concentric delicate lilac & coral orbital rings
            drawCircle(
                color = ringOuter,
                radius = baseR * 1.24f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = ringInner,
                radius = baseR * 1.13f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.1.dp.toPx())
            )

            val cosY = cos(phase)
            val sinY = sin(phase)
            val tiltX = 0.22f * sin(phase * 0.5f)
            val cosX = cos(tiltX)
            val sinX = sin(tiltX)

            for (pt in points) {
                // Rotate around Y then X
                val rx = pt.x * cosY - pt.z * sinY
                val rz1 = pt.x * sinY + pt.z * cosY
                val ry = pt.y * cosX - rz1 * sinX
                val rz = pt.y * sinX + rz1 * cosX

                val depth = (rz + 1.5f) / 2.5f // ~0.2 back .. 1.0 front
                val persp = 2.6f / (2.6f - rz * 0.65f)
                val ripple = 1f + sin(phase * 3f + pt.seed) * (0.012f + audioLevel * 0.06f)

                val sx = cx + rx * sphereR * persp * ripple
                val sy = cy + ry * sphereR * persp * ripple

                val tColor = ((ry + 1f) * 0.5f).coerceIn(0f, 1f)
                val dotColor = if (pt.outer) c3 else lerp(c1, lerp(c2, c3, tColor), ((rx + 1f) * 0.5f).coerceIn(0f, 1f))
                val alpha = if (pt.outer) (0.35f + depth * 0.45f).coerceIn(0.15f, 0.85f)
                else (0.16f + depth * 0.78f).coerceIn(0.14f, 0.94f)
                val dotRadius = if (pt.outer) (1.4f + depth * 1.6f).dp.toPx() * 0.6f
                else (0.85f + depth * 1.55f).dp.toPx() * 0.72f

                drawCircle(
                    color = dotColor.copy(alpha = alpha),
                    radius = dotRadius,
                    center = Offset(sx, sy)
                )
            }
        }
    }
}

@Composable
private fun QuickTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalJarvisPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(72.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (active) p.badgeAccentBg else p.cardBg,
        border = BorderStroke(1.dp, if (active) p.accent else p.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = p.accent, modifier = Modifier.size(19.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    letterSpacing = (-0.2).sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
                Text(
                    text = subtitle,
                    fontFamily = JarvisSerif,
                    fontSize = 10.5.sp,
                    color = p.textSecondary,
                    maxLines = 2,
                    lineHeight = 13.sp,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTabScreen(
    tick: Int,
    incomingPrompt: String? = null,
    incomingImage: ByteArray? = null,
    onConsumeIncoming: () -> Unit = {}
) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current
    val prefs = JarvisApp.instance.prefs
    val db = JarvisApp.instance.memoryDb
    val scope = rememberCoroutineScope()
    val localRouter = remember { LocalFastPathRouter(context, prefs) }

    var sessions by remember(tick) { mutableStateOf(db.getSessions()) }
    var activeSessionId by remember { mutableStateOf(db.ensureDefaultSession()) }
    var showSessionsSheet by remember { mutableStateOf(false) }

    var turns by remember(tick, activeSessionId) { mutableStateOf(db.getChatHistory(120, activeSessionId)) }
    var input by remember { mutableStateOf("") }
    var codeMode by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var attachedJpeg by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(incomingPrompt, incomingImage) {
        if (!incomingPrompt.isNullOrBlank() || incomingImage != null) {
            if (!incomingPrompt.isNullOrBlank()) input = incomingPrompt
            if (incomingImage != null) attachedJpeg = incomingImage
            onConsumeIncoming()
        }
    }

    if (showSessionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSessionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = p.bgTop,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Chat Sessions", fontFamily = JarvisSerif, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Surface(
                        onClick = {
                            val newId = db.createSession("New Chat")
                            sessions = db.getSessions()
                            activeSessionId = newId
                            turns = emptyList()
                            showSessionsSheet = false
                        },
                        shape = CircleShape,
                        color = p.accent
                    ) {
                        Text(
                            "+ New Chat",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sessions.forEach { s ->
                        val active = s.id == activeSessionId
                        Surface(
                            onClick = {
                                activeSessionId = s.id
                                turns = db.getChatHistory(120, s.id)
                                showSessionsSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) p.badgeAccentBg else p.cardBg,
                            border = BorderStroke(1.dp, if (active) p.accent else p.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = s.title,
                                    fontFamily = JarvisSerif,
                                    fontSize = 15.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        db.deleteSession(s.id)
                                        sessions = db.getSessions()
                                        activeSessionId = db.ensureDefaultSession()
                                        sessions = db.getSessions()
                                        turns = db.getChatHistory(120, activeSessionId)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, "Delete session", tint = p.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream)
                        if (bmp != null) {
                            val maxDim = 1024
                            val scale = minOf(1f, maxDim.toFloat() / maxOf(bmp.width, bmp.height))
                            val scaled = if (scale < 1f) {
                                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                            } else bmp
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                            val bytes = out.toByteArray()
                            if (scaled !== bmp) scaled.recycle()
                            bmp.recycle()
                            withContext(Dispatchers.Main) {
                                attachedJpeg = bytes
                                Toast.makeText(context, "Image attached for Gemini Vision", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    val latestJarvis by JarvisRuntimeState.lastJarvisText.collectAsState()
    var streamingReply by remember { mutableStateOf("") }
    LaunchedEffect(latestJarvis) {
        turns = db.getChatHistory(120, activeSessionId)
    }

    fun sendCurrent() {
        val txt = input.trim()
        if (txt.isEmpty() || sending) return
        val imgBytes = attachedJpeg
        input = ""
        attachedJpeg = null

        val userDisplay = if (imgBytes != null) "[Image] $txt" else txt
        db.addChatTurn("user", userDisplay, activeSessionId)
        db.extractAndSaveFromUtterance(txt)
        sessions = db.getSessions()
        turns = db.getChatHistory(120, activeSessionId)

        // 1. Instant 0.2s Offline Fast-Path (when not in Code Mode and no image attached)
        if (!codeMode && imgBytes == null) {
            val localHit = localRouter.tryExecuteLocally(txt)
            if (localHit != null) {
                db.addChatTurn("jarvis", localHit, activeSessionId)
                turns = db.getChatHistory(120, activeSessionId)
                localRouter.speakLocal(localHit)
                return
            }
        }

        // 2. Pure Direct Gemini REST SSE Streaming (zero thinking delay, live token stream)
        sending = true
        streamingReply = ""
        val historySnapshot = turns
        scope.launch {
            val (_, reply) = GeminiRestChatClient.sendMessageStream(
                prefs = prefs,
                memoryDb = db,
                userText = txt,
                history = historySnapshot,
                codeMode = codeMode,
                attachedImageJpeg = imgBytes,
                onPartial = { partial ->
                    withContext(Dispatchers.Main) {
                        streamingReply = partial
                    }
                }
            )
            db.addChatTurn("jarvis", reply, activeSessionId)
            streamingReply = ""
            turns = db.getChatHistory(120, activeSessionId)
            sending = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = {
                    sessions = db.getSessions()
                    showSessionsSheet = true
                },
                shape = RoundedCornerShape(16.dp),
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Menu, "Chat Sessions", tint = p.textPrimary)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                val activeTitle = sessions.firstOrNull { it.id == activeSessionId }?.title
                Text(
                    text = if (codeMode) "Jarvis Code" else activeTitle ?: "Hi",
                    fontFamily = JarvisSerif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (sending) "Gemini Direct • Generating..." else "Jarvis • Direct Gemini • Active",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary
                )
            }
            Surface(
                onClick = {
                    val newId = db.createSession("New Chat")
                    sessions = db.getSessions()
                    activeSessionId = newId
                    turns = emptyList()
                    Toast.makeText(context, "New chat session created", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(16.dp),
                color = p.cardBg,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "New Chat", tint = p.textPrimary)
                }
            }
        }

        // Messages Area with Rich Code Block Rendering
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(turns, key = { it.id }) { turn ->
                val isUser = turn.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isUser) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.dp, if (isUser) p.accent.copy(alpha = 0.5f) else p.border),
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isUser) "You" else if (turn.role == "tool") "Agent Action" else "Jarvis",
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isUser) p.accent else p.textSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RichChatMessageBody(text = turn.text, context = context)
                        }
                    }
                }
            }
            if (sending) {
                item {
                    if (streamingReply.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = p.cardBg,
                                border = BorderStroke(1.dp, p.accent.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth(0.88f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "Jarvis • Live",
                                        fontFamily = JarvisSerif,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.accent
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    RichChatMessageBody(text = streamingReply, context = context)
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.accent)
                            Text("Jarvis is responding...", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                        }
                    }
                }
            }
        }

        // Message Jarvis Composer Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = p.cardBg,
            border = BorderStroke(1.dp, p.border),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (attachedJpeg != null) {
                    Surface(
                        shape = CircleShape,
                        color = p.badgeAccentBg,
                        border = BorderStroke(1.dp, p.accent),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Image, null, tint = p.accent, modifier = Modifier.size(15.dp))
                            Text("Photo attached", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.accent)
                            Icon(
                                Icons.Rounded.Close,
                                "Remove",
                                tint = p.accent,
                                modifier = Modifier.size(15.dp).clickable { attachedJpeg = null }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    if (input.isEmpty()) {
                        Text(
                            text = if (codeMode) "Ask Jarvis to write or debug code..." else "Message Jarvis",
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            color = p.textSecondary
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = TextStyle(
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            color = p.textPrimary
                        ),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { codeMode = false },
                        shape = CircleShape,
                        color = if (!codeMode) p.cardBgSoft else Color.Transparent,
                        border = BorderStroke(1.dp, if (!codeMode) p.accent else p.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.ChatBubbleOutline, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                            Text("Jarvis", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        onClick = { codeMode = true },
                        shape = CircleShape,
                        color = if (codeMode) p.cardBgSoft else Color.Transparent,
                        border = BorderStroke(1.dp, if (codeMode) p.accent else p.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Code, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                            Text("Code", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Rounded.Add, "Attach photo", tint = p.textPrimary)
                    }
                    Surface(
                        onClick = { sendCurrent() },
                        shape = CircleShape,
                        color = p.accent,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.ArrowUpward, "Send", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RichChatMessageBody(text: String, context: Context) {
    val p = LocalJarvisPalette.current
    val parts = remember(text) {
        val out = mutableListOf<Triple<Boolean, String, String>>() // isCode, lang, body
        val regex = Regex("```([a-zA-Z0-9_+#.-]*)\\n?([\\s\\S]*?)```")
        var lastEnd = 0
        for (m in regex.findAll(text)) {
            if (m.range.first > lastEnd) {
                val prose = text.substring(lastEnd, m.range.first).trim()
                if (prose.isNotEmpty()) out.add(Triple(false, "", prose))
            }
            out.add(Triple(true, m.groupValues[1].ifBlank { "code" }, m.groupValues[2].trim()))
            lastEnd = m.range.last + 1
        }
        if (lastEnd < text.length) {
            val tail = text.substring(lastEnd).trim()
            if (tail.isNotEmpty()) out.add(Triple(false, "", tail))
        }
        if (out.isEmpty()) out.add(Triple(false, "", text))
        out
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (isCode, lang, body) ->
            if (!isCode) {
                Text(
                    text = body,
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textPrimary,
                    lineHeight = 20.sp
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF141824),
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lang.uppercase(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("jarvis_code", body))
                                        Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                                Text("Copy", fontSize = 11.sp, color = Color(0xFF38BDF8))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = body,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFFE2E8F0),
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTabScreen(
    tick: Int,
    onOpenLanguage: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenIdentity: () -> Unit,
    onEditName: () -> Unit,
    onOpenBriefing: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    @Suppress("UNUSED_VARIABLE")
    val forceRecompose = tick

    var silentMode by remember(tick) { mutableStateOf(prefs.silentExecutionMode) }
    val hasVoice = prefs.ownerVoiceVector != null
    val persona = JarvisPersona.fromId(prefs.personaId)
    val themeLabel = when (prefs.appTheme) {
        "light" -> "Light Theme"
        "dark" -> "Dark Theme"
        "red" -> "Red Theme"
        "custom" -> "Custom (${prefs.customBgHex})"
        else -> "Sunset Theme"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Settings & Intelligence",
                    fontFamily = JarvisSerif,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Text(
                    text = "System preferences & neural configuration",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary
                )
            }
            Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(28.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Operator Profile Card
        JarvisCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(62.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = p.cardBgSoft,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Person, null, tint = p.accent, modifier = Modifier.size(30.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(p.badgeGreenText)
                            .border(2.dp, p.cardBg, CircleShape)
                            .align(Alignment.BottomEnd)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = prefs.preferredUserName,
                        fontFamily = JarvisSerif,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Text(
                        text = "JARVIS OPERATOR • PRIMARY USER",
                        fontFamily = JarvisSerif,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = p.textSecondary
                    )
                }
                IconButton(onClick = onEditName) {
                    Icon(Icons.Rounded.Edit, "Edit name", tint = p.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (hasVoice) p.badgeGreenBg else p.cardBgSoft,
                    border = BorderStroke(1.dp, (if (hasVoice) p.badgeGreenText else p.border).copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            null,
                            tint = if (hasVoice) p.badgeGreenText else p.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (hasVoice) "VOICE ENROLLED" else "VOICE NOT SET",
                            fontFamily = JarvisSerif,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasVoice) p.badgeGreenText else p.textSecondary
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = p.badgeAccentBg,
                    border = BorderStroke(1.dp, p.accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.SentimentSatisfiedAlt, null, tint = p.accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = persona.title.uppercase(),
                            fontFamily = JarvisSerif,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.badgeAccentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("Voice & Neural Intelligence")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.Mic,
                title = "Owner Voice Biometrics",
                subtitle = if (hasVoice) "Voice Profile Active • Only you can speak" else "Train 3 samples for owner-only wake",
                badge = if (hasVoice && prefs.enforceOwnerVoice) "ACTIVE" else null,
                badgeGreen = true,
                onClick = { context.startActivity(Intent(context, VoiceEnrollmentActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Language,
                title = "Conversation Language",
                subtitle = prefs.spokenLanguage,
                onClick = onOpenLanguage
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.SentimentSatisfiedAlt,
                title = "AI Persona & Voice",
                subtitle = "${persona.title} • Voice: ${prefs.voiceName}",
                onClick = { context.startActivity(Intent(context, PersonaActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.VolumeOff,
                title = "Silent Execution Mode",
                subtitle = "Execute device commands without vocal reply",
                showDivider = false,
                trailing = {
                    JarvisSwitch(checked = silentMode) {
                        silentMode = it
                        prefs.silentExecutionMode = it
                    }
                },
                onClick = {
                    silentMode = !silentMode
                    prefs.silentExecutionMode = silentMode
                }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("System & Data Engine")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.Power,
                title = "Gemini Live API & Model",
                subtitle = "${prefs.geminiModel.substringAfterLast("/")} • Live WebSocket",
                onClick = { context.startActivity(Intent(context, ApiConnectionActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Storage,
                title = "Neural Memory Bank",
                subtitle = "Search, review and back up learned facts",
                onClick = { context.startActivity(Intent(context, MemoryActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.VerifiedUser,
                title = "System Permissions",
                subtitle = "Microphone, Accessibility, Notifications & System",
                onClick = { context.startActivity(Intent(context, PermissionActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Palette,
                title = "Overlay Avatars",
                subtitle = "Choose a floating avatar or turn the overlay off",
                onClick = { context.startActivity(Intent(context, OverlayAvatarActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Bolt,
                title = "Voice Routines & Auto-Schedules",
                subtitle = "One-phrase macros + daily time & low-battery triggers",
                onClick = { context.startActivity(Intent(context, RoutinesActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Reminders & Expense Ledger",
                subtitle = "Scheduled voice reminders & daily INR spending tracker",
                onClick = { context.startActivity(Intent(context, LedgerActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Translate,
                title = "Live Voice Translator",
                subtitle = "Real-time multilingual voice interpreter (15 languages)",
                onClick = { context.startActivity(Intent(context, TranslatorActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.GridView,
                title = "App Control & Hands-Free",
                subtitle = "WhatsApp, YouTube, Fast-Path, Notification Reader & Assistant",
                showDivider = false,
                onClick = { context.startActivity(Intent(context, HandsFreeActivity::class.java)) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("Next-Gen Autonomous OS (v6.0)")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.RocketLaunch,
                title = "Auto-Pilot & Live Screen Eye",
                subtitle = "Autonomous multi-step UI agent & instant Gemini screen vision",
                badge = "v6.0",
                badgeGreen = true,
                onClick = { context.startActivity(Intent(context, AutonomousAgentActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Dashboard,
                title = "Telemetry HUD, Gestures & Shield",
                subtitle = "Iron-Man floating HUD, Shake/Wave/Flip, Anti-Theft & Caller AI",
                badge = "PRO",
                badgeGreen = true,
                onClick = { context.startActivity(Intent(context, SensorGuardianActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.TouchApp,
                title = "Teach-By-Demo Macro Studio",
                subtitle = "Record taps & app flows once, replay anytime by voice",
                onClick = { context.startActivity(Intent(context, MacroStudioActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Bolt,
                title = "Event-Driven Smart Triggers",
                subtitle = "Auto-run actions on Wi-Fi, Bluetooth, GPS Geofence & App Limits",
                onClick = { context.startActivity(Intent(context, SmartTriggersActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.AutoStories,
                title = "Second Brain (PDF & Docs RAG)",
                subtitle = "Import PDFs, resumes & notes → voice Q&A with citations",
                onClick = { context.startActivity(Intent(context, SecondBrainActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Face-to-Face Dual Interpreter",
                subtitle = "180° split-screen live conversation translator for two speakers",
                onClick = { context.startActivity(Intent(context, FaceToFaceInterpreterActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Radar,
                title = "Cyber Diagnostics & Sensor Radar",
                subtitle = "Wi-Fi dBm radar, Metal Detector, Bubble Level & Large File Hunter",
                showDivider = false,
                onClick = { context.startActivity(Intent(context, CyberDiagnosticsActivity::class.java)) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("Personal OS Suite (v5.0)")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.DocumentScanner,
                title = "Smart Bill & Doc Scanner",
                subtitle = "Gemini Vision OCR → 1-tap Expense, Contact & Notes",
                badge = "NEW",
                badgeGreen = true,
                onClick = { context.startActivity(Intent(context, DocumentScannerActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Shield,
                title = "Emergency SOS Guardian",
                subtitle = "Offline GPS SMS beacon, loud siren & flashlight strobe",
                onClick = { context.startActivity(Intent(context, SosGuardianActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.DirectionsCar,
                title = "Driving & Bike HUD Mode",
                subtitle = "Live GPS speedometer, giant mic, media deck & 1-tap nav",
                onClick = { context.startActivity(Intent(context, DrivingHudActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.LocalFireDepartment,
                title = "Daily Habits & Streaks",
                subtitle = "Voice-loggable habits with 7-day visual heatmap",
                onClick = { context.startActivity(Intent(context, HabitsActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.EditNote,
                title = "AI Message & Email Composer",
                subtitle = "Tone-aware WhatsApp, Email & Leave Application drafter",
                onClick = { context.startActivity(Intent(context, ComposerActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.EnhancedEncryption,
                title = "Biometric Private Vault",
                subtitle = "Fingerprint/PIN locked AES-256 local safe (zero AI leak)",
                onClick = { context.startActivity(Intent(context, PrivateVaultActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Battery Guardian & Device Health",
                subtitle = "Live thermals, charge limit voice alert, RAM & storage",
                showDivider = false,
                onClick = { context.startActivity(Intent(context, BatteryHealthActivity::class.java)) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("Productivity & Wellbeing (v4.0)")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.Newspaper,
                title = "Daily AI Spoken Briefing",
                subtitle = "Live weather, reminders, spending, battery & top headlines",
                onClick = onOpenBriefing
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Timer,
                title = "Focus / Pomodoro Companion",
                subtitle = "Circular study timer with auto DND & streak counter",
                onClick = { context.startActivity(Intent(context, FocusActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Voice Memos & AI Summaries",
                subtitle = "Dictate lectures or ideas → Gemini takeaways & action items",
                onClick = { context.startActivity(Intent(context, VoiceMemoActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Contacts,
                title = "Contact Aliases & Speed Dial",
                subtitle = "Map nicknames (Mummy, Bhai, Boss) for accurate voice calls",
                onClick = { context.startActivity(Intent(context, ContactAliasActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.QueryStats,
                title = "Screen Time & App Usage",
                subtitle = "Today's app usage breakdown & voice screen-time queries",
                onClick = { context.startActivity(Intent(context, UsageStatsActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.ContentPaste,
                title = "Smart Clipboard History",
                subtitle = "Recent copied items with 1-tap Summarize, Translate & Grammar Fix",
                showDivider = false,
                onClick = { context.startActivity(Intent(context, ClipboardActivity::class.java)) }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        JarvisSectionHeader("Appearance & Security")
        JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            JarvisSettingsRow(
                icon = Icons.Rounded.Palette,
                title = "Theme & 3D Orb Colors",
                subtitle = themeLabel,
                onClick = onOpenTheme
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.Lock,
                title = "Privacy & Data Shield",
                subtitle = "On-device biometric processing & TLS encryption",
                onClick = { context.startActivity(Intent(context, PrivacyShieldActivity::class.java)) }
            )
            JarvisSettingsRow(
                icon = Icons.Rounded.VerifiedUser,
                title = "App Identity & Integrity",
                subtitle = "Publisher, app ID and signing certificate status",
                showDivider = false,
                onClick = onOpenIdentity
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "JARVIS INTELLIGENCE OS • v${BuildConfig.VERSION_NAME} PRO",
                fontFamily = JarvisSerif,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.textSecondary
            )
            Text(
                text = "100% Local Privacy & On-Device Biometrics",
                fontFamily = JarvisSerif,
                fontSize = 12.sp,
                color = p.textMuted
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun UpdatesTabScreen() {
    val p = LocalJarvisPalette.current
    val items = listOf(
        Triple("v6.0 AUTO-PILOT & SCREEN EYE", "Autonomous Visual Agent + Zero-Prompt Screen Vision", "Give multi-step goals (\"Open YouTube & search song\") or ask JARVIS to see & explain your current screen — with strict Privacy Shield blocking payment apps."),
        Triple("v6.0 IRON-MAN TELEMETRY HUD", "Live floating Net Speed, RAM %, Temp & Voice Waveform", "Toggle a futuristic draggable HUD pill displaying real-time KB/s–MB/s speed, RAM usage, thermals, and an instant Emergency Stop button."),
        Triple("v6.0 GESTURES & ANTI-THEFT SHIELD", "Double-Shake Wake, Hand Wave, Flip Silence & Intruder Selfie", "Wake JARVIS by shaking twice, wave over proximity sensor, flip face-down to mute, or arm Anti-Theft Guard for siren + silent front-camera intruder capture."),
        Triple("v6.0 TEACH-BY-DEMO MACROS", "Record screen flows once, replay by voice", "Tap Record Macro, demonstrate steps in any app, save it, and say \"Jarvis run macro <name>\" anytime."),
        Triple("v6.0 EVENT SMART TRIGGERS", "Bluetooth, Wi-Fi, GPS Geofence & App Time-Limit Guard", "Auto-launch Driving HUD when earbuds connect, silence phone at office GPS, or launch Focus Mode when Instagram crosses 30 minutes."),
        Triple("v6.0 SECOND BRAIN (LOCAL RAG)", "Import PDFs, Resumes & Study Notes for Voice Q&A", "Local chunk indexing with Gemini Vision PDF OCR — ask JARVIS about your own documents and get cited answers."),
        Triple("v6.0 CALLER INTELLIGENCE", "Incoming Caller Brief Card & Post-Call Follow-Up", "Displays Memory Core notes about callers when the phone rings and offers 1-tap +15m follow-up reminders when calls end."),
        Triple("v6.0 DUAL-SCREEN INTERPRETER", "180° Face-to-Face Live Voice Conversation Translator", "Split-screen translator with rotated guest panel and live bidirectional speech translation in 14 languages."),
        Triple("v6.0 CYBER DIAGNOSTICS LAB", "Wi-Fi Radar, Metal Detector, Bubble Level & Storage Hunter", "Inspect Wi-Fi dBm/IP/speed, detect magnetic fields in µT, level surfaces with gyroscope, and hunt 50MB+ storage hogs."),
        Triple("DOC & BILL SCANNER", "Gemini Vision OCR with 1-tap smart actions", "Snap any receipt, UPI bill, visiting card, or handwritten page to auto-log expenses, save contacts, or set reminders."),
        Triple("SOS GUARDIAN", "100% offline emergency GPS SMS, siren & strobe", "Say \"Jarvis SOS\" or tap the SOS shield to send your live Google Maps location & battery level to emergency guardians."),
        Triple("DRIVING HUD", "Big-button dark cockpit with live GPS speed", "Hands-free car & bike mode featuring a live km/h speedometer, giant mic orb, offline media deck, and 1-tap navigation."),
        Triple("HABITS & STREAKS", "Voice-loggable daily habits with 7-day heatmap", "Track Water, Workout, Reading, or custom habits by voice (\"Jarvis workout done\") — synced into your Morning Briefing."),
        Triple("AI COMPOSER STUDIO", "Tone-aware WhatsApp, Email & Leave drafter", "Dictate your idea, choose tone & language, and send polished drafts to WhatsApp or Gmail in 1 tap."),
        Triple("PRIVATE VAULT", "AES-256-GCM local safe locked by Fingerprint/PIN", "Store Wi-Fi keys, ID notes, and private secrets completely offline with zero AI or cloud exposure."),
        Triple("BATTERY GUARDIAN", "Live thermals, RAM/Storage & charge limit alert", "Monitors battery temperature, voltage, and speaks an unplug alert when your target charge limit (e.g. 85%) is reached."),
        Triple("DAILY BRIEFING", "1-tap spoken weather, tasks, habits & news digest", "Hear your live weather, pending reminders, daily spending, habits, device health, and top India headlines in one briefing."),
        Triple("FOCUS POMODORO", "Deep work timer with auto DND & streaks", "25/5 Pomodoro and 50/10 Deep Work circular ring timer that mutes distractions automatically."),
        Triple("VOICE MEMOS", "Dictate lectures → Gemini bullet summaries", "Capture voice notes and extract structured takeaways and action items with 1 tap."),
        Triple("CONTACT ALIASES", "Custom nicknames for calls & WhatsApp", "Map Mummy, Papa, Bhai, or Boss directly to phone numbers for 100% accurate voice dialing and WhatsApp."),
        Triple("SCREEN TIME GUARD", "Today's app usage & wellbeing stats", "Ask JARVIS \"Aaj maine Instagram kitni der chalaya?\" or inspect today's top apps."),
        Triple("SMART CLIPBOARD", "Local copy history with Gemini quick actions", "1-tap Summarize, Translate, Fix Grammar, or Save to Memory on any copied text.")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Updates",
            fontFamily = JarvisSerif,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = p.textPrimary
        )
        Text(
            text = "Jarvis updates & announcements",
            fontFamily = JarvisSerif,
            fontSize = 14.sp,
            color = p.textSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))
        items.forEach { (tag, title, body) ->
            JarvisCard(modifier = Modifier.padding(bottom = 14.dp)) {
                Text(
                    text = tag,
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = p.accent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    fontFamily = JarvisSerif,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = body,
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textSecondary,
                    lineHeight = 20.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun LanguagePickerDialog(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalJarvisPalette.current
    val langs = listOf(
        "Auto-Detect (Any Language)", "Hinglish", "Hindi", "English", "Marwari / Rajasthani",
        "Telugu", "Tamil", "Kannada", "Malayalam", "Bengali", "Marathi", "Gujarati", "Punjabi", "Urdu"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.cardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "Select Conversation Language",
                fontFamily = JarvisSerif,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary
            )
        },
        text = {
            Column(modifier = Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                langs.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(lang) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = current.equals(lang, ignoreCase = true),
                            onClick = { onSelect(lang) },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(lang, fontFamily = JarvisSerif, fontSize = 16.sp, color = p.textPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ThemePickerSheetContent(onDismiss: () -> Unit) {
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val currentTheme by prefs.themeFlow.collectAsState()
    var hexInput by remember { mutableStateOf(prefs.customBgHex) }

    val presets = listOf(
        Triple("light", "Light", "Crisp studio white • Blue & Violet accents") to Color(0xFFF5F7FB),
        Triple("dark", "Dark", "Deep midnight cosmic • Neon cyan & purple") to Color(0xFF475569),
        Triple("red", "Red", "Obsidian crimson • Laser coral & flame") to Color(0xFF7A5659),
        Triple("sunset", "Sunset", "Warm pastel peach • Coral & magenta twilight") to Color(0xFFFDEEE4)
    )
    val swatches = listOf("#757575", "#7B748F", "#6B8282", "#8C7666", "#F7FAF8", "#FDF4EE")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .navigationBarsPadding()
    ) {
        Text(
            text = "Select App Theme",
            fontFamily = JarvisSerif,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = p.textPrimary
        )
        Text(
            text = "Restyles the entire app and the neural orb",
            fontFamily = JarvisSerif,
            fontSize = 13.sp,
            color = p.textSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))

        presets.forEach { (meta, dotColor) ->
            val (id, name, desc) = meta
            val selected = currentTheme == id
            Surface(
                onClick = { prefs.appTheme = id },
                shape = RoundedCornerShape(22.dp),
                color = p.cardBg,
                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) p.accent else p.border),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.dp, p.border, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text(desc, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(p.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Custom Background HEX card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = p.cardBg,
            border = BorderStroke(1.dp, if (currentTheme == "custom") p.accent else p.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(JarvisPalettes.parseHexColor(hexInput) ?: Color.White)
                            .border(1.dp, p.border, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text("Custom Background", fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Choose any HEX colour (#RRGGBB)", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.border
                        )
                    )
                    Surface(
                        onClick = {
                            if (JarvisPalettes.parseHexColor(hexInput) != null) {
                                prefs.customBgHex = hexInput
                                prefs.appTheme = "custom"
                                onDismiss()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = p.accent,
                        modifier = Modifier.height(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp)) {
                            Text("Apply", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    swatches.forEach { sw ->
                        val c = JarvisPalettes.parseHexColor(sw) ?: Color.Gray
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(1.dp, p.border, CircleShape)
                                .clickable {
                                    hexInput = sw
                                    prefs.customBgHex = sw
                                    prefs.appTheme = "custom"
                                }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AppIdentityDialog(context: Context, onDismiss: () -> Unit) {
    val p = LocalJarvisPalette.current
    val sha256 = remember {
        try {
            @Suppress("DEPRECATION")
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
                ).signingInfo?.apkContentsSigners
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName, PackageManager.GET_SIGNATURES
                ).signatures
            }
            val cert = sigs?.firstOrNull()?.toByteArray()
            if (cert != null) {
                MessageDigest.getInstance("SHA-256").digest(cert)
                    .joinToString("") { "%02X".format(it) }
            } else "Unavailable"
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.cardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "JARVIS App Identity",
                fontFamily = JarvisSerif,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Application ID: ${BuildConfig.APPLICATION_ID}", fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textPrimary)
                Text("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textPrimary)
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 4.dp))
                Text("Current signing certificate SHA-256:", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Text(sha256, fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                Text("Local storage: AES-256 EncryptedSharedPreferences & local SQLite", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DailyBriefingDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current
    var data by remember { mutableStateOf<DailyBriefingData?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(Unit) {
        val engine = TextToSpeech(context.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        tts = engine
        onDispose {
            try { engine.stop(); engine.shutdown() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        data = DailyBriefingEngine.generate(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.cardBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("JARVIS Daily Briefing", fontFamily = JarvisSerif, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
        },
        text = {
            val b = data
            if (b == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
                    Text("Compiling weather, reminders & headlines...", fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary)
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(b.dateLine, fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent)
                    Text("• ${b.weatherLine}", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                    Text("• ${b.remindersLine}", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                    Text("• ${b.expensesLine}", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                    Text("• ${b.deviceLine}", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                    if (b.headlines.isNotEmpty()) {
                        HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 4.dp))
                        Text("TOP HEADLINES", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        b.headlines.forEach { h ->
                            Text("• $h", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary, lineHeight = 18.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                data?.let {
                    tts?.speak(it.spokenScript, TextToSpeech.QUEUE_FLUSH, null, "briefing_speak")
                }
            }) {
                Text("Speak Aloud", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontFamily = JarvisSerif, color = p.textSecondary)
            }
        }
    )
}
