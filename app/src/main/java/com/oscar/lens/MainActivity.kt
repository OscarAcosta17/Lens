package com.oscar.lens

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.oscar.lens.ui.navigation.LensNavHost
import com.oscar.lens.ui.theme.LensTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_QUICK_SCAN = "com.oscar.lens.action.QUICK_SCAN"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LensApplication
        val openCamera = intent?.action == ACTION_QUICK_SCAN

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    app.container.uiConfigRepository.syncIfStale()
                }
                app.container.preferences.settings
                    .map { it.flagSecureEnabled }
                    .distinctUntilChanged()
                    .collect { flagSecureEnabled ->
                        if (flagSecureEnabled) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE,
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
            }
        }

        setContent {
            val uiConfig by app.container.uiConfigRepository.effectiveConfig.collectAsStateWithLifecycle()
            LensTheme(uiConfig = uiConfig) {
                LensNavHost(
                    container = app.container,
                    openCameraOnStart = openCamera,
                )
            }
        }
    }
}
