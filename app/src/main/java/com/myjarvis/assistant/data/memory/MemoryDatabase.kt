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

    companion object {
        private const val DB_NAME = "jarvis_memory.db"
        private const val DB_VERSION = 2
    }
}
