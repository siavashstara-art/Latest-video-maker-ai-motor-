package com.example.afrina.core.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

data class FrameSampleState(
    val slideIndex: Int,
    val slideProgress: Float,
    val nextSlideIndex: Int?,
    val transitionProgress: Float,
    val activeTransitionType: VideoTransitionType = VideoTransitionType.CROSS_FADE,
    val slideStartMs: Long = 0L,
    val slideDurationMs: Long = 3_000L,
)

data class ResolvedCaptionDraw(
    val text: String,
    val style: SubtitleStyle,
    val windowProgress: Float = 0f,
)

data class KineticWordSpan(
    val word: String,
    val startOffset: Int,
    val endOffset: Int,
    val isHighlighted: Boolean,
)

object FrameRenderMath {

    private val WORD_REGEX = Regex("\\S+")

    fun computeEffectiveTransitionMs(
        imageCount: Int,
        perImageDurationMs: Long,
        requestedTransitionMs: Long,
        transitionType: VideoTransitionType,
    ): Long {
        if (imageCount <= 1 || transitionType == VideoTransitionType.CUT || requestedTransitionMs <= 0L) {
            return 0L
        }
        val maxAllowed = (perImageDurationMs * 2L) / 5L
        return min(requestedTransitionMs, maxAllowed).coerceAtLeast(0L)
    }

    fun computeTotalDurationMs(
        imageCount: Int,
        perImageDurationMs: Long,
    ): Long {
        if (imageCount <= 0 || perImageDurationMs <= 0L) return 0L
        return imageCount * perImageDurationMs
    }

    fun buildSlideTimeline(
        slideDurationsMs: List<Long>,
        requestedTransitionMs: Long,
        defaultTransitionType: VideoTransitionType,
        transitionOverrides: List<VideoTransitionType?> = emptyList(),
    ): List<SlideTimelineWindow> {
        if (slideDurationsMs.isEmpty()) return emptyList()
        var cursorMs = 0L
        return slideDurationsMs.mapIndexed { idx, rawDuration ->
            val safeDuration = rawDuration.coerceIn(
                VideoExportLimits.MIN_IMAGE_DURATION_MS,
                VideoExportLimits.MAX_IMAGE_DURATION_MS,
            )
            val isLast = idx == slideDurationsMs.lastIndex
            val tType = transitionOverrides.getOrNull(idx) ?: defaultTransitionType
            val transitionMs = if (isLast || tType == VideoTransitionType.CUT || requestedTransitionMs <= 0L) {
                0L
            } else {
                val maxAllowed = (safeDuration * 2L) / 5L
                min(requestedTransitionMs, maxAllowed).coerceAtLeast(0L)
            }
            val start = cursorMs
            val end = start + safeDuration
            cursorMs = end
            SlideTimelineWindow(
                slideIndex = idx,
                startMs = start,
                endMs = end,
                durationMs = safeDuration,
                transitionToNextMs = transitionMs,
                transitionType = tType,
            )
        }
    }

    fun computeTotalDurationMs(windows: List<SlideTimelineWindow>): Long =
        windows.lastOrNull()?.endMs ?: 0L

    fun computeTotalFrames(
        totalDurationMs: Long,
        fps: Int,
    ): Int {
        if (totalDurationMs <= 0L || fps <= 0) return 0
        return ((totalDurationMs * fps) / 1_000L).toInt().coerceAtLeast(1)
    }

    fun computeBeatSnappedDurationMs(
        requestedMs: Long,
        bpm: Int,
        minMs: Long = VideoExportLimits.MIN_IMAGE_DURATION_MS,
        maxMs: Long = VideoExportLimits.MAX_IMAGE_DURATION_MS,
    ): Long {
        val safeBpm = bpm.coerceIn(60, 180)
        val beatMs = 60_000.0 / safeBpm.toDouble()
        val barOrHalfBarMs = beatMs * 2.0 // align cuts to 2-beat musical phrases
        var bestMs = requestedMs.coerceIn(minMs, maxMs)
        var bestDelta = Double.MAX_VALUE
        var step = 1
        while (true) {
            val candidate = (barOrHalfBarMs * step).toLong()
            if (candidate > maxMs) break
            if (candidate >= minMs) {
                val delta = abs(candidate - requestedMs).toDouble()
                if (delta < bestDelta) {
                    bestDelta = delta
                    bestMs = candidate
                }
            }
            step++
        }
        return bestMs.coerceIn(minMs, maxMs)
    }

