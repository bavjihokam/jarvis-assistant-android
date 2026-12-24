package com.myjarvis.assistant.automation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.gson.JsonParser
import com.myjarvis.assistant.JarvisApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DailyBriefingData(
    val greeting: String,
    val dateLine: String,
    val weatherLine: String,
    val deviceLine: String,
    val remindersLine: String,
    val expensesLine: String,
    val headlines: List<String>,
    val spokenScript: String
)

object DailyBriefingEngine {
    private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    suspend fun generate(context: Context): DailyBriefingData = withContext(Dispatchers.IO) {
        val prefs = JarvisApp.instance.prefs
        val db = JarvisApp.instance.memoryDb

        val now = Date()
        val dateLine = SimpleDateFormat("EEEE, dd MMMM yyyy • hh:mm a", Locale.getDefault()).format(now)
        val greeting = "Hello ${prefs.preferredUserName}, here is your JARVIS Daily Briefing."

        // 1. Live GPS Weather
        var lat = 28.6139
        var lon = 77.2090
        var city = "your area"
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasLoc) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (loc != null) {
                    lat = loc.latitude
                    lon = loc.longitude
                    @Suppress("DEPRECATION")
                    val addr = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
                    city = addr?.locality ?: addr?.adminArea ?: city
                }
            } catch (_: Exception) {
            }
        }
        val weatherLine = try {
            val req = Request.Builder()
                .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true")
                .build()
            http.newCall(req).execute().use { resp ->
                val cw = JsonParser.parseString(resp.body?.string().orEmpty()).asJsonObject.getAsJsonObject("current_weather")
                val temp = cw?.get("temperature")?.asDouble?.toInt()
                val wind = cw?.get("windspeed")?.asDouble?.toInt()
                if (temp != null) "Weather in $city is ${temp}°C with wind at ${wind ?: 5} km/h." else "Weather currently unavailable."
            }
        } catch (_: Exception) {
            "Weather currently unavailable."
        }

        // 2. Device health
        val deviceLine = "${LocalFastPathRouter.getBatterySummary(context)} ${LocalFastPathRouter.getStorageSummary()}"

        // 3. Pending reminders & today's expenses
        val pendingRem = db.getReminders().filter { !it.done }
        val remindersLine = if (pendingRem.isEmpty()) {
            "You have no pending reminders."
        } else {
            "You have ${pendingRem.size} pending reminder(s): ${pendingRem.take(3).joinToString("; ") { it.title }}."
        }

        val todayExp = db.getTodayExpenseTotal()
        val expensesLine = "Today's logged spending is ₹${"%.0f".format(todayExp)}."
        val habitsLine = db.getTodayHabitsSummary(com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey())

        // 4. Top 3 free headlines from Google News India RSS
        val headlines = mutableListOf<String>()
        try {
            val rssReq = Request.Builder()
                .url("https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            http.newCall(rssReq).execute().use { resp ->
                val xml = resp.body?.string().orEmpty()
                val matches = Regex("<item>.*?<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
                for (m in matches) {
                    val clean = m.groupValues[1]
                        .replace("<![CDATA[", "")
                        .replace("]]>", "")
                        .replace("&amp;", "&")
                        .replace("&quot;", "\"")
                        .replace("&#39;", "'")
                        .substringBeforeLast(" - ")
                        .trim()
                    if (clean.length > 10) headlines.add(clean)
                    if (headlines.size >= 3) break
                }
            }
        } catch (_: Exception) {
        }

        val spoken = buildString {
            append(greeting).append(" ")
            append(weatherLine).append(" ")
            append(remindersLine).append(" ")
            append(expensesLine).append(" ")
            append(habitsLine).append(" ")
            append(LocalFastPathRouter.getBatterySummary(context)).append(" ")
            if (headlines.isNotEmpty()) {
                append("Top headlines today: ")
                headlines.forEachIndexed { idx, h -> append("${idx + 1}. $h. ") }
            }
        }

        DailyBriefingData(
            greeting = greeting,
            dateLine = dateLine,
            weatherLine = weatherLine,
            deviceLine = deviceLine,
            remindersLine = remindersLine,
            expensesLine = "$expensesLine $habitsLine",
            headlines = headlines,
            spokenScript = spoken
        )
    }
}
