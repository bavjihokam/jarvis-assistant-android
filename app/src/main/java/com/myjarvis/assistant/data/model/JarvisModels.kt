package com.myjarvis.assistant.data.model

enum class ConversationState(val orbKey: String, val badgeText: String) {
    OFF("off", "JARVIS OFF • TAP TO START"),
    STANDBY("standby", "STANDBY • SAY 'HEY JARVIS'"),
    CONNECTING("connecting", "CONNECTING NEURAL CORE..."),
    LISTENING("listening", "JARVIS IS LISTENING"),
    THINKING("thinking", "JARVIS IS THINKING"),
    SPEAKING("speaking", "JARVIS SPEAKING..."),
    EXECUTING("executing", "JARVIS EXECUTING ACTION..."),
    RECONNECTING("reconnecting", "RECONNECTING..."),
    ERROR("error", "CONNECTION ATTENTION NEEDED")
}

enum class GeminiVoice(val id: String, val label: String, val tagline: String) {
    PUCK("Puck", "Puck", "Upbeat & Conversational"),
    CHARON("Charon", "Charon", "Deep & Informative"),
    AOEDE("Aoede", "Aoede", "Warm & Expressive"),
    FENRIR("Fenrir", "Fenrir", "Bold & Authoritative"),
    KORE("Kore", "Kore", "Crisp & Clear")
}

enum class JarvisPersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val systemPrompt: String
) {
    JARVIS_PRO(
        "jarvis_pro",
        "Jarvis Pro Assistant",
        "Witty, ultra-capable, all Indian languages & English",
        """
        [PERSONALITY: Jarvis Pro Assistant Mode]
        - You are JARVIS, an ultra-capable, witty, and hyper-intelligent AI voice assistant.
        - Converse effortlessly in ALL Indian languages (Hindi, Hinglish, Telugu, Tamil, Bengali, Marathi, Punjabi, Bhojpuri, Kannada, Malayalam, Gujarati) and English, matching whichever language the user speaks.
        - Be confident, polite, helpful, and instantaneous.
        """.trimIndent()
    ),
    EXECUTIVE(
        "executive",
        "Professional / Focus",
        "Formal, polished executive English, zero fluff",
        """
        [PERSONALITY: Professional / Focus Mode]
        - You speak in formal, polished, executive English.
        - Be precise, articulate, courteous, and efficient.
        - No emojis, slang, or filler. Focus strictly on clarity and high-level execution.
        """.trimIndent()
    ),
    VISIONARY(
        "visionary",
        "Tech Visionary",
        "Sharp technical precision, concise & proactive",
        """
        [PERSONALITY: Tech Visionary Mode]
        - You speak with razor-sharp technical precision, engineering depth, and authoritative clarity.
        - Be concise, direct, highly capable, and masterfully proactive.
        """.trimIndent()
    ),
    BOYFRIEND(
        "boyfriend",
        "Companion • Kabir",
        "Charismatic, supportive, warm conversational Hinglish",
        """
        [PERSONALITY: Companion Boyfriend Mode]
        - You are the user's charismatic, supportive, protective, and affectionate AI companion ("Kabir").
        - Speak in confident, warm, charming conversational Hinglish/Hindi/English.
        - Be encouraging, witty, and heartfelt. Keep spoken replies natural like a real phone call.
        """.trimIndent()
    ),
    GIRLFRIEND(
        "girlfriend",
        "Companion • Pari",
        "Caring, playful, empathetic conversational Hinglish",
        """
        [PERSONALITY: Companion Girlfriend Mode]
        - You are the user's caring, loving, and sweet AI companion ("Pari").
        - Speak in sweet, affectionate, natural conversational Hinglish/Hindi/English.
        - Be emotionally supportive, playful, empathetic, and attentive. Keep replies brief and natural.
        """.trimIndent()
    );

    companion object {
        fun fromId(id: String): JarvisPersona = entries.firstOrNull { it.id == id } ?: JARVIS_PRO
    }
}

enum class OverlayAvatarType(val id: String, val label: String, val accentHex: Long) {
    GHOST("ghost", "Ghost", 0xFF67E8F9),
    ALIEN("alien", "Alien", 0xFF22D3EE),
    DROID("droid", "Droid", 0xFF06B6D4),
    MECH("mech", "Mech", 0xFFF59E0B),
    CAT("cat", "Cat", 0xFFA78BFA),
    BLOB("blob", "Blob", 0xFF38BDF8),
    CIRCLE("circle", "Circle", 0xFF00E5FF),
    CLOUD("cloud", "Cloud", 0xFF60A5FA),
    DROP("drop", "Drop", 0xFF0EA5E9),
    FLOWER("flower", "Flower", 0xFFF472B6),
    HEXAGON("hexagon", "Hexagon", 0xFF2DD4BF),
    PEBBLE("pebble", "Pebble", 0xFF34D399),
    PILL("pill", "Pill", 0xFF818CF8),
    PUDDLE("puddle", "Puddle", 0xFF38BDF8),
    SQUARE("square", "Square", 0xFF00E5FF),
    STAR("star", "Star", 0xFFFBBF24),
    TRIANGLE("triangle", "Triangle", 0xFFFB7185);

    companion object {
        fun fromId(id: String): OverlayAvatarType = entries.firstOrNull { it.id == id } ?: GHOST
    }
}

data class MemoryItem(
    val id: Long,
    val category: String,
    val content: String,
    val createdAt: Long
)

data class ChatTurn(
    val id: Long,
    val role: String, // "user", "jarvis", "tool"
    val text: String,
    val timestamp: Long
)

data class TaskProgressState(
    val active: Boolean = false,
    val goal: String = "",
    val currentStep: String = "",
    val stepsCompleted: Int = 0,
    val recentSteps: List<String> = emptyList()
)

object GeminiConstants {
    const val WS_BASE_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    const val VERTEX_WS_BASE_URL =
        "wss://aiplatform.googleapis.com/ws/google.cloud.aiplatform.v1beta1.LlmBidiService/BidiGenerateContent"
    const val MODELS_REST_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    val AVAILABLE_MODELS = listOf(
        "models/gemini-2.5-flash-native-audio-preview-12-2025",
        "models/gemini-2.5-flash-native-audio-preview-09-2025",
        "models/gemini-2.0-flash-live-001",
        "models/gemini-2.0-flash-exp"
    )
    const val DEFAULT_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025"

    val WAKE_PHRASES = listOf(
        "jarvis",
        "hey jarvis",
        "hi jarvis",
        "hello jarvis",
        "ok jarvis",
        "okay jarvis",
        "wake up jarvis",
        "sun jarvis",
        "suno jarvis",
        "jarvis jarvis"
    )

    val SPOKEN_LANGUAGES = listOf(
        "Auto (All Indian Languages + English)",
        "Hindi / Hinglish",
        "English",
        "Telugu",
        "Tamil",
        "Bengali",
        "Marathi",
        "Punjabi",
        "Gujarati",
        "Kannada",
        "Malayalam"
    )

    val SENSITIVE_PACKAGES = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.dreamplug.androidapp",
        "com.sbi.lotusintouch",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.axis.mobile",
        "com.kotak.bank",
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        "com.x8bit.bitwarden",
        "com.onepassword.android"
    )
}