    fun computeBeatPulseIntensity(
        timeMs: Long,
        bpm: Int,
        beatSyncEnabled: Boolean,
    ): Float {
        if (!beatSyncEnabled) return 0f
        val safeBpm = bpm.coerceIn(60, 180)
        val beatIntervalMs = (60_000L / safeBpm).coerceAtLeast(250L)
        val phaseMs = (timeMs.coerceAtLeast(0L) % beatIntervalMs)
        val phase = phaseMs.toFloat() / beatIntervalMs.toFloat()
        // Crisp 30%-beat pulse envelope that peaks on beat downbeat (phase == 0)
        return if (phase < 0.30f) {
            val norm = 1f - (phase / 0.30f)
            (norm * norm).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    fun sampleFrameState(
        frameIndex: Int,
        fps: Int,
        imageCount: Int,
        perImageDurationMs: Long,
        effectiveTransitionMs: Long,
    ): FrameSampleState {
        require(imageCount > 0) { "imageCount must be > 0" }
        require(fps > 0) { "fps must be > 0" }
        require(perImageDurationMs > 0L) { "perImageDurationMs must be > 0" }

        val timeMs = (frameIndex * 1_000L) / fps
        val rawSlide = (timeMs / perImageDurationMs).toInt().coerceIn(0, imageCount - 1)
        val slideStartMs = rawSlide * perImageDurationMs
        val elapsedInSlideMs = (timeMs - slideStartMs).coerceIn(0L, perImageDurationMs)
        val slideProgress = (elapsedInSlideMs.toFloat() / perImageDurationMs.toFloat()).coerceIn(0f, 1f)

        val transitionStartMs = perImageDurationMs - effectiveTransitionMs
        val hasNext = rawSlide < imageCount - 1 && effectiveTransitionMs > 0L
        val transitionProgress = if (hasNext && elapsedInSlideMs >= transitionStartMs) {
            ((elapsedInSlideMs - transitionStartMs).toFloat() / effectiveTransitionMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        return FrameSampleState(
            slideIndex = rawSlide,
            slideProgress = slideProgress,
            nextSlideIndex = if (hasNext && transitionProgress > 0f) rawSlide + 1 else null,
            transitionProgress = transitionProgress,
            slideStartMs = slideStartMs,
            slideDurationMs = perImageDurationMs,
        )
    }

    fun sampleTimelineFrameState(
        timeMs: Long,
        windows: List<SlideTimelineWindow>,
    ): FrameSampleState {
        require(windows.isNotEmpty()) { "Timeline windows must not be empty" }
        val totalMs = windows.last().endMs.coerceAtLeast(1L)
        val clampedMs = timeMs.coerceIn(0L, (totalMs - 1L).coerceAtLeast(0L))

        val activeWindow = windows.firstOrNull { clampedMs >= it.startMs && clampedMs < it.endMs }
            ?: windows.last()

        val elapsed = (clampedMs - activeWindow.startMs).coerceIn(0L, activeWindow.durationMs)
        val progress = (elapsed.toFloat() / activeWindow.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

        val transMs = activeWindow.transitionToNextMs
        val hasNext = activeWindow.slideIndex < windows.lastIndex &&
            transMs > 0L &&
            activeWindow.transitionType != VideoTransitionType.CUT
        val transitionStartOffset = activeWindow.durationMs - transMs
        val transitionProgress = if (hasNext && elapsed >= transitionStartOffset) {
            ((elapsed - transitionStartOffset).toFloat() / transMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        return FrameSampleState(
            slideIndex = activeWindow.slideIndex,
            slideProgress = progress,
            nextSlideIndex = if (hasNext && transitionProgress > 0f) activeWindow.slideIndex + 1 else null,
            transitionProgress = transitionProgress,
            activeTransitionType = activeWindow.transitionType,
            slideStartMs = activeWindow.startMs,
            slideDurationMs = activeWindow.durationMs,
        )
    }

    /**
     * Computes foreground image destination rectangle strictly preserving source aspect ratio
     * (`width / height == srcWidth / srcHeight`) with smooth Ken Burns zoom & pan,
     * per-slide motion & scale presets, and optional beat-synchronized subtle zoom pulse.
     */
    fun computeAspectPreservingForegroundRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
        slideIndex: Int,
        slideProgress: Float,
        kenBurnsEnabled: Boolean,
        beatPulse: Float = 0f,
        motionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
        scaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
    ): NormalizedRect {
        require(srcWidth > 0 && srcHeight > 0) { "Source dimensions must be positive" }
        require(dstWidth > 0 && dstHeight > 0) { "Destination dimensions must be positive" }

        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        val dstAspect = dstWidth.toFloat() / dstHeight.toFloat()

        val aspectDelta = abs(srcAspect - dstAspect) / max(srcAspect, dstAspect)
        val coverScale = max(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())
        val fitScale = min(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())

        val baseScale = when (scaleMode) {
            SlideScaleMode.FILL_CROP -> coverScale
            SlideScaleMode.FIT_WITH_BACKDROP -> fitScale
            SlideScaleMode.SMART_FIT -> if (aspectDelta <= 0.18f) coverScale else fitScale
        }

        val t = slideProgress.coerceIn(0f, 1f)
        val smoothT = t * t * (3f - 2f * t) // smoothstep easing
        val effectiveMotion = if (!kenBurnsEnabled || motionPreset == KenBurnsMotionPreset.STATIC) {
            KenBurnsMotionPreset.STATIC
        } else {
            motionPreset
        }

        val baseZoom = when (effectiveMotion) {
            KenBurnsMotionPreset.STATIC -> 1.0f
            KenBurnsMotionPreset.ZOOM_IN -> 1.00f + (0.12f * smoothT)
            KenBurnsMotionPreset.ZOOM_OUT -> 1.12f - (0.12f * smoothT)
            KenBurnsMotionPreset.PAN_LEFT,
            KenBurnsMotionPreset.PAN_RIGHT -> 1.08f
            KenBurnsMotionPreset.AUTO -> if (slideIndex % 2 == 0) {
                1.00f + (0.10f * smoothT)
            } else {
                1.10f - (0.10f * smoothT)
            }
        }
        val zoom = baseZoom * (1.0f + (beatPulse.coerceIn(0f, 1f) * 0.028f))

        val uniformScale = baseScale * zoom
        val drawnW = srcWidth.toFloat() * uniformScale
        val drawnH = srcHeight.toFloat() * uniformScale

        val maxPanX = max(0f, (drawnW - dstWidth) * 0.35f) + (dstWidth * 0.015f)
        val maxPanY = max(0f, (drawnH - dstHeight) * 0.35f) + (dstHeight * 0.015f)
        val panFactor = if (effectiveMotion == KenBurnsMotionPreset.STATIC) 0f else (smoothT - 0.5f) * 2f

        val (dirX, dirY) = when (effectiveMotion) {
            KenBurnsMotionPreset.STATIC -> 0f to 0f
            KenBurnsMotionPreset.PAN_LEFT -> -1f to 0f
            KenBurnsMotionPreset.PAN_RIGHT -> 1f to 0f
            KenBurnsMotionPreset.ZOOM_IN,
            KenBurnsMotionPreset.ZOOM_OUT -> {
                val dx = if (slideIndex % 2 == 0) 0.5f else -0.5f
                val dy = if (slideIndex % 3 == 0) -0.4f else 0.4f
                dx to dy
            }
            KenBurnsMotionPreset.AUTO -> {
                val dx = if (slideIndex % 2 == 0) 1f else -1f
                val dy = if (slideIndex % 3 == 0) -1f else 1f
                dx to dy
            }
        }

        val offsetX = when (effectiveMotion) {
            KenBurnsMotionPreset.STATIC -> 0f
            KenBurnsMotionPreset.PAN_LEFT,
            KenBurnsMotionPreset.PAN_RIGHT -> dirX * panFactor * min(maxPanX * 1.4f, drawnW * 0.06f)
            else -> dirX * panFactor * min(maxPanX, drawnW * 0.04f)
        }
        val offsetY = when (effectiveMotion) {
            KenBurnsMotionPreset.STATIC,
            KenBurnsMotionPreset.PAN_LEFT,
            KenBurnsMotionPreset.PAN_RIGHT -> 0f
            else -> dirY * panFactor * min(maxPanY, drawnH * 0.03f)
        }

        val left = ((dstWidth - drawnW) / 2f) + offsetX
        val top = ((dstHeight - drawnH) / 2f) + offsetY
        return NormalizedRect(
            left = left,
            top = top,
            right = left + drawnW,
            bottom = top + drawnH,
        )
    }

    /**
     * Computes uniform cover-fit rectangle for subtle dimmed background fill behind mismatched aspect ratios.
     */
    fun computeCoverBackdropRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
    ): NormalizedRect {
        val scale = max(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())
        val drawnW = srcWidth * scale
        val drawnH = srcHeight * scale
        val left = (dstWidth - drawnW) / 2f
        val top = (dstHeight - drawnH) / 2f
        return NormalizedRect(left, top, left + drawnW, top + drawnH)
    }

    fun resolveCaptionsForTimestamp(
        timeMs: Long,
        slideCaption: String,
        globalCaption: String,
        subtitleCues: List<TimedSubtitleCue>,
        defaultStyle: SubtitleStyle,
        slideStartMs: Long = 0L,
        slideDurationMs: Long = 3_000L,
    ): List<ResolvedCaptionDraw> {
        val activeTimed = subtitleCues
            .filter { it.text.isNotBlank() && timeMs >= it.startTimeMs && timeMs < it.endTimeMs }
            .map { cue ->
                val cueSpan = (cue.endTimeMs - cue.startTimeMs).coerceAtLeast(1L)
                val progress = ((timeMs - cue.startTimeMs).toFloat() / cueSpan.toFloat()).coerceIn(0f, 1f)
                ResolvedCaptionDraw(
                    text = cue.text.trim(),
                    style = cue.style ?: defaultStyle,
                    windowProgress = progress,
                )
            }
        if (activeTimed.isNotEmpty()) {
            return activeTimed
        }

        val fallbackText = slideCaption.trim().ifEmpty { globalCaption.trim() }
        return if (fallbackText.isNotEmpty()) {
            val safeDur = slideDurationMs.coerceAtLeast(1L)
            val progress = ((timeMs - slideStartMs).toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
            listOf(
                ResolvedCaptionDraw(
                    text = fallbackText,
                    style = defaultStyle,
                    windowProgress = progress,
                )
            )
        } else {
            emptyList()
        }
    }

    fun resolveKineticWords(
        text: String,
        progress: Float,
    ): List<KineticWordSpan> {
        val matches = WORD_REGEX.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()
        val activeIndex = (progress.coerceIn(0f, 0.9999f) * matches.size).toInt().coerceIn(0, matches.lastIndex)
        return matches.mapIndexed { idx, match ->
            KineticWordSpan(
                word = match.value,
                startOffset = match.range.first,
                endOffset = match.range.last + 1,
                isHighlighted = idx == activeIndex,
            )
        }
    }

    fun containsRtlCharacters(text: String): Boolean =
        text.any { ch ->
            ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\u08A0'..'\u08FF' ||
                ch in '\uFB50'..'\uFDFF' ||
                ch in '\uFE70'..'\uFEFF'
        }

    fun computeAudioEnvelopeGain(
        timelineTimeMs: Long,
        totalAudioDurationMs: Long,
        baseVolume: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
    ): Float {
        if (totalAudioDurationMs <= 0L) return 0f
        var envelope = 1.0f
        if (fadeInMs > 0L && timelineTimeMs < fadeInMs) {
            envelope *= (timelineTimeMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L) {
            val fadeOutStart = (totalAudioDurationMs - fadeOutMs).coerceAtLeast(0L)
            if (timelineTimeMs >= fadeOutStart) {
                val remaining = (totalAudioDurationMs - timelineTimeMs).coerceAtLeast(0L)
                envelope *= (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        return (baseVolume.coerceIn(0f, VideoExportLimits.MAX_VOLUME) * envelope).coerceAtLeast(0f)
    }
}
