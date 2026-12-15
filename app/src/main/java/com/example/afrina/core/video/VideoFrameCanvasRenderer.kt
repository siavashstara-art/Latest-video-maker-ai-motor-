package com.example.afrina.core.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders single video frames onto a reusable ARGB_8888 Bitmap with:
 * - Warm studio gradient + dimmed cover backdrop for mismatched aspect ratios
 * - Aspect-preserving Ken Burns pan/zoom presets + Audio Beat Sync pulse
 * - 6 cinematic transitions (Cross Fade, Slide Left, Slide Up, Zoom Dissolve, Wipe Reveal, Cut)
 * - WYSIWYG ColorMatrix grading, radial vignette, and optional studio watermark badge
 * - B-Roll Picture-in-Picture (PiP) rounded overlay card
 * - Stacked, cached Persian RTL / English LTR captions (including Kinetic word-by-word highlight)
 */
class VideoFrameCanvasRenderer(
    private val targetWidth: Int,
    private val targetHeight: Int,
    context: Context? = null,
) {
    val frameBitmap: Bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frameBitmap)

    private val customTypeface: Typeface? = context?.let { ctx ->
        runCatching { ResourcesCompat.getFont(ctx, R.font.vazirmatn) }.getOrNull()
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(),
            intArrayOf(0xFF1A1613.toInt(), 0xFF28211C.toInt(), 0xFF1A1613.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val backdropImagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        alpha = 68
    }
    private val foregroundPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = 0xFFD6B58A.toInt()
    }
    private val pipShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x66000000
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        isSubpixelText = true
    }
    private val watermarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAEDE6DA.toInt()
        textSize = (targetWidth.coerceAtMost(targetHeight) * 0.025f).coerceIn(16f, 34f)
        typeface = Typeface.create(customTypeface ?: Typeface.SANS_SERIF, Typeface.BOLD)
        setShadowLayer(3f, 0f, 1.5f, 0x99000000.toInt())
    }
    private val watermarkBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x551A1613
    }

    private val tempRect = RectF()
    private val pillRect = RectF()
    private val pipRect = RectF()
    private val pipClipPath = Path()
    private val wipeRect = RectF()

    private var cachedLookKey: VideoLookSettings? = null
    private var cachedColorFilter: ColorMatrixColorFilter? = null
    private var cachedVignetteIntensity: Float = -1f

    private data class CaptionCacheKey(
        val text: String,
        val fontSizeSp: Float,
        val bold: Boolean,
        val alignment: SubtitleTextAlignment,
        val textColorArgb: Int,
        val kineticEnabled: Boolean,
        val kineticHighlightArgb: Int,
        val highlightedWordIdx: Int,
        val maxTextWidth: Int,
    )

    private var lastCaptionKey: CaptionCacheKey? = null
    private var lastCaptionLayout: StaticLayout? = null
    private var lastCaptionMaxLineW: Float = 0f

    fun drawFrame(
        currentBitmap: Bitmap,
        nextBitmap: Bitmap?,
        sampleState: FrameSampleState,
        transitionType: VideoTransitionType,
        kenBurnsEnabled: Boolean,
        captions: List<ResolvedCaptionDraw>,
        beatPulse: Float = 0f,
        pipOverlayBitmap: Bitmap? = null,
        lookSettings: VideoLookSettings = VideoLookSettings(),
        currentMotionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
        nextMotionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
        currentScaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
        nextScaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
    ) {
        updateColorFilterIfNeeded(lookSettings)
        canvas.drawRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(), bgPaint)

        val effectiveTransition = if (sampleState.nextSlideIndex != null) {
            sampleState.activeTransitionType
        } else {
            transitionType
        }
        val t = sampleState.transitionProgress

        when {
            nextBitmap == null || t <= 0f || effectiveTransition == VideoTransitionType.CUT -> {
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
            }

            effectiveTransition == VideoTransitionType.CROSS_FADE -> {
                val curAlpha = ((1f - t) * 255f).roundToInt().coerceIn(0, 255)
                val nextAlpha = (t * 255f).roundToInt().coerceIn(0, 255)
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = curAlpha,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = nextAlpha,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = nextMotionPreset,
                    scaleMode = nextScaleMode,
                )
            }

            effectiveTransition == VideoTransitionType.SLIDE_LEFT -> {
                val smooth = t * t * (3f - 2f * t)
                val shift = targetWidth.toFloat() * smooth
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = -shift,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = targetWidth.toFloat() - shift,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = nextMotionPreset,
                    scaleMode = nextScaleMode,
                )
            }

            effectiveTransition == VideoTransitionType.SLIDE_UP -> {
                val smooth = t * t * (3f - 2f * t)
                val shiftY = targetHeight.toFloat() * smooth
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = 0f,
                    translateY = -shiftY,
                    extraScale = 1f,
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = 0f,
                    translateY = targetHeight.toFloat() - shiftY,
                    extraScale = 1f,
                    motionPreset = nextMotionPreset,
                    scaleMode = nextScaleMode,
                )
            }

            effectiveTransition == VideoTransitionType.ZOOM_DISSOLVE -> {
                val smooth = t * t * (3f - 2f * t)
                val curAlpha = ((1f - smooth) * 255f).roundToInt().coerceIn(0, 255)
                val nextAlpha = (smooth * 255f).roundToInt().coerceIn(0, 255)
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = curAlpha,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f + (smooth * 0.14f),
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = nextAlpha,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 0.94f + (smooth * 0.06f),
                    motionPreset = nextMotionPreset,
                    scaleMode = nextScaleMode,
                )
            }

            effectiveTransition == VideoTransitionType.WIPE_REVEAL -> {
                val smooth = t * t * (3f - 2f * t)
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = currentMotionPreset,
                    scaleMode = currentScaleMode,
                )
                val wipeRight = targetWidth.toFloat() * smooth
                wipeRect.set(0f, 0f, wipeRight, targetHeight.toFloat())
                canvas.save()
                canvas.clipRect(wipeRect)
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    beatPulse = beatPulse,
                    alpha = 255,
                    translateX = 0f,
                    translateY = 0f,
                    extraScale = 1f,
                    motionPreset = nextMotionPreset,
                    scaleMode = nextScaleMode,
                )
                canvas.restore()
            }
        }

        drawVignetteIfNeeded(lookSettings.vignetteIntensity)

        if (pipOverlayBitmap != null && !pipOverlayBitmap.isRecycled) {
            drawPipOverlay(pipOverlayBitmap, sampleState.slideProgress, beatPulse)
        }

        if (lookSettings.watermarkText.isNotBlank()) {
            drawWatermark(lookSettings.watermarkText.trim())
        }

        // Stack multiple active captions by position band so simultaneous cues never collide
        val occupiedOffsetsByBand = mutableMapOf<SubtitlePosition, Float>()
        captions.forEach { caption ->
            val currentOffset = occupiedOffsetsByBand[caption.style.position] ?: 0f
            val usedHeight = drawCaption(
                text = caption.text,
                style = caption.style,
                windowProgress = caption.windowProgress,
                stackOffsetPx = currentOffset,
            )
            if (usedHeight > 0f) {
                occupiedOffsetsByBand[caption.style.position] = currentOffset + usedHeight + 12f
            }
        }
    }

    private fun updateColorFilterIfNeeded(look: VideoLookSettings) {
        if (cachedLookKey == look) return
        cachedLookKey = look
        cachedColorFilter = if (look.isIdentityColor) {
            null
        } else {
            ColorMatrixColorFilter(ColorMatrix(VideoColorMath.buildColorMatrixValues(look)))
        }
        foregroundPaint.colorFilter = cachedColorFilter
        backdropImagePaint.colorFilter = cachedColorFilter
    }

    private fun drawVignetteIfNeeded(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 0.85f)
        if (clamped <= 0.01f) return
        if (clamped != cachedVignetteIntensity) {
            cachedVignetteIntensity = clamped
            val edgeAlpha = (clamped * 215f).roundToInt().coerceIn(0, 225)
            val edgeColor = (edgeAlpha shl 24)
            val radius = max(targetWidth, targetHeight) * 0.78f
            vignettePaint.shader = RadialGradient(
                targetWidth * 0.5f,
                targetHeight * 0.5f,
                radius,
                intArrayOf(0x00000000, 0x00000000, edgeColor),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(), vignettePaint)
    }

    private fun drawWatermark(text: String) {
        val marginX = targetWidth * 0.045f
        val marginY = targetHeight * 0.04f
        val textW = watermarkPaint.measureText(text)
        val fm = watermarkPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val padX = 14f
        val padY = 8f
        tempRect.set(
            marginX,
            marginY,
            marginX + textW + padX * 2f,
            marginY + textH + padY * 2f,
        )
        canvas.drawRoundRect(tempRect, 12f, 12f, watermarkBgPaint)
        canvas.drawText(text, marginX + padX, marginY + padY - fm.ascent, watermarkPaint)
    }

    private fun drawSlide(
        bitmap: Bitmap,
        slideIndex: Int,
        slideProgress: Float,
        kenBurnsEnabled: Boolean,
        beatPulse: Float,
        alpha: Int,
        translateX: Float,
        translateY: Float,
        extraScale: Float,
        motionPreset: KenBurnsMotionPreset,
        scaleMode: SlideScaleMode,
    ) {
        if (alpha <= 0) return

        canvas.save()
        if (translateX != 0f || translateY != 0f) {
            canvas.translate(translateX, translateY)
        }
        canvas.clipRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat())

        if (scaleMode != SlideScaleMode.FILL_CROP) {
            val backdrop = FrameRenderMath.computeCoverBackdropRect(
                srcWidth = bitmap.width,
                srcHeight = bitmap.height,
                dstWidth = targetWidth,
                dstHeight = targetHeight,
            )
            backdropImagePaint.alpha = ((alpha / 255f) * 68f).roundToInt().coerceIn(0, 255)
            tempRect.set(backdrop.left, backdrop.top, backdrop.right, backdrop.bottom)
            canvas.drawBitmap(bitmap, null, tempRect, backdropImagePaint)
        }

        val fg = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = bitmap.width,
            srcHeight = bitmap.height,
            dstWidth = targetWidth,
            dstHeight = targetHeight,
            slideIndex = slideIndex,
            slideProgress = slideProgress,
            kenBurnsEnabled = kenBurnsEnabled,
            beatPulse = beatPulse,
            motionPreset = motionPreset,
            scaleMode = scaleMode,
        )
        val cx = (fg.left + fg.right) * 0.5f
        val cy = (fg.top + fg.bottom) * 0.5f
        val halfW = (fg.width * 0.5f) * extraScale
        val halfH = (fg.height * 0.5f) * extraScale

        foregroundPaint.alpha = alpha
        tempRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        canvas.drawBitmap(bitmap, null, tempRect, foregroundPaint)

        canvas.restore()
    }

    private fun drawPipOverlay(
        pipBitmap: Bitmap,
        slideProgress: Float,
        beatPulse: Float,
    ) {
        val margin = targetWidth * 0.055f
        val pulseScale = 1f + (beatPulse.coerceIn(0f, 1f) * 0.04f)
        val baseW = (targetWidth * 0.27f) * pulseScale
        val srcAspect = (pipBitmap.width.toFloat() / pipBitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.6f, 1.6f)
        val pipH = (baseW / srcAspect).coerceAtMost(targetHeight * 0.26f)
        val pipW = (pipH * srcAspect)

        // Subtle entrance slide-in during the first 15% of the slide
        val enterFrac = (slideProgress / 0.15f).coerceIn(0f, 1f)
        val offsetY = (1f - enterFrac) * -18f

        val right = targetWidth - margin
        val left = right - pipW
        val top = (targetHeight * 0.06f) + offsetY
        val bottom = top + pipH

        pipRect.set(left + 4f, top + 6f, right + 4f, bottom + 6f)
        canvas.drawRoundRect(pipRect, 20f, 20f, pipShadowPaint)

        pipRect.set(left, top, right, bottom)
        pipClipPath.reset()
        pipClipPath.addRoundRect(pipRect, 20f, 20f, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(pipClipPath)
        foregroundPaint.alpha = (enterFrac * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(pipBitmap, null, pipRect, foregroundPaint)
        canvas.restore()

        pipBorderPaint.alpha = (enterFrac * 235f).roundToInt().coerceIn(0, 255)
        canvas.drawRoundRect(pipRect, 20f, 20f, pipBorderPaint)
    }

    private fun drawCaption(
        text: String,
        style: SubtitleStyle,
        windowProgress: Float,
        stackOffsetPx: Float,
    ): Float {
        if (text.isBlank()) return 0f
        val horizontalMargin = targetWidth * 0.08f
        val maxTextWidth = (targetWidth - horizontalMargin * 2f).roundToInt().coerceAtLeast(120)

        val kineticSpans = if (style.kineticCaptionsEnabled) {
            FrameRenderMath.resolveKineticWords(text, windowProgress)
        } else {
            emptyList()
        }
        val activeWordIdx = kineticSpans.indexOfFirst { it.isHighlighted }

        val cacheKey = CaptionCacheKey(
            text = text,
            fontSizeSp = style.fontSizeSp,
            bold = style.bold,
            alignment = style.alignment,
            textColorArgb = style.textColorArgb,
            kineticEnabled = style.kineticCaptionsEnabled,
            kineticHighlightArgb = style.kineticHighlightColorArgb,
            highlightedWordIdx = activeWordIdx,
            maxTextWidth = maxTextWidth,
        )

        val isRtl = when (style.alignment) {
            SubtitleTextAlignment.RTL -> true
            SubtitleTextAlignment.LTR -> false
            SubtitleTextAlignment.CENTER -> FrameRenderMath.containsRtlCharacters(text)
            SubtitleTextAlignment.AUTO_BIDI -> FrameRenderMath.containsRtlCharacters(text)
        }

        val layoutAlignment = when (style.alignment) {
            SubtitleTextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            SubtitleTextAlignment.RTL -> Layout.Alignment.ALIGN_NORMAL
            SubtitleTextAlignment.LTR -> Layout.Alignment.ALIGN_NORMAL
            SubtitleTextAlignment.AUTO_BIDI -> Layout.Alignment.ALIGN_CENTER
        }

        val layout: StaticLayout
        val contentMaxLineW: Float
        if (cacheKey == lastCaptionKey && lastCaptionLayout != null) {
            layout = lastCaptionLayout!!
            contentMaxLineW = lastCaptionMaxLineW
        } else {
            val densityFactor = (targetHeight.coerceAtMost(targetWidth) / 720f).coerceAtLeast(0.75f)
            val scaledTextSize = style.fontSizeSp.coerceIn(14f, 54f) * densityFactor * 1.45f

            textPaint.color = style.textColorArgb
            textPaint.textSize = scaledTextSize
            val baseTypeface = customTypeface ?: Typeface.SANS_SERIF
            textPaint.typeface = Typeface.create(
                baseTypeface,
                if (style.bold) Typeface.BOLD else Typeface.NORMAL,
            )
            if (style.outlineEnabled) {
                textPaint.setShadowLayer(5f, 0f, 2f, 0xCC000000.toInt())
            } else {
                textPaint.clearShadowLayer()
            }

            val textDir = if (isRtl) {
                TextDirectionHeuristics.FIRSTSTRONG_RTL
            } else {
                TextDirectionHeuristics.FIRSTSTRONG_LTR
            }

            val renderedSequence: CharSequence = if (style.kineticCaptionsEnabled && activeWordIdx >= 0) {
                val ssb = SpannableStringBuilder(text)
                val active = kineticSpans[activeWordIdx]
                ssb.setSpan(
                    ForegroundColorSpan(style.kineticHighlightColorArgb),
                    active.startOffset,
                    active.endOffset,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                ssb.setSpan(
                    RelativeSizeSpan(1.14f),
                    active.startOffset,
                    active.endOffset,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                ssb.setSpan(
                    StyleSpan(Typeface.BOLD),
                    active.startOffset,
                    active.endOffset,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                ssb
            } else {
                text
            }

            val built = StaticLayout.Builder
                .obtain(renderedSequence, 0, renderedSequence.length, textPaint, maxTextWidth)
                .setAlignment(layoutAlignment)
                .setTextDirection(textDir)
                .setIncludePad(false)
                .setLineSpacing(6f, 1.08f)
                .build()

            var maxW = 0f
            for (i in 0 until built.lineCount) {
                maxW = maxOf(maxW, built.getLineWidth(i))
            }
            lastCaptionKey = cacheKey
            lastCaptionLayout = built
            lastCaptionMaxLineW = maxW
            layout = built
            contentMaxLineW = maxW
        }

        val padX = 28f
        val padY = 18f
        val boxW = (contentMaxLineW + padX * 2f).coerceAtMost(maxTextWidth + padX * 2f)
        val boxH = layout.height + padY * 2f

        val topY = when (style.position) {
            SubtitlePosition.TOP -> (targetHeight * 0.08f) + stackOffsetPx
            SubtitlePosition.CENTER -> ((targetHeight - boxH) * 0.5f) + stackOffsetPx
            SubtitlePosition.BOTTOM -> (targetHeight - boxH - (targetHeight * 0.08f)) - stackOffsetPx
        }.coerceIn(12f, (targetHeight - boxH - 12f).coerceAtLeast(12f))

        val pillLeft = (targetWidth - boxW) * 0.5f
        pillRect.set(pillLeft, topY, pillLeft + boxW, topY + boxH)

        scrimPaint.color = style.backgroundColorArgb
        if (style.roundedPill) {
            canvas.drawRoundRect(pillRect, 22f, 22f, scrimPaint)
        } else {
            canvas.drawRect(pillRect, scrimPaint)
        }

        canvas.save()
        val textStartX = when (layoutAlignment) {
            Layout.Alignment.ALIGN_CENTER -> (targetWidth - maxTextWidth) * 0.5f
            else -> if (isRtl) pillRect.right - padX - maxTextWidth else pillRect.left + padX
        }
        canvas.translate(textStartX, topY + padY)
        layout.draw(canvas)
        canvas.restore()
        return boxH
    }

    fun release() {
        lastCaptionLayout = null
        lastCaptionKey = null
        frameBitmap.recycle()
    }
}
