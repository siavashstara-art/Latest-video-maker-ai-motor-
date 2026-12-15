package com.example.afrina.feature.video

import android.net.Uri
import android.os.SystemClock
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.MonoChip
import com.example.afrina.core.designsystem.SectionHeader
import com.example.afrina.core.i18n.LocalAfrinaStrings
import com.example.afrina.core.video.FrameRenderMath
import com.example.afrina.core.video.KenBurnsMotionPreset
import com.example.afrina.core.video.SlideScaleMode
import com.example.afrina.core.video.SubtitlePosition
import com.example.afrina.core.video.SubtitleTextAlignment
import com.example.afrina.core.video.VideoColorMath
import com.example.afrina.core.video.VideoTransitionType
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun CompositionPreviewCard(
    uiState: VideoStudioUiState,
    isFa: Boolean,
    onSeekMs: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onStopPlay: () -> Unit,
    onToggleSafeZones: (Boolean) -> Unit = {},
    onSelectSlide: (String) -> Unit = {},
) {
    val strings = LocalAfrinaStrings.current
    val totalMs = uiState.totalDurationMs

    // True 1.0x wall-clock playback (never drifts on slower devices like Note 8)
    LaunchedEffect(uiState.isPreviewPlaying, totalMs) {
        if (!uiState.isPreviewPlaying || totalMs <= 0L) return@LaunchedEffect
        val startOffset = uiState.previewTimeMs
        val startClock = SystemClock.elapsedRealtime()
        while (true) {
            delay(24L)
            val elapsed = SystemClock.elapsedRealtime() - startClock
            val nextPos = (startOffset + elapsed).coerceAtMost(totalMs)
            onSeekMs(nextPos)
            if (nextPos >= totalMs) {
                onStopPlay()
                break
            }
        }
    }

    AfrinaSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SectionHeader(
                    title = strings.videoPreviewTitle,
                    icon = Icons.Outlined.Slideshow,
                )
            }
            if (uiState.slides.isNotEmpty()) {
                FilterChip(
                    selected = uiState.showSafeZones,
                    onClick = { onToggleSafeZones(!uiState.showSafeZones) },
                    leadingIcon = { Icon(Icons.Outlined.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isFa) "کادر امن" else "Safe Zone") },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_safe_zone_chip"),
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (uiState.slides.isEmpty()) {
            Text(
                text = strings.videoNoImagesHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@AfrinaSurfaceCard
        }

        val ratio = uiState.orientation.width.toFloat() / uiState.orientation.height.toFloat()
        val maxFrameWidth = when {
            ratio < 0.8f -> 250.dp
            ratio > 1.2f -> 460.dp
            else -> 320.dp
        }

        val windows = uiState.slideWindows
        val clampedTime = uiState.previewTimeMs.coerceIn(0L, (totalMs - 1L).coerceAtLeast(0L))
        val sample = FrameRenderMath.sampleTimelineFrameState(
            timeMs = clampedTime,
            windows = windows,
        )
        val currentSlide = uiState.slides.getOrNull(sample.slideIndex)
        val nextSlide = sample.nextSlideIndex?.let { uiState.slides.getOrNull(it) }
        val activeCaptions = FrameRenderMath.resolveCaptionsForTimestamp(
            timeMs = clampedTime,
            slideCaption = currentSlide?.caption.orEmpty(),
            globalCaption = uiState.globalCaption,
            subtitleCues = uiState.subtitleCues,
            defaultStyle = uiState.subtitleStyle,
            slideStartMs = sample.slideStartMs,
            slideDurationMs = sample.slideDurationMs,
        )
        val beatPulse = FrameRenderMath.computeBeatPulseIntensity(
            timeMs = clampedTime,
            bpm = uiState.bpm,
            beatSyncEnabled = uiState.beatSyncEnabled,
        )
        val lookColorFilter = remember(uiState.lookSettings) {
            if (uiState.lookSettings.isIdentityColor) {
                null
            } else {
                ColorFilter.colorMatrix(ColorMatrix(VideoColorMath.buildColorMatrixValues(uiState.lookSettings)))
            }
        }

        val audioGain = uiState.audioDraft?.let { audio ->
            FrameRenderMath.computeAudioEnvelopeGain(
                timelineTimeMs = clampedTime,
                totalAudioDurationMs = totalMs,
                baseVolume = audio.volume,
                fadeInMs = audio.fadeInMs,
                fadeOutMs = audio.fadeOutMs,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = maxFrameWidth)
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1A1613)),
        ) {
            val density = LocalDensity.current
            val previewWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val wysiwygScale = (previewWidthPx / uiState.orientation.width.toFloat()).coerceIn(0.18f, 1.2f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val dstW = size.width.roundToInt().coerceAtLeast(1)
                val dstH = size.height.roundToInt().coerceAtLeast(1)

                fun drawPreviewSlide(
                    slide: SelectedSlideDraft?,
                    slideIndex: Int,
                    slideProgress: Float,
                    alpha: Float,
                    translateX: Float,
                    translateY: Float,
                    extraScale: Float,
                ) {
                    val bmp = slide?.previewThumbnail ?: return
                    if (alpha <= 0.01f) return
                    val scaleMode = slide.scaleMode
                    val motionPreset = slide.motionPreset
                    if (scaleMode != SlideScaleMode.FILL_CROP) {
                        val backdrop = FrameRenderMath.computeCoverBackdropRect(
                            srcWidth = bmp.width,
                            srcHeight = bmp.height,
                            dstWidth = dstW,
                            dstHeight = dstH,
                        )
                        drawImage(
                            image = bmp,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(bmp.width, bmp.height),
                            dstOffset = IntOffset((backdrop.left + translateX).roundToInt(), (backdrop.top + translateY).roundToInt()),
                            dstSize = IntSize(backdrop.width.roundToInt().coerceAtLeast(1), backdrop.height.roundToInt().coerceAtLeast(1)),
                            alpha = alpha * 0.28f,
                            colorFilter = lookColorFilter,
                        )
                    }

                    val fg = FrameRenderMath.computeAspectPreservingForegroundRect(
                        srcWidth = bmp.width,
                        srcHeight = bmp.height,
                        dstWidth = dstW,
                        dstHeight = dstH,
                        slideIndex = slideIndex,
                        slideProgress = slideProgress,
                        kenBurnsEnabled = uiState.kenBurnsEnabled,
                        beatPulse = beatPulse,
                        motionPreset = motionPreset,
                        scaleMode = scaleMode,
                    )
                    val cx = (fg.left + fg.right) * 0.5f + translateX
                    val cy = (fg.top + fg.bottom) * 0.5f + translateY
                    val w = (fg.width * extraScale).coerceAtLeast(1f)
                    val h = (fg.height * extraScale).coerceAtLeast(1f)

                    drawImage(
                        image = bmp,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bmp.width, bmp.height),
                        dstOffset = IntOffset((cx - w * 0.5f).roundToInt(), (cy - h * 0.5f).roundToInt()),
                        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                        alpha = alpha,
                        colorFilter = lookColorFilter,
                    )
                }

                val t = sample.transitionProgress
                val activeTransition = sample.activeTransitionType
                when {
                    nextSlide == null || t <= 0f || activeTransition == VideoTransitionType.CUT -> {
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, 1f, 0f, 0f, 1f)
                    }
                    activeTransition == VideoTransitionType.CROSS_FADE -> {
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, (1f - t).coerceIn(0f, 1f), 0f, 0f, 1f)
                        drawPreviewSlide(nextSlide, sample.nextSlideIndex, 0f, t.coerceIn(0f, 1f), 0f, 0f, 1f)
                    }
                    activeTransition == VideoTransitionType.SLIDE_LEFT -> {
                        val smooth = t * t * (3f - 2f * t)
                        val shift = size.width * smooth
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, 1f, -shift, 0f, 1f)
                        drawPreviewSlide(nextSlide, sample.nextSlideIndex, 0f, 1f, size.width - shift, 0f, 1f)
                    }
                    activeTransition == VideoTransitionType.SLIDE_UP -> {
                        val smooth = t * t * (3f - 2f * t)
                        val shiftY = size.height * smooth
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, 1f, 0f, -shiftY, 1f)
                        drawPreviewSlide(nextSlide, sample.nextSlideIndex, 0f, 1f, 0f, size.height - shiftY, 1f)
                    }
                    activeTransition == VideoTransitionType.ZOOM_DISSOLVE -> {
                        val smooth = t * t * (3f - 2f * t)
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, (1f - smooth).coerceIn(0f, 1f), 0f, 0f, 1f + smooth * 0.14f)
                        drawPreviewSlide(nextSlide, sample.nextSlideIndex, 0f, smooth.coerceIn(0f, 1f), 0f, 0f, 0.94f + smooth * 0.06f)
                    }
                    activeTransition == VideoTransitionType.WIPE_REVEAL -> {
                        val smooth = t * t * (3f - 2f * t)
                        drawPreviewSlide(currentSlide, sample.slideIndex, sample.slideProgress, 1f, 0f, 0f, 1f)
                        clipRect(left = 0f, top = 0f, right = size.width * smooth, bottom = size.height) {
                            drawPreviewSlide(nextSlide, sample.nextSlideIndex, 0f, 1f, 0f, 0f, 1f)
                        }
                    }
                }

                // WYSIWYG Radial Vignette
                val vig = uiState.lookSettings.vignetteIntensity.coerceIn(0f, 0.85f)
                if (vig > 0.01f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.52f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = (vig * 0.85f).coerceIn(0f, 0.88f)),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = max(size.width, size.height) * 0.78f,
                        )
                    )
                }

                // Optional Social Safe-Zone & Rule-of-Thirds guides
                if (uiState.showSafeZones) {
                    val guideColor = AfrinaPalette.ChampagneGold.copy(alpha = 0.45f)
                    val dangerColor = AfrinaPalette.RustAlert.copy(alpha = 0.55f)
                    val thirdW = size.width / 3f
                    val thirdH = size.height / 3f
                    drawLine(guideColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                    drawLine(guideColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1f)
                    drawLine(guideColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                    drawLine(guideColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1f)

                    // Safe margin box (8% sides, 12% top/bottom for Reels/Shorts UI overlays)
                    drawRect(
                        color = dangerColor,
                        topLeft = Offset(size.width * 0.08f, size.height * 0.12f),
                        size = Size(size.width * 0.84f, size.height * 0.74f),
                        style = Stroke(width = 1.5f),
                    )
                }
            }

            // Smart B-Roll Picture-in-Picture (PiP) overlay preview
            val pipThumb = currentSlide?.overlayPreviewThumbnail
            if (pipThumb != null) {
                Image(
                    bitmap = pipThumb,
                    contentDescription = "B-Roll PiP Overlay",
                    contentScale = ContentScale.Crop,
                    colorFilter = lookColorFilter,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(width = 62.dp, height = 62.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, AfrinaPalette.ChampagneGold, RoundedCornerShape(10.dp)),
                )
            }

            if (uiState.lookSettings.watermarkText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x661A1613),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = uiState.lookSettings.watermarkText.trim(),
                        color = Color(0xCCEDE6DA),
                        fontSize = (9f).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            } else if (uiState.beatSyncEnabled) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xAA1A1613),
                    border = BorderStroke(
                        1.dp,
                        if (beatPulse > 0.35f) AfrinaPalette.ChampagneGold else AfrinaPalette.WarmTaupe.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = "${uiState.bpm} BPM",
                        color = if (beatPulse > 0.35f) AfrinaPalette.ChampagneGold else AfrinaPalette.IvoryInkDark,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Stacked WYSIWYG Subtitle Overlays grouped by position band
            SubtitlePosition.entries.forEach { bandPos ->
                val bandCaptions = activeCaptions.filter { it.style.position == bandPos }
                if (bandCaptions.isNotEmpty()) {
                    val boxAlignment = when (bandPos) {
                        SubtitlePosition.TOP -> Alignment.TopCenter
                        SubtitlePosition.CENTER -> Alignment.Center
                        SubtitlePosition.BOTTOM -> Alignment.BottomCenter
                    }
                    Column(
                        modifier = Modifier
                            .align(boxAlignment)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        bandCaptions.forEach { caption ->
                            val isRtl = when (caption.style.alignment) {
                                SubtitleTextAlignment.RTL -> true
                                SubtitleTextAlignment.LTR -> false
                                SubtitleTextAlignment.CENTER,
                                SubtitleTextAlignment.AUTO_BIDI -> FrameRenderMath.containsRtlCharacters(caption.text)
                            }
                            val textAlign = when (caption.style.alignment) {
                                SubtitleTextAlignment.CENTER -> TextAlign.Center
                                SubtitleTextAlignment.RTL -> TextAlign.Start
                                SubtitleTextAlignment.LTR -> TextAlign.Start
                                SubtitleTextAlignment.AUTO_BIDI -> TextAlign.Center
                            }
                            val layoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                            val densityFactor = (uiState.orientation.width.coerceAtMost(uiState.orientation.height) / 720f).coerceAtLeast(0.75f)
                            val scaledPx = caption.style.fontSizeSp.coerceIn(14f, 54f) * densityFactor * 1.45f * wysiwygScale
                            val previewSp = with(density) { scaledPx.toSp() }

                            val annotatedCaption = buildAnnotatedString {
                                if (!caption.style.kineticCaptionsEnabled) {
                                    append(caption.text)
                                } else {
                                    val words = FrameRenderMath.resolveKineticWords(caption.text, caption.windowProgress)
                                    if (words.isEmpty()) {
                                        append(caption.text)
                                    } else {
                                        var cursor = 0
                                        for (span in words) {
                                            if (span.startOffset > cursor) {
                                                append(caption.text.substring(cursor, span.startOffset))
                                            }
                                            if (span.isHighlighted) {
                                                withStyle(
                                                    SpanStyle(
                                                        color = Color(caption.style.kineticHighlightColorArgb),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = previewSp * 1.14f,
                                                    )
                                                ) {
                                                    append(span.word)
                                                }
                                            } else {
                                                append(span.word)
                                            }
                                            cursor = span.endOffset
                                        }
                                        if (cursor < caption.text.length) {
                                            append(caption.text.substring(cursor))
                                        }
                                    }
                                }
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                                Surface(
                                    shape = RoundedCornerShape(if (caption.style.roundedPill) 8.dp else 2.dp),
                                    color = Color(caption.style.backgroundColorArgb),
                                ) {
                                    Text(
                                        text = annotatedCaption,
                                        color = Color(caption.style.textColorArgb),
                                        fontWeight = if (caption.style.bold) FontWeight.Bold else FontWeight.Normal,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = previewSp,
                                            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
                                        ),
                                        textAlign = textAlign,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalIconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_play_pause_button"),
            ) {
                Icon(
                    imageVector = if (uiState.isPreviewPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (uiState.isPreviewPlaying) "Pause preview" else "Play preview",
                )
            }
            Slider(
                value = uiState.previewTimeMs.toFloat(),
                onValueChange = { onSeekMs(it.roundToInt().toLong()) },
                valueRange = 0f..totalMs.coerceAtLeast(1L).toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("preview_timeline_slider"),
            )
            MonoChip(
                text = "${formatSeconds(uiState.previewTimeMs)} / ${formatSeconds(totalMs)}",
            )
        }

        Spacer(Modifier.height(8.dp))
        MultiTrackTimelineStrip(
            uiState = uiState,
            isFa = isFa,
            onSelectSlide = onSelectSlide,
            onSeekMs = onSeekMs,
        )

        if (audioGain != null && uiState.audioDraft != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isFa) "بهره صدا در لحظه: ${(audioGain * 100).roundToInt()}%" else "Audio envelope gain: ${(audioGain * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MonoChip(
                    text = "${uiState.audioDraft.mimeType.substringAfter('/')} • ${formatSeconds(uiState.audioDraft.trimStartMs)}-${formatSeconds(uiState.audioDraft.trimEndMs)}",
                )
            }
        }
    }
}

@Composable
fun ExportedMp4PlayerBox(
    mp4UriString: String,
    isFa: Boolean,
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(mp4UriString) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF14110F),
        border = BorderStroke(1.dp, AfrinaPalette.SageHealthy.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .testTag("exported_mp4_video_view"),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.parse(mp4UriString))
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            isPlaying = false
                        }
                        videoViewRef = this
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        val vv = videoViewRef ?: return@Button
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mp4_player_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) {
                            if (isFa) "توقف" else "Pause"
                        } else {
                            if (isFa) "پخش MP4" else "Play MP4"
                        }
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        videoViewRef?.let { vv ->
                            vv.seekTo(0)
                            vv.start()
                            isPlaying = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = if (isFa) "پخش مجدد" else "Replay MP4",
                    )
                }
            }
        }
    }
}

internal fun formatSeconds(ms: Long): String = VideoColorMath.formatTimecode(ms)
