package com.oscar.lens

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.oscar.lens.ui.navigation.LensNavHost
import com.oscar.lens.ui.theme.LensTheme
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
            app.container.preferences.settings.collect { settings ->
                if (settings.flagSecureEnabled) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE,
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        setContent {
            LensTheme {
                LensNavHost(
                    container = app.container,
                    openCameraOnStart = openCamera,
                )
            }
        }
    }
}
