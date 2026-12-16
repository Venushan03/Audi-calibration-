package com.example.audio

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Process-scoped holder so the DSP & Audio engine survives Activity minimization,
 * screen rotation, and background task switching. It only stops when the user
 * switches the Master ON/OFF control OFF inside the app.
 */
object ApexTuneEngineHolder {
    @Volatile
    private var instance: HardwareAudioEngine? = null

    fun getOrCreate(context: Context): HardwareAudioEngine {
        return instance ?: synchronized(this) {
            instance ?: HardwareAudioEngine(
                context = context.applicationContext,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            ).also { instance = it }
        }
    }
}
