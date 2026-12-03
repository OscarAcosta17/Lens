package com.oscar.lens

import android.app.Application
import com.oscar.lens.core.vision.OpenCvInitializer
import com.oscar.lens.di.LensAppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LensApplication : Application() {

    lateinit var container: LensAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        OpenCvInitializer.ensureInitialized()
        container = LensAppContainer(this)
        appScope.launch {
            runCatching {
                container.preferences.clearLegacyGithubToken()
            }
            runCatching {
                container.documentRepository.purgeExpiredTrash()
            }
        }
    }
}
