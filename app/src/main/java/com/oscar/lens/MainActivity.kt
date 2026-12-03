package com.oscar.lens

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.oscar.lens.core.security.BiometricLockHelper
import com.oscar.lens.ui.navigation.LensNavHost
import com.oscar.lens.ui.theme.LensTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_QUICK_SCAN = "com.oscar.lens.action.QUICK_SCAN"
    }

    private var isLocked by mutableStateOf(false)
    private var lockEnabled by mutableStateOf(false)
    private var authPromptActive = false
    private var lockError by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LensApplication
        val openCamera = intent?.action == ACTION_QUICK_SCAN

        lifecycleScope.launch {
            val initial = app.container.preferences.settings.first()
            lockEnabled = initial.biometricLockEnabled
            if (initial.biometricLockEnabled && savedInstanceState == null) {
                isLocked = true
            }
            app.container.preferences.settings.collect { settings ->
                lockEnabled = settings.biometricLockEnabled
                if (settings.flagSecureEnabled) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE,
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (!settings.biometricLockEnabled) {
                    isLocked = false
                }
            }
        }

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations && !authPromptActive) {
                    if (lockEnabled) {
                        isLocked = true
                    }
                }
            },
        )

        setContent {
            LensTheme {
                if (isLocked) {
                    LaunchedEffect(Unit) {
                        triggerBiometricUnlock()
                    }
                    LockScreenOverlay(
                        errorMessage = lockError,
                        onUnlockClick = { triggerBiometricUnlock() },
                    )
                } else {
                    LensNavHost(
                        container = app.container,
                        openCameraOnStart = openCamera,
                    )
                }
            }
        }
    }

    private fun triggerBiometricUnlock() {
        if (authPromptActive) return
        if (!BiometricLockHelper.canAuthenticate(this)) {
            isLocked = false
            return
        }
        authPromptActive = true
        lockError = null
        BiometricLockHelper.authenticate(
            activity = this,
            onSuccess = {
                authPromptActive = false
                isLocked = false
            },
            onError = { message ->
                authPromptActive = false
                lockError = message
            },
        )
    }
}

@Composable
private fun LockScreenOverlay(
    errorMessage: String?,
    onUnlockClick: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Lens está protegida",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage ?: "Autentícate con tu huella, rostro o PIN para acceder a tus documentos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onUnlockClick) {
                Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Desbloquear")
            }
        }
    }
}
