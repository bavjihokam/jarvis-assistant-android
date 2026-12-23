package com.myjarvis.assistant.ui.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.myjarvis.assistant.ui.home.SettingsTabScreen
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                JarvisSubScaffold(
                    title = "Settings & Intelligence",
                    subtitle = "System preferences & neural configuration",
                    onBack = { finish() }
                ) {
                    SettingsTabScreen(
                        tick = 0,
                        onOpenLanguage = {},
                        onOpenTheme = {},
                        onOpenIdentity = {},
                        onEditName = {}
                    )
                }
            }
        }
    }
}
