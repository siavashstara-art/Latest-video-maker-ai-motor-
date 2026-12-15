package com.example.afrina.core.video

import kotlin.math.roundToInt

enum class VideoColorGradePreset(
    val displayNameEn: String,
    val displayNameFa: String,
    val defaultContrast: Float,
    val defaultSaturation: Float,
    val defaultWarmth: Float,
) {
    NATURAL("Natural", "طبیعی", 1.0f, 1.0f, 0.0f),
    CINEMATIC_WARM("Cinematic Warm", "سینمایی گرم", 1.08f, 1.06f, 0.14f),
    TEAL_AMBER("Teal & Amber", "فیروزه‌ای و کهربایی", 1.12f, 1.10f, 0.06f),
    NOIR_MONO("Noir B&W", "سیاه‌وسفید نوآر", 1.18f, 0.0f, 0.0f),
    VIBRANT_SOCIAL("Vibrant Social", "پرانرژی سوشال", 1.07f, 1.24f, 0.04f),
    VINTAGE_FADE("Vintage Film", "فیلم کلاسیک", 0.94f, 0.82f, 0.10f),
}

data class VideoLookSettings(
    val preset: VideoColorGradePreset = VideoColorGradePreset.NATURAL,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f,
    val vignetteIntensity: Float = 0.0f,
    val watermarkText: String = "",
) {
    val isIdentityColor: Boolean
        get() = preset == VideoColorGradePreset.NATURAL &&
            kotlin.math.abs(contrast - 1.0f) < 0.01f &&
            kotlin.math.abs(saturation - 1.0f) < 0.01f &&
            kotlin.math.abs(warmth) < 0.01f
}

/**
 * Pure Kotlin 4x5 RGBA ColorMatrix builder shared identically between:
 * - Compose `ColorFilter.colorMatrix(ColorMatrix(values))` in live preview
 * - Android `android.graphics.ColorMatrixColorFilter(values)` in MP4 export
 * guaranteeing 1:1 WYSIWYG color fidelity.
 */
object VideoColorMath {

    fun buildColorMatrixValues(look: VideoLookSettings): FloatArray {
        val sat = look.saturation.coerceIn(0f, 1.6f)
        val con = look.contrast.coerceIn(0.75f, 1.4f)
        val warmth = look.warmth.coerceIn(-0.35f, 0.35f)

        // Start with Rec.709 luminance saturation matrix
        val invSat = 1f - sat
        val rLum = 0.2126f * invSat
        val gLum = 0.7152f * invSat
        val bLum = 0.0722f * invSat

        val rGain = (1f + warmth * 0.45f) * con
        val gGain = (1f + warmth * 0.08f) * con
        val bGain = (1f - warmth * 0.45f) * con

        // Subtle shadow/highlight tint for Teal & Amber or Vintage Film
        val rBias: Float
        val gBias: Float
        val bBias: Float
        when (look.preset) {
            VideoColorGradePreset.TEAL_AMBER -> {
                rBias = 6f
                gBias = 2f
                bBias = -4f
            }
            VideoColorGradePreset.VINTAGE_FADE -> {
                rBias = 14f
                gBias = 10f
                bBias = 4f
            }
            else -> {
                rBias = 0f
                gBias = 0f
                bBias = 0f
            }
        }

        val translate = 128f * (1f - con)

        return floatArrayOf(
            (rLum + sat) * rGain, gLum * rGain, bLum * rGain, 0f, translate + rBias,
            rLum * gGain, (gLum + sat) * gGain, bLum * gGain, 0f, translate + gBias,
            rLum * bGain, gLum * bGain, (bLum + sat) * bGain, 0f, translate + bBias,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun formatTimecode(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSecs = safe / 1_000L
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        val tenths = (safe % 1_000L) / 100L
        return if (mins > 0L) {
            val secPadded = secs.toString().padStart(2, '0')
            "$mins:$secPadded.${tenths}s"
        } else {
            "${secs}.${tenths}s"
        }
    }

    fun computeEffectiveBitrate(orientation: VideoOrientation, quality: VideoQualityProfile): Int {
        val basePixels = orientation.width * orientation.height
        val scale = (basePixels.toFloat() / (720f * 1280f)).coerceIn(0.55f, 2.4f)
        return (quality.baseBitrate720p * scale).roundToInt().coerceIn(1_500_000, 10_000_000)
    }
}
