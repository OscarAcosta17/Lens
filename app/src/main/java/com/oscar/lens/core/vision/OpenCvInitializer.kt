package com.oscar.lens.core.vision

import android.util.Log
import org.opencv.android.OpenCVLoader

object OpenCvInitializer {
    private const val TAG = "OpenCvInitializer"

    @Volatile
    private var initialized = false

    fun ensureInitialized(): Boolean {
        if (initialized) return true
        synchronized(this) {
            if (initialized) return true
            val ok = try {
                OpenCVLoader.initLocal()
            } catch (t: Throwable) {
                Log.e(TAG, "Error inicializando OpenCV local", t)
                false
            }
            initialized = ok
            return ok
        }
    }
}
