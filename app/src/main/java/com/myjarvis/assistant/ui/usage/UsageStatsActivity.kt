package com.myjarvis.assistant.ui.usage

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import java.util.Calendar

data class AppUsageEntry(val appName: String, val packageName: String, val minutes: Long)

object ScreenTimeHelper {
    fun getTodayUsage(context: Context): List<AppUsageEntry> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, System.currentTimeMillis())
            ?: return emptyList()
        val pm = context.packageManager
        val grouped = mutableMapOf<String, Long>()
        for (s in stats) {
            if (s.totalTimeInForeground >= 60_000L) {
                grouped[s.packageName] = (grouped[s.packageName] ?: 0L) + s.totalTimeInForeground
            }
        }
        return grouped.entries
            .sortedByDescending { it.value }
            .take(15)
            .map { (pkg, ms) ->
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    pkg.substringAfterLast(".")
                }
                AppUsageEntry(label, pkg, ms / 60_000L)
            }
    }

    fun formatDuration(mins: Long): String {
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun buildVoiceSummary(context: Context, filterApp: String? = null): String {
        val list = getTodayUsage(context)
        if (list.isEmpty()) return "Usage Access permission is needed to check screen time. Open Screen Time in JARVIS Settings to allow it."
        if (!filterApp.isNullOrBlank()) {
            val match = list.firstOrNull { it.appName.contains(filterApp, ignoreCase = true) }
            return if (match != null) "You used ${match.appName} for ${formatDuration(match.minutes)} today."
            else "Less than 1 minute of $filterApp usage recorded today."
        }
        val total = list.sumOf { it.minutes }
        val top3 = list.take(3).joinToString(", ") { "${it.appName} (${formatDuration(it.minutes)})" }
        return "Today's total screen time is ${formatDuration(total)}. Top apps: $top3."
    }
}

class UsageStatsActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        tick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                UsageStatsScreen(refreshTick = tick, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun UsageStatsScreen(refreshTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current

    @Suppress("UNUSED_VARIABLE")
    val force = refreshTick
    val entries = ScreenTimeHelper.getTodayUsage(context)
    val totalMins = entries.sumOf { it.minutes }
    val maxMins = (entries.maxOfOrNull { it.minutes } ?: 1L).coerceAtLeast(1L)

    JarvisSubScaffold(
        title = "Screen Time Guard",
        subtitle = "Today's App Usage & Digital Wellbeing",
        onBack = onBack
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (entries.isEmpty()) {
                JarvisCard {
                    Text("Usage Access Required", fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Grant Usage Access so JARVIS can track today's app screen time and answer \"Aaj maine Instagram kitni der chalaya?\"",
                        fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary, lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    JarvisGradientButton(
                        text = "Grant Usage Access",
                        onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    )
                }
            } else {
                JarvisCard(modifier = Modifier.padding(bottom = 12.dp)) {
                    Text("TODAY'S TOTAL SCREEN TIME", fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ScreenTimeHelper.formatDuration(totalMins),
                        fontFamily = JarvisSerif,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.accent
                    )
                    Text(
                        text = "Top ${entries.size} active apps tracked since midnight",
                        fontFamily = JarvisSerif,
                        fontSize = 12.sp,
                        color = p.textSecondary
                    )
                }

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(entries, key = { it.packageName }) { item ->
                        JarvisCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.appName, fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text(ScreenTimeHelper.formatDuration(item.minutes), fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.accent)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (item.minutes.toFloat() / maxMins.toFloat()).coerceIn(0.04f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                                color = p.accent,
                                trackColor = p.cardBgSoft
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
