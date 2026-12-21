package com.dawainnovation.lens.core.util

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

enum class HapticImpactStyle { LIGHT, MEDIUM, HEAVY }
enum class HapticNotifyType { SUCCESS, WARNING, ERROR }

@Singleton
class NativeHapticsManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    fun impact(style: HapticImpactStyle = HapticImpactStyle.MEDIUM, view: View? = null) {
        try {
            if (view != null) {
                val constant = when (style) {
                    HapticImpactStyle.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
                    HapticImpactStyle.HEAVY -> HapticFeedbackConstants.LONG_PRESS
                    HapticImpactStyle.MEDIUM -> HapticFeedbackConstants.CONTEXT_CLICK
                }
                if (view.performHapticFeedback(constant)) return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (style) {
                    HapticImpactStyle.LIGHT -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    HapticImpactStyle.HEAVY -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    HapticImpactStyle.MEDIUM -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }
                vibrator.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ms = when (style) {
                    HapticImpactStyle.LIGHT -> 12L
                    HapticImpactStyle.HEAVY -> 35L
                    HapticImpactStyle.MEDIUM -> 20L
                }
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }

    fun selection(view: View? = null) {
        try {
            if (view != null) {
                val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HapticFeedbackConstants.SEGMENT_TICK
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
                if (view.performHapticFeedback(constant)) return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            }
        } catch (_: Exception) {
        }
    }

    fun notify(type: HapticNotifyType = HapticNotifyType.SUCCESS, view: View? = null) {
        try {
            if (view != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val constant = when (type) {
                    HapticNotifyType.SUCCESS -> HapticFeedbackConstants.CONFIRM
                    HapticNotifyType.ERROR -> HapticFeedbackConstants.REJECT
                    HapticNotifyType.WARNING -> null
                }
                if (constant != null && view.performHapticFeedback(constant)) return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type == HapticNotifyType.SUCCESS) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (timings, amplitudes) = when (type) {
                    HapticNotifyType.SUCCESS -> longArrayOf(0, 25, 45, 35) to intArrayOf(0, 120, 0, 180)
                    HapticNotifyType.WARNING -> longArrayOf(0, 55, 45, 55) to intArrayOf(0, 190, 0, 190)
                    HapticNotifyType.ERROR -> longArrayOf(0, 35, 35, 35, 35, 80) to intArrayOf(0, 170, 0, 170, 0, 240)
                }
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            }
        } catch (_: Exception) {
        }
    }
}

@Singleton
class NativeSoundManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioExecutor = Executors.newSingleThreadExecutor()
    private val loadedSamples = ConcurrentHashMap<String, Int>()
    private val readySamples = ConcurrentHashMap<Int, Boolean>()

    @Volatile private var soundPool: SoundPool? = null
    @Volatile private var lastStreamId: Int = 0
    @Volatile private var pendingPlaySampleId: Int = 0
    @Volatile private var pendingPlayVolume: Float = 0.8f

    private fun getOrInitSoundPool(): SoundPool {
        soundPool?.let { return it }
        synchronized(this) {
            soundPool?.let { return it }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { sp, sampleId, status ->
                if (status == 0) {
                    readySamples[sampleId] = true
                    if (pendingPlaySampleId == sampleId) {
                        pendingPlaySampleId = 0
                        val vol = pendingPlayVolume
                        val prev = lastStreamId
                        if (prev != 0) runCatching { sp.stop(prev) }
                        lastStreamId = sp.play(sampleId, vol, vol, 1, 0, 1.0f)
                    }
                }
            }
            soundPool = pool
            return pool
        }
    }

    private fun resolveRawResId(resourceName: String): Int {
        if (!resourceName.matches(Regex("^[a-z0-9_]{1,80}$"))) return 0
        return context.resources.getIdentifier(resourceName, "raw", context.packageName)
    }

    fun preload(resources: List<String>) {
        audioExecutor.execute {
            runCatching {
                val pool = getOrInitSoundPool()
                for (name in resources) {
                    val clean = name.trim()
                    if (clean.isEmpty() || loadedSamples.containsKey(clean)) continue
                    val resId = resolveRawResId(clean)
                    if (resId != 0) {
                        val sampleId = pool.load(context, resId, 1)
                        if (sampleId > 0) loadedSamples[clean] = sampleId
                    }
                }
            }
        }
    }

    fun play(resourceName: String, volume: Float = 0.8f) {
        val clean = resourceName.trim()
        val clampedVol = volume.coerceIn(0f, 1f)
        audioExecutor.execute {
            runCatching {
                val pool = getOrInitSoundPool()
                val existingId = loadedSamples[clean]
                if (existingId != null && readySamples[existingId] == true) {
                    pendingPlaySampleId = 0
                    val prev = lastStreamId
                    if (prev != 0) runCatching { pool.stop(prev) }
                    lastStreamId = pool.play(existingId, clampedVol, clampedVol, 1, 0, 1.0f)
                    return@execute
                }
                val resId = resolveRawResId(clean)
                if (resId == 0) return@execute
                val sampleId = existingId ?: pool.load(context, resId, 1).also {
                    if (it > 0) loadedSamples[clean] = it
                }
                if (sampleId <= 0) return@execute
                pendingPlayVolume = clampedVol
                pendingPlaySampleId = sampleId
                if (readySamples[sampleId] == true && pendingPlaySampleId == sampleId) {
                    pendingPlaySampleId = 0
                    lastStreamId = pool.play(sampleId, clampedVol, clampedVol, 1, 0, 1.0f)
                }
            }
        }
    }

    fun stop() {
        audioExecutor.execute {
            runCatching {
                pendingPlaySampleId = 0
                val id = lastStreamId
                if (id != 0) {
                    soundPool?.stop(id)
                    lastStreamId = 0
                }
            }
        }
    }
}
