package com.myjarvis.assistant.data.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.myjarvis.assistant.data.model.ChatTurn
import com.myjarvis.assistant.data.model.MemoryItem
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import com.myjarvis.assistant.data.routines.RoutineRepository

data class ChatSession(
    val id: Long,
    val title: String,
    val updatedAt: Long
)

data class ReminderItem(
    val id: Long,
    val title: String,
    val triggerAt: Long,
    val done: Boolean
)

data class ExpenseItem(
    val id: Long,
    val amount: Double,
    val category: String,
    val note: String,
    val createdAt: Long
)

data class VoiceMemoItem(
    val id: Long,
    val title: String,
    val transcript: String,
    val summary: String,
    val createdAt: Long
)

data class ContactAliasItem(
    val id: Long,
    val alias: String,
    val contactName: String,
    val phoneNumber: String
)

data class ClipboardItem(
    val id: Long,
    val text: String,
    val createdAt: Long
)

data class HabitItem(
    val id: Long,
    val name: String,
    val emoji: String,
    val targetPerDay: Int,
    val createdAt: Long
)

data class SosContactItem(
    val id: Long,
    val name: String,
    val phone: String
)

data class VaultEntryItem(
    val id: Long,
    val title: String,
    val category: String,
    val encryptedBlob: String,
    val createdAt: Long
)

data class ChecklistEntry(
    val id: Long,
    val listName: String,
    val itemText: String,
    val done: Boolean,
    val createdAt: Long
)

data class MacroRecord(
    val id: Long,
    val name: String,
    val stepsJson: String,
    val createdAt: Long
)

data class SmartTriggerItem(
    val id: Long,
    val name: String,
    val triggerType: String, // "wifi", "bluetooth", "geofence", "app_limit"
    val conditionValue: String,
    val actionType: String,  // "smart_mode", "open_app", "speak", "driving_hud", "focus_mode", "dnd_on", "ring_silent", "ring_normal"
    val actionPayload: String,
    val enabled: Boolean,
    val createdAt: Long
)

data class KnowledgeDocItem(
    val id: Long,
    val title: String,
    val sourceType: String, // "PDF", "TEXT", "NOTE"
    val content: String,
    val createdAt: Long
)

