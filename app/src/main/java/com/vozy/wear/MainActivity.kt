package com.vozy.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material3.AppScaffold
import com.vozy.wear.navigation.VozyNavApp
import com.vozy.wear.theme.VozyTheme

class MainActivity : ComponentActivity() {
    private var pendingLaunchTarget by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pendingLaunchTarget = intent?.getStringExtra(EXTRA_LAUNCH_TARGET)

        setContent {
            val ambientModeManager = rememberAmbientModeManager()
            CompositionLocalProvider(LocalAmbientModeManager provides ambientModeManager) {
                VozyTheme {
                    AppScaffold {
                        VozyNavApp(
                            launchTarget = pendingLaunchTarget,
                            onLaunchTargetConsumed = { pendingLaunchTarget = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLaunchTarget = intent.getStringExtra(EXTRA_LAUNCH_TARGET)
    }

    companion object {
        const val EXTRA_LAUNCH_TARGET = "vozy_launch_target"
        const val TARGET_RECORD = "record"
        const val TARGET_LIBRARY = "library"
    }
}