class MemoryDatabase(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chat_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE chat_turns (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL DEFAULT 1,
                role TEXT NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE reminders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                trigger_at INTEGER NOT NULL,
                done INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE expenses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                amount REAL NOT NULL,
                category TEXT NOT NULL,
                note TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        val cv = ContentValues().apply {
            put("id", 1L)
            put("title", "General Chat")
            put("updated_at", System.currentTimeMillis())
        }
        db.insert("chat_sessions", null, cv)
        createV3Tables(db)
        createV4Tables(db)
        createV5Tables(db)
        createV6Tables(db)
    }

    private fun createV6Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS macros (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                steps_json TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS smart_triggers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                trigger_type TEXT NOT NULL,
                condition_value TEXT NOT NULL,
                action_type TEXT NOT NULL,
                action_payload TEXT NOT NULL DEFAULT '',
                enabled INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS knowledge_docs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                source_type TEXT NOT NULL DEFAULT 'NOTE',
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createV5Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS checklist_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_name TEXT NOT NULL DEFAULT 'Shopping',
                item_text TEXT NOT NULL,
                done INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createV4Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS habits (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                emoji TEXT NOT NULL DEFAULT '✨',
                target_per_day INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS habit_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                habit_id INTEGER NOT NULL,
                date_key TEXT NOT NULL,
                count INTEGER NOT NULL DEFAULT 1,
                UNIQUE(habit_id, date_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sos_contacts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS vault_entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'Secret Note',
                encrypted_blob TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createV3Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS voice_memos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                transcript TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_aliases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                alias TEXT NOT NULL,
                contact_name TEXT NOT NULL,
                phone_number TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS clipboard_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                text TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS chat_sessions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            try {
                db.execSQL("ALTER TABLE chat_turns ADD COLUMN session_id INTEGER NOT NULL DEFAULT 1")
            } catch (_: Exception) {
            }
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS reminders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    trigger_at INTEGER NOT NULL,
                    done INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS expenses (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    amount REAL NOT NULL,
                    category TEXT NOT NULL,
                    note TEXT NOT NULL,
                    created_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            val cv = ContentValues().apply {
                put("id", 1L)
                put("title", "General Chat")
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("chat_sessions", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
        if (oldVersion < 3) {
            createV3Tables(db)
        }
        if (oldVersion < 4) {
            createV4Tables(db)
        }
        if (oldVersion < 5) {
            createV5Tables(db)
        }
        if (oldVersion < 6) {
            createV6Tables(db)
        }
    }

    // ==================== MEMORIES ====================
    fun addMemory(category: String, content: String): Long {
        val clean = content.trim()
        if (clean.isEmpty()) return -1L
        val existing = getAllMemories().firstOrNull { it.content.equals(clean, ignoreCase = true) }
        if (existing != null) return existing.id
        val values = ContentValues().apply {
            put("category", category.ifBlank { "fact" })
            put("content", clean)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("memories", null, values)
    }

    fun getAllMemories(): List<MemoryItem> {
        val list = mutableListOf<MemoryItem>()
        readableDatabase.rawQuery(
            "SELECT id, category, content, created_at FROM memories ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(MemoryItem(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list
    }

    fun deleteMemory(id: Long) {
        writableDatabase.delete("memories", "id = ?", arrayOf(id.toString()))
    }

    fun updateMemory(id: Long, newContent: String, newCategory: String? = null) {
        val clean = newContent.trim()
        if (clean.isEmpty()) return
        val values = ContentValues().apply {
            put("content", clean)
            if (!newCategory.isNullOrBlank()) put("category", newCategory)
        }
        writableDatabase.update("memories", values, "id = ?", arrayOf(id.toString()))
    }

    fun forgetMatching(query: String): Int {
        val clean = query.trim()
        if (clean.isEmpty()) return 0
        return writableDatabase.delete("memories", "LOWER(content) LIKE ?", arrayOf("%${clean.lowercase()}%"))
    }

    fun clearMemories() {
        writableDatabase.delete("memories", null, null)
    }

    // ==================== MULTI-CHAT SESSIONS ====================
    fun ensureDefaultSession(): Long {
        val existing = getSessions()
        if (existing.isNotEmpty()) return existing.first().id
        return createSession("New Chat")
    }

    fun createSession(title: String = "New Chat"): Long {
        val cv = ContentValues().apply {
            put("title", title.trim().ifEmpty { "New Chat" })
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("chat_sessions", null, cv)
    }

    fun getSessions(): List<ChatSession> {
        val list = mutableListOf<ChatSession>()
        readableDatabase.rawQuery(
            "SELECT id, title, updated_at FROM chat_sessions ORDER BY updated_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ChatSession(c.getLong(0), c.getString(1), c.getLong(2)))
            }
        }
        return list
    }

    fun renameSession(sessionId: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val cv = ContentValues().apply {
            put("title", clean)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("chat_sessions", cv, "id = ?", arrayOf(sessionId.toString()))
    }

    fun deleteSession(sessionId: Long) {
        writableDatabase.delete("chat_turns", "session_id = ?", arrayOf(sessionId.toString()))
        writableDatabase.delete("chat_sessions", "id = ?", arrayOf(sessionId.toString()))
    }

    fun addChatTurn(role: String, text: String, sessionId: Long = 1L): Long {
        val clean = text.trim()
        if (clean.isEmpty()) return -1L
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("session_id", sessionId)
            put("role", role)
            put("text", clean)
            put("timestamp", now)
        }
        val id = writableDatabase.insert("chat_turns", null, values)

        // Auto-title generic session from first user message
        val curSession = getSessions().firstOrNull { it.id == sessionId }
        val newTitle = if (role == "user" && (curSession == null || curSession.title == "New Chat" || curSession.title == "General Chat")) {
            clean.take(36)
        } else curSession?.title ?: "Chat"
        val scv = ContentValues().apply {
            put("title", newTitle)
            put("updated_at", now)
        }
        val updated = writableDatabase.update("chat_sessions", scv, "id = ?", arrayOf(sessionId.toString()))
        if (updated == 0) {
            scv.put("id", sessionId)
            writableDatabase.insertWithOnConflict("chat_sessions", null, scv, SQLiteDatabase.CONFLICT_IGNORE)
        }
        return id
    }

    fun getChatHistory(limit: Int = 120, sessionId: Long? = null): List<ChatTurn> {
        val list = mutableListOf<ChatTurn>()
        val sql = if (sessionId != null) {
            "SELECT id, role, text, timestamp FROM chat_turns WHERE session_id = ? ORDER BY id DESC LIMIT ?"
        } else {
            "SELECT id, role, text, timestamp FROM chat_turns ORDER BY id DESC LIMIT ?"
        }
        val args = if (sessionId != null) arrayOf(sessionId.toString(), limit.toString()) else arrayOf(limit.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                list.add(ChatTurn(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list.reversed()
    }

    fun clearChatHistory(sessionId: Long? = null) {
        if (sessionId != null) {
            writableDatabase.delete("chat_turns", "session_id = ?", arrayOf(sessionId.toString()))
        } else {
            writableDatabase.delete("chat_turns", null, null)
        }
    }

    // ==================== REMINDERS ====================
    fun addReminder(title: String, triggerAt: Long): Long {
        val cv = ContentValues().apply {
            put("title", title.trim())
            put("trigger_at", triggerAt)
            put("done", 0)
        }
        return writableDatabase.insert("reminders", null, cv)
    }

    fun getReminders(): List<ReminderItem> {
        val list = mutableListOf<ReminderItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, trigger_at, done FROM reminders ORDER BY done ASC, trigger_at ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ReminderItem(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1))
            }
        }
        return list
    }

    fun toggleReminderDone(id: Long, done: Boolean) {
        val cv = ContentValues().apply { put("done", if (done) 1 else 0) }
        writableDatabase.update("reminders", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteReminder(id: Long) {
        writableDatabase.delete("reminders", "id = ?", arrayOf(id.toString()))
    }

    // ==================== EXPENSES ====================
    fun addExpense(amount: Double, category: String, note: String): Long {
        val cv = ContentValues().apply {
            put("amount", amount)
            put("category", category.ifBlank { "General" })
            put("note", note.trim().ifEmpty { category })
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("expenses", null, cv)
    }

    fun getExpenses(): List<ExpenseItem> {
        val list = mutableListOf<ExpenseItem>()
        readableDatabase.rawQuery(
            "SELECT id, amount, category, note, created_at FROM expenses ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ExpenseItem(c.getLong(0), c.getDouble(1), c.getString(2), c.getString(3), c.getLong(4)))
            }
        }
        return list
    }

    fun deleteExpense(id: Long) {
        writableDatabase.delete("expenses", "id = ?", arrayOf(id.toString()))
    }

    fun getTodayExpenseTotal(): Double {
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        return getExpenses().filter { it.createdAt >= dayAgo }.sumOf { it.amount }
    }

    // ==================== VOICE MEMOS ====================
    fun addVoiceMemo(title: String, transcript: String, summary: String = ""): Long {
        val cv = ContentValues().apply {
            put("title", title.trim().ifEmpty { "Voice Memo" })
            put("transcript", transcript.trim())
            put("summary", summary.trim())
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("voice_memos", null, cv)
    }

    fun updateVoiceMemoSummary(id: Long, summary: String) {
        val cv = ContentValues().apply { put("summary", summary.trim()) }
        writableDatabase.update("voice_memos", cv, "id = ?", arrayOf(id.toString()))
    }

    fun getVoiceMemos(): List<VoiceMemoItem> {
        val list = mutableListOf<VoiceMemoItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, transcript, summary, created_at FROM voice_memos ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(VoiceMemoItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
            }
        }
        return list
    }

    fun deleteVoiceMemo(id: Long) {
        writableDatabase.delete("voice_memos", "id = ?", arrayOf(id.toString()))
    }

    // ==================== CONTACT ALIASES ====================
    fun addContactAlias(alias: String, contactName: String, phoneNumber: String): Long {
        val cleanAlias = alias.trim()
        if (cleanAlias.isEmpty() || phoneNumber.isBlank()) return -1L
        writableDatabase.delete("contact_aliases", "LOWER(alias) = ?", arrayOf(cleanAlias.lowercase()))
        val cv = ContentValues().apply {
            put("alias", cleanAlias)
            put("contact_name", contactName.trim().ifEmpty { cleanAlias })
            put("phone_number", phoneNumber.trim())
        }
        return writableDatabase.insert("contact_aliases", null, cv)
    }

    fun getContactAliases(): List<ContactAliasItem> {
        val list = mutableListOf<ContactAliasItem>()
        readableDatabase.rawQuery(
            "SELECT id, alias, contact_name, phone_number FROM contact_aliases ORDER BY alias ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ContactAliasItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3)))
            }
        }
        return list
    }

    fun findAliasPhone(query: String): String? {
        val q = query.trim().lowercase()
        return getContactAliases().firstOrNull {
            it.alias.lowercase() == q || it.contactName.lowercase() == q || q.contains(it.alias.lowercase())
        }?.phoneNumber
    }

    fun deleteContactAlias(id: Long) {
        writableDatabase.delete("contact_aliases", "id = ?", arrayOf(id.toString()))
    }

    // ==================== SMART CLIPBOARD HISTORY ====================
    fun addClipboardText(text: String): Long {
        val clean = text.trim()
        if (clean.length < 2) return -1L
        val latest = getClipboardItems(1).firstOrNull()
        if (latest != null && latest.text == clean) return latest.id
        writableDatabase.delete("clipboard_items", "text = ?", arrayOf(clean))
        val cv = ContentValues().apply {
            put("text", clean.take(4000))
            put("created_at", System.currentTimeMillis())
        }
        val id = writableDatabase.insert("clipboard_items", null, cv)
        writableDatabase.execSQL(
            "DELETE FROM clipboard_items WHERE id NOT IN (SELECT id FROM clipboard_items ORDER BY id DESC LIMIT 40)"
        )
        return id
    }

    fun getClipboardItems(limit: Int = 40): List<ClipboardItem> {
        val list = mutableListOf<ClipboardItem>()
        readableDatabase.rawQuery(
            "SELECT id, text, created_at FROM clipboard_items ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ClipboardItem(c.getLong(0), c.getString(1), c.getLong(2)))
            }
        }
        return list
    }

    fun deleteClipboardItem(id: Long) {
        writableDatabase.delete("clipboard_items", "id = ?", arrayOf(id.toString()))
    }

    fun clearClipboardHistory() {
        writableDatabase.delete("clipboard_items", null, null)
    }

    // ==================== HABITS & STREAKS (v5.0) ====================
    fun ensureStarterHabits() {
        if (getHabits().isNotEmpty()) return
        addHabit("Drink Water", "💧", 8)
        addHabit("Workout", "🏋️", 1)
        addHabit("Reading", "📖", 1)
        addHabit("Deep Coding", "💻", 1)
    }

    fun addHabit(name: String, emoji: String = "✨", targetPerDay: Int = 1): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return -1L
        val cv = ContentValues().apply {
            put("name", clean)
            put("emoji", emoji.ifBlank { "✨" })
            put("target_per_day", targetPerDay.coerceIn(1, 20))
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("habits", null, cv)
    }

    fun getHabits(): List<HabitItem> {
        val list = mutableListOf<HabitItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, emoji, target_per_day, created_at FROM habits ORDER BY id ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(HabitItem(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getLong(4)))
            }
        }
        return list
    }

    fun deleteHabit(id: Long) {
        writableDatabase.delete("habit_logs", "habit_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("habits", "id = ?", arrayOf(id.toString()))
    }

    fun getHabitCount(habitId: Long, dateKey: String): Int {
        readableDatabase.rawQuery(
            "SELECT count FROM habit_logs WHERE habit_id = ? AND date_key = ?",
            arrayOf(habitId.toString(), dateKey)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun incrementHabit(habitId: Long, dateKey: String, delta: Int = 1): Int {
        val current = getHabitCount(habitId, dateKey)
        val next = (current + delta).coerceAtLeast(0)
        val cv = ContentValues().apply {
            put("habit_id", habitId)
            put("date_key", dateKey)
            put("count", next)
        }
        writableDatabase.insertWithOnConflict("habit_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return next
    }

    fun logHabitByName(query: String, dateKey: String, delta: Int = 1): Pair<Boolean, String> {
        ensureStarterHabits()
        val q = query.trim().lowercase()
        val match = getHabits().firstOrNull {
            it.name.lowercase() == q || it.name.lowercase().contains(q) || q.contains(it.name.lowercase())
        } ?: return false to "No habit found matching '$query'."
        val newVal = incrementHabit(match.id, dateKey, delta)
        val doneTag = if (newVal >= match.targetPerDay) " (Daily goal reached!)" else ""
        return true to "${match.emoji} ${match.name}: $newVal/${match.targetPerDay}$doneTag"
    }

    fun getHabitStreak(habit: HabitItem, recentDateKeysDesc: List<String>): Int {
        var streak = 0
        for (dk in recentDateKeysDesc) {
            val cnt = getHabitCount(habit.id, dk)
            if (cnt >= habit.targetPerDay) {
                streak++
            } else {
                if (dk == recentDateKeysDesc.firstOrNull()) continue // today not finished yet doesn't break yesterday's streak
                break
            }
        }
        return streak
    }

    fun getTodayHabitsSummary(todayKey: String): String {
        val habits = getHabits()
        if (habits.isEmpty()) return "No daily habits tracked yet."
        val doneCount = habits.count { getHabitCount(it.id, todayKey) >= it.targetPerDay }
        val details = habits.joinToString(", ") { h ->
            "${h.name} ${getHabitCount(h.id, todayKey)}/${h.targetPerDay}"
        }
        return "Habits today: $doneCount of ${habits.size} completed ($details)."
    }

    // ==================== SOS EMERGENCY CONTACTS (v5.0) ====================
    fun addSosContact(name: String, phone: String): Long {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return -1L
        val cv = ContentValues().apply {
            put("name", cleanName)
            put("phone", cleanPhone)
        }
        return writableDatabase.insert("sos_contacts", null, cv)
    }

    fun getSosContacts(): List<SosContactItem> {
        val list = mutableListOf<SosContactItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, phone FROM sos_contacts ORDER BY id ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(SosContactItem(c.getLong(0), c.getString(1), c.getString(2)))
            }
        }
        return list
    }

    fun deleteSosContact(id: Long) {
        writableDatabase.delete("sos_contacts", "id = ?", arrayOf(id.toString()))
    }

    // ==================== PRIVATE ENCRYPTED VAULT (v5.0) ====================
    fun addVaultEntry(title: String, category: String, encryptedBlob: String): Long {
        val cv = ContentValues().apply {
            put("title", title.trim().ifEmpty { "Secret Note" })
            put("category", category.ifBlank { "Secret Note" })
            put("encrypted_blob", encryptedBlob)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("vault_entries", null, cv)
    }

    fun getVaultEntries(): List<VaultEntryItem> {
        val list = mutableListOf<VaultEntryItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, category, encrypted_blob, created_at FROM vault_entries ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(VaultEntryItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
            }
        }
        return list
    }

    fun deleteVaultEntry(id: Long) {
        writableDatabase.delete("vault_entries", "id = ?", arrayOf(id.toString()))
    }

    // ==================== VOICE SHOPPING & TO-DO CHECKLIST (v5.3.0) ====================
    fun addChecklistItems(listName: String, rawItems: String): Int {
        val listTag = listName.trim().ifBlank { "Shopping" }
        val parts = rawItems.split(Regex(",|\\band\\b|\\baur\\b|\\n"))
            .map { it.trim() }
            .filter { it.length >= 2 }
        var added = 0
        for (item in parts) {
            val cv = ContentValues().apply {
                put("list_name", listTag)
                put("item_text", item)
                put("done", 0)
                put("created_at", System.currentTimeMillis())
            }
            if (writableDatabase.insert("checklist_items", null, cv) > 0) added++
        }
        return added
    }

    fun getChecklistItems(listName: String? = null): List<ChecklistEntry> {
        val out = mutableListOf<ChecklistEntry>()
        val sql = if (listName.isNullOrBlank()) {
            "SELECT id, list_name, item_text, done, created_at FROM checklist_items ORDER BY done ASC, created_at DESC"
        } else {
            "SELECT id, list_name, item_text, done, created_at FROM checklist_items WHERE LOWER(list_name) = ? ORDER BY done ASC, created_at DESC"
        }
        val args = if (listName.isNullOrBlank()) null else arrayOf(listName.trim().lowercase())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out.add(ChecklistEntry(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getLong(4)))
            }
        }
        return out
    }

    fun markChecklistItemDone(query: String): String {
        val q = query.trim().lowercase()
        val match = getChecklistItems().firstOrNull { !it.done && it.itemText.lowercase().contains(q) }
            ?: return "No pending checklist item found matching '$query'."
        val cv = ContentValues().apply { put("done", 1) }
        writableDatabase.update("checklist_items", cv, "id = ?", arrayOf(match.id.toString()))
        return "Marked '${match.itemText}' done in ${match.listName} list."
    }

    fun clearCompletedChecklist(listName: String? = null): Int {
        return if (listName.isNullOrBlank()) {
            writableDatabase.delete("checklist_items", "done = 1", null)
        } else {
            writableDatabase.delete("checklist_items", "done = 1 AND LOWER(list_name) = ?", arrayOf(listName.trim().lowercase()))
        }
    }

    fun buildChecklistSummary(listName: String? = null): String {
        val items = getChecklistItems(listName)
        if (items.isEmpty()) return "Your ${listName?.ifBlank { "checklist" } ?: "checklist"} is empty."
        val pending = items.filter { !it.done }
        val done = items.filter { it.done }
        return buildString {
            if (pending.isNotEmpty()) {
                append("Pending (${pending.size}): ")
                append(pending.joinToString(", ") { "${it.itemText} [${it.listName}]" })
            } else {
                append("All items completed!")
            }
            if (done.isNotEmpty()) {
                append(" • Completed: ${done.size}")
            }
        }
    }

    // ==================== BACKUP & RESTORE ====================
    fun exportBackupJson(prefs: JarvisPreferences): String {
        val root = JsonObject()
        root.addProperty("version", 3)
        root.addProperty("exportedAt", System.currentTimeMillis())
        root.addProperty("preferredUserName", prefs.preferredUserName)
        root.addProperty("appTheme", prefs.appTheme)
        root.addProperty("spokenLanguage", prefs.spokenLanguage)

        val memArr = JsonArray()
        getAllMemories().forEach { m ->
            memArr.add(JsonObject().apply {
                addProperty("category", m.category)
                addProperty("content", m.content)
                addProperty("createdAt", m.createdAt)
            })
        }
        root.add("memories", memArr)

        val remArr = JsonArray()
        getReminders().forEach { r ->
            remArr.add(JsonObject().apply {
                addProperty("title", r.title)
                addProperty("triggerAt", r.triggerAt)
                addProperty("done", r.done)
            })
        }
        root.add("reminders", remArr)

        val expArr = JsonArray()
        getExpenses().forEach { e ->
            expArr.add(JsonObject().apply {
                addProperty("amount", e.amount)
                addProperty("category", e.category)
                addProperty("note", e.note)
                addProperty("createdAt", e.createdAt)
            })
        }
        root.add("expenses", expArr)

        root.addProperty("routinesJson", Gson().toJson(RoutineRepository.getRoutines(prefs)))
        return root.toString()
    }

    fun importBackupJson(prefs: JarvisPreferences, rawJson: String): String {
        val root = JsonParser.parseString(rawJson).asJsonObject
        var mCount = 0
        var rCount = 0
        var eCount = 0
        root.getAsJsonArray("memories")?.forEach { el ->
            val o = el.asJsonObject
            addMemory(o.get("category")?.asString ?: "fact", o.get("content")?.asString ?: "")
            mCount++
        }
        root.getAsJsonArray("reminders")?.forEach { el ->
            val o = el.asJsonObject
            addReminder(o.get("title")?.asString ?: "", o.get("triggerAt")?.asLong ?: System.currentTimeMillis())
            rCount++
        }
        root.getAsJsonArray("expenses")?.forEach { el ->
            val o = el.asJsonObject
            addExpense(
                o.get("amount")?.asDouble ?: 0.0,
                o.get("category")?.asString ?: "General",
                o.get("note")?.asString ?: ""
            )
            eCount++
        }
        root.get("routinesJson")?.asString?.takeIf { it.isNotBlank() }?.let {
            prefs.routinesJson = it
        }
        return "Restored $mCount memories, $rCount reminders, $eCount expenses & routines!"
    }

    fun buildMemoryPromptBlock(): String {
        val memories = getAllMemories()
        if (memories.isEmpty()) return "No personal memories stored yet."
        return memories.take(40).joinToString("\n") { "- [${it.category}] ${it.content}" }
    }

    fun extractAndSaveFromUtterance(utterance: String): String? {
        val text = utterance.trim()
        val birthdayRegex = Regex(
            "(?i)(?:my\\s+birthday\\s+is|born\\s+on|my\\s+bday\\s+is|mera\\s+birthday)\\s+(?:on\\s+)?([a-zA-Z0-9\\s,]+?)(?:[.,!]|$|\\s+sir|\\s+jarvis)"
        )
        birthdayRegex.find(text)?.let {
            val bday = it.groupValues[1].trim()
            if (bday.length in 2..40) {
                addMemory("Personal", "User's birthday is $bday")
                return "Saved birthday: $bday"
            }
        }
        val rememberRegex = Regex(
            "(?i)^(?:hey jarvis|jarvis|please)?\\s*(?:remember that|remember to|remember|yaad rakhna ki|yaad rakhna)\\s+(.+)$"
        )
        rememberRegex.find(text)?.let {
            val fact = it.groupValues[1].trim()
            if (fact.length >= 3) {
                addMemory("Personal", fact)
                return "Saved memory: $fact"
            }
        }
        val forgetRegex = Regex(
            "(?i)^(?:hey jarvis|jarvis|please)?\\s*(?:forget that|forget my|forget about|forget|bhool jao)\\s+(.+)$"
        )
        forgetRegex.find(text)?.let {
            val target = it.groupValues[1].trim()
            if (target.length >= 2) {
                val removed = forgetMatching(target)
                return if (removed > 0) "Forgot $removed memory item(s)" else null
            }
        }
        return null
    }

    // ==================== MACROS (v6.0) ====================
    fun saveMacro(name: String, stepsJson: String): Long {
        val clean = name.trim().ifEmpty { "Macro ${System.currentTimeMillis() % 1000}" }
        writableDatabase.delete("macros", "LOWER(name) = ?", arrayOf(clean.lowercase()))
        val cv = ContentValues().apply {
            put("name", clean)
            put("steps_json", stepsJson)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("macros", null, cv)
    }

    fun getMacros(): List<MacroRecord> {
        val list = mutableListOf<MacroRecord>()
        readableDatabase.rawQuery(
            "SELECT id, name, steps_json, created_at FROM macros ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(MacroRecord(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list
    }

    fun findMacroByName(query: String): MacroRecord? {
        val q = query.trim().lowercase()
        return getMacros().firstOrNull {
            it.name.lowercase() == q || it.name.lowercase().contains(q) || q.contains(it.name.lowercase())
        }
    }

    fun deleteMacro(id: Long) {
        writableDatabase.delete("macros", "id = ?", arrayOf(id.toString()))
    }

    // ==================== EVENT-DRIVEN SMART TRIGGERS (v6.0) ====================
    fun addSmartTrigger(
        name: String,
        triggerType: String,
        conditionValue: String,
        actionType: String,
        actionPayload: String
    ): Long {
        val cv = ContentValues().apply {
            put("name", name.trim().ifEmpty { "Smart Trigger" })
            put("trigger_type", triggerType.lowercase())
            put("condition_value", conditionValue.trim())
            put("action_type", actionType.lowercase())
            put("action_payload", actionPayload.trim())
            put("enabled", 1)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("smart_triggers", null, cv)
    }

    fun getSmartTriggers(): List<SmartTriggerItem> {
        val list = mutableListOf<SmartTriggerItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, trigger_type, condition_value, action_type, action_payload, enabled, created_at FROM smart_triggers ORDER BY id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SmartTriggerItem(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getString(5), c.getInt(6) == 1, c.getLong(7)
                    )
                )
            }
        }
        return list
    }

    fun setSmartTriggerEnabled(id: Long, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("smart_triggers", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteSmartTrigger(id: Long) {
        writableDatabase.delete("smart_triggers", "id = ?", arrayOf(id.toString()))
    }

    // ==================== SECOND BRAIN KNOWLEDGE DOCS (v6.0) ====================
    fun addKnowledgeDoc(title: String, sourceType: String, content: String): Long {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return -1L
        val cv = ContentValues().apply {
            put("title", title.trim().ifEmpty { "Document" })
            put("source_type", sourceType.uppercase().ifBlank { "NOTE" })
            put("content", cleanContent.take(120_000))
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("knowledge_docs", null, cv)
    }

    fun getKnowledgeDocs(): List<KnowledgeDocItem> {
        val list = mutableListOf<KnowledgeDocItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, source_type, content, created_at FROM knowledge_docs ORDER BY created_at DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(KnowledgeDocItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
            }
        }
        return list
    }

    fun deleteKnowledgeDoc(id: Long) {
        writableDatabase.delete("knowledge_docs", "id = ?", arrayOf(id.toString()))
    }

    companion object {
        private const val DB_NAME = "jarvis_memory.db"
        private const val DB_VERSION = 6
    }
}
