package com.example.afrina.feature.video

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.afrina.core.domain.VideoCompositionRepository
import com.example.afrina.core.video.AndroidImageDecoder
import com.example.afrina.core.video.AudioBeatAnalyzer
import com.example.afrina.core.video.AudioTrackSpec
import com.example.afrina.core.video.FrameRenderMath
import com.example.afrina.core.video.KenBurnsMotionPreset
import com.example.afrina.core.video.SlideScaleMode
import com.example.afrina.core.video.SlideTimelineWindow
import com.example.afrina.core.video.SmartBRollPlanner
import com.example.afrina.core.video.StreamingAudioTranscoder
import com.example.afrina.core.video.SubtitleCodec
import com.example.afrina.core.video.SubtitlePosition
import com.example.afrina.core.video.SubtitleStyle
import com.example.afrina.core.video.SubtitleTextAlignment
import com.example.afrina.core.video.TimedSubtitleCue
import com.example.afrina.core.video.ToneScriptGenerator
import com.example.afrina.core.video.VideoColorGradePreset
import com.example.afrina.core.video.VideoCompositionJob
import com.example.afrina.core.video.VideoCompositionRequest
import com.example.afrina.core.video.VideoExportLimits
import com.example.afrina.core.video.VideoImageItem
import com.example.afrina.core.video.VideoLookSettings
import com.example.afrina.core.video.VideoOrientation
import com.example.afrina.core.video.VideoQualityProfile
import com.example.afrina.core.video.VideoTransitionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class SelectedSlideDraft(
    val id: String,
    val uriString: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val caption: String = "",
    val previewThumbnail: ImageBitmap? = null,
    val overlayPipUriString: String? = null,
    val overlayTag: String? = null,
    val overlayPreviewThumbnail: ImageBitmap? = null,
    val durationMsOverride: Long? = null,
    val motionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
    val scaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
    val transitionToNextOverride: VideoTransitionType? = null,
)

data class SelectedAudioDraft(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sourceDurationMs: Long,
    val sampleRateHz: Int,
    val channelCount: Int,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long,
    val volume: Float = 1.0f,
    val fadeInMs: Long = 400L,
    val fadeOutMs: Long = 600L,
    val loopToMatchVideo: Boolean = true,
)

data class VideoStudioUiState(
    val projectTitle: String = "AFRINA Local Reel",
    val slides: List<SelectedSlideDraft> = emptyList(),
    val selectedSlideId: String? = null,
    val orientation: VideoOrientation = VideoOrientation.PORTRAIT_720P,
    val qualityProfile: VideoQualityProfile = VideoQualityProfile.STANDARD_HQ,
    val fps: Int = 24,
    val perImageDurationMs: Long = 3_000L,
    val transitionType: VideoTransitionType = VideoTransitionType.CROSS_FADE,
    val transitionDurationMs: Long = 500L,
    val kenBurnsEnabled: Boolean = true,
    val lookSettings: VideoLookSettings = VideoLookSettings(),
    val showSafeZones: Boolean = false,
    val globalCaption: String = "",
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val subtitleCues: List<TimedSubtitleCue> = emptyList(),
    val audioDraft: SelectedAudioDraft? = null,
    val beatSyncEnabled: Boolean = false,
    val bpm: Int = 120,
    val toneDial: Float = 0.5f,
    val previewTimeMs: Long = 0L,
    val isPreviewPlaying: Boolean = false,
    val isSubmitting: Boolean = false,
    val feedbackMessage: String? = null,
    val jobs: List<VideoCompositionJob> = emptyList(),
) {
    val slideWindows: List<SlideTimelineWindow>
        get() = FrameRenderMath.buildSlideTimeline(
            slideDurationsMs = slides.map { it.durationMsOverride ?: perImageDurationMs },
            requestedTransitionMs = transitionDurationMs,
            defaultTransitionType = transitionType,
            transitionOverrides = slides.map { it.transitionToNextOverride },
        )

    val totalDurationMs: Long
        get() = FrameRenderMath.computeTotalDurationMs(slideWindows)

    val effectiveTransitionMs: Long
        get() = FrameRenderMath.computeEffectiveTransitionMs(
            imageCount = slides.size,
            perImageDurationMs = perImageDurationMs,
            requestedTransitionMs = transitionDurationMs,
            transitionType = transitionType,
        )
}

class VideoStudioViewModel(
    private val appContext: Context,
    private val repository: VideoCompositionRepository,
) : ViewModel() {

    private val draftState = MutableStateFlow(VideoStudioUiState())

    val uiState: StateFlow<VideoStudioUiState> = combine(
        draftState,
        repository.observeJobs(),
    ) { draft, jobs ->
        draft.copy(jobs = jobs)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VideoStudioUiState(),
    )

    fun updateTitle(title: String) {
        draftState.update { it.copy(projectTitle = title) }
    }

    fun selectSlide(slideId: String?) {
        draftState.update { state ->
            val window = slideId?.let { id ->
                val idx = state.slides.indexOfFirst { it.id == id }
                if (idx >= 0) state.slideWindows.getOrNull(idx) else null
            }
            state.copy(
                selectedSlideId = slideId,
                previewTimeMs = window?.startMs ?: state.previewTimeMs,
                isPreviewPlaying = false,
            )
        }
    }

    fun setOrientation(orientation: VideoOrientation) {
        draftState.update { it.copy(orientation = orientation, feedbackMessage = null) }
    }

    fun setQualityProfile(profile: VideoQualityProfile) {
        draftState.update { state ->
            // Fast Draft defaults smoothly to 540p if user was on 720p/1080p, without overriding square
            state.copy(qualityProfile = profile, feedbackMessage = null)
        }
    }

    fun setFps(fps: Int) {
        draftState.update {
            it.copy(fps = fps.coerceIn(VideoExportLimits.MIN_FPS, VideoExportLimits.MAX_FPS))
        }
    }

    fun setPerImageDurationMs(durationMs: Long) {
        val clamped = durationMs.coerceIn(
            VideoExportLimits.MIN_IMAGE_DURATION_MS,
            VideoExportLimits.MAX_IMAGE_DURATION_MS,
        )
        draftState.update { state ->
            val updated = state.copy(perImageDurationMs = clamped)
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun setSlideDurationOverride(slideId: String, durationMs: Long?) {
        val clamped = durationMs?.coerceIn(
            VideoExportLimits.MIN_IMAGE_DURATION_MS,
            VideoExportLimits.MAX_IMAGE_DURATION_MS,
        )
        draftState.update { state ->
            val nextSlides = state.slides.map { s ->
                if (s.id == slideId) s.copy(durationMsOverride = clamped) else s
            }
            val updated = state.copy(slides = nextSlides)
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun setSlideMotionPreset(slideId: String, preset: KenBurnsMotionPreset) {
        draftState.update { state ->
            state.copy(
                slides = state.slides.map { s ->
                    if (s.id == slideId) s.copy(motionPreset = preset) else s
                }
            )
        }
    }

    fun setSlideScaleMode(slideId: String, scaleMode: SlideScaleMode) {
        draftState.update { state ->
            state.copy(
                slides = state.slides.map { s ->
                    if (s.id == slideId) s.copy(scaleMode = scaleMode) else s
                }
            )
        }
    }

    fun setSlideTransitionOverride(slideId: String, transitionType: VideoTransitionType?) {
        draftState.update { state ->
            state.copy(
                slides = state.slides.map { s ->
                    if (s.id == slideId) s.copy(transitionToNextOverride = transitionType) else s
                }
            )
        }
    }

    fun setTransitionType(type: VideoTransitionType) {
        draftState.update { it.copy(transitionType = type) }
    }

    fun setTransitionDurationMs(durationMs: Long) {
        draftState.update {
            it.copy(
                transitionDurationMs = durationMs.coerceIn(
                    VideoExportLimits.MIN_TRANSITION_MS,
                    VideoExportLimits.MAX_TRANSITION_MS,
                )
            )
        }
    }

    fun setKenBurnsEnabled(enabled: Boolean) {
        draftState.update { it.copy(kenBurnsEnabled = enabled) }
    }

    fun setColorGradePreset(preset: VideoColorGradePreset) {
        draftState.update { state ->
            state.copy(
                lookSettings = state.lookSettings.copy(
                    preset = preset,
                    contrast = preset.defaultContrast,
                    saturation = preset.defaultSaturation,
                    warmth = preset.defaultWarmth,
                )
            )
        }
    }

    fun setLookContrast(contrast: Float) {
        draftState.update {
            it.copy(lookSettings = it.lookSettings.copy(contrast = contrast.coerceIn(0.80f, 1.35f)))
        }
    }

    fun setLookSaturation(saturation: Float) {
        draftState.update {
            it.copy(lookSettings = it.lookSettings.copy(saturation = saturation.coerceIn(0f, 1.5f)))
        }
    }

    fun setVignetteIntensity(intensity: Float) {
        draftState.update {
            it.copy(lookSettings = it.lookSettings.copy(vignetteIntensity = intensity.coerceIn(0f, 0.75f)))
        }
    }

    fun setWatermarkText(text: String) {
        draftState.update {
            it.copy(lookSettings = it.lookSettings.copy(watermarkText = text.take(28)))
        }
    }

    fun toggleSafeZones(show: Boolean) {
        draftState.update { it.copy(showSafeZones = show) }
    }

    fun setGlobalCaption(caption: String) {
        draftState.update { it.copy(globalCaption = caption) }
    }

    fun updatePrompt(prompt: String) {
        setGlobalCaption(prompt)
    }

    fun setSubtitlePosition(position: SubtitlePosition) {
        draftState.update { it.copy(subtitleStyle = it.subtitleStyle.copy(position = position)) }
    }

    fun setSubtitleAlignment(alignment: SubtitleTextAlignment) {
        draftState.update { it.copy(subtitleStyle = it.subtitleStyle.copy(alignment = alignment)) }
    }

    fun setSubtitleFontSizeSp(sizeSp: Float) {
        draftState.update {
            it.copy(subtitleStyle = it.subtitleStyle.copy(fontSizeSp = sizeSp.coerceIn(16f, 40f)))
        }
    }

    fun setSubtitleBold(bold: Boolean) {
        draftState.update { it.copy(subtitleStyle = it.subtitleStyle.copy(bold = bold)) }
    }

    fun setSubtitleOutlineEnabled(enabled: Boolean) {
        draftState.update { it.copy(subtitleStyle = it.subtitleStyle.copy(outlineEnabled = enabled)) }
    }

    fun setKineticCaptionsEnabled(enabled: Boolean) {
        draftState.update {
            it.copy(subtitleStyle = it.subtitleStyle.copy(kineticCaptionsEnabled = enabled))
        }
    }

    fun setKineticHighlightColor(colorArgb: Int) {
        draftState.update {
            it.copy(subtitleStyle = it.subtitleStyle.copy(kineticHighlightColorArgb = colorArgb))
        }
    }

    fun importSrtSubtitles(rawSrt: String, isFa: Boolean) {
        val totalMs = draftState.value.totalDurationMs.takeIf { it > 0L }
        val parsed = SubtitleCodec.parseSrt(rawSrt, maxTotalDurationMs = totalMs)
        if (parsed.isEmpty()) {
            draftState.update {
                it.copy(
                    feedbackMessage = if (isFa) {
                        "فرمت زیرنویس SRT معتبر نبود یا متنی یافت نشد."
                    } else {
                        "No valid SRT subtitle cues found."
                    }
                )
            }
            return
        }
        draftState.update {
            it.copy(
                subtitleCues = parsed,
                feedbackMessage = if (isFa) {
                    "${parsed.size} خط زیرنویس SRT با موفقیت بارگذاری شد."
                } else {
                    "Imported ${parsed.size} SRT subtitle cues."
                },
            )
        }
    }

    fun exportSrtText(): String = SubtitleCodec.exportSrt(draftState.value.subtitleCues)

    fun setBeatSyncEnabled(enabled: Boolean) {
        draftState.update { state ->
            val nextDuration = if (enabled) {
                FrameRenderMath.computeBeatSnappedDurationMs(state.perImageDurationMs, state.bpm)
            } else {
                state.perImageDurationMs
            }
            val updated = state.copy(beatSyncEnabled = enabled, perImageDurationMs = nextDuration)
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun setBpm(bpm: Int) {
        val safeBpm = bpm.coerceIn(60, 180)
        draftState.update { state ->
            val nextDuration = if (state.beatSyncEnabled) {
                FrameRenderMath.computeBeatSnappedDurationMs(state.perImageDurationMs, safeBpm)
            } else {
                state.perImageDurationMs
            }
            val updated = state.copy(bpm = safeBpm, perImageDurationMs = nextDuration)
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun snapDurationToBeat() {
        draftState.update { state ->
            val snapped = FrameRenderMath.computeBeatSnappedDurationMs(state.perImageDurationMs, state.bpm)
            val updated = state.copy(beatSyncEnabled = true, perImageDurationMs = snapped)
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun setToneDial(dial: Float) {
        draftState.update { it.copy(toneDial = dial.coerceIn(0f, 1f)) }
    }

    fun applyToneScript(isFa: Boolean) {
        draftState.update { state ->
            if (state.slides.isEmpty()) {
                return@update state.copy(
                    feedbackMessage = if (isFa) {
                        "ابتدا حداقل یک تصویر برای تولید سناریو و زیرنویس انتخاب کنید."
                    } else {
                        "Select at least one image before applying a script tone."
                    }
                )
            }
            val plan = ToneScriptGenerator.generate(
                projectTitle = state.projectTitle,
                slideCount = state.slides.size,
                toneDial = state.toneDial,
                isFa = isFa,
                perSlideDurationMs = state.perImageDurationMs,
                bpm = state.bpm,
                beatSyncEnabled = state.beatSyncEnabled,
            )
            val updatedSlides = state.slides.mapIndexed { idx, slide ->
                slide.copy(
                    caption = plan.slideCaptions.getOrElse(idx) { slide.caption },
                    overlayTag = plan.bRollTags.getOrElse(idx) { slide.overlayTag },
                )
            }
            // Align cue timestamps with actual per-slide timeline windows
            val windows = FrameRenderMath.buildSlideTimeline(
                slideDurationsMs = updatedSlides.map { it.durationMsOverride ?: state.perImageDurationMs },
                requestedTransitionMs = state.transitionDurationMs,
                defaultTransitionType = state.transitionType,
                transitionOverrides = updatedSlides.map { it.transitionToNextOverride },
            )
            val alignedCues = windows.mapIndexed { idx, win ->
                TimedSubtitleCue(
                    id = "tone-${UUID.randomUUID().toString().take(6)}",
                    text = updatedSlides[idx].caption,
                    startTimeMs = win.startMs,
                    endTimeMs = (win.endMs - 80L).coerceAtLeast(win.startMs + 400L),
                )
            }
            state.copy(
                slides = updatedSlides,
                globalCaption = plan.globalCaption,
                subtitleCues = alignedCues,
                subtitleStyle = state.subtitleStyle.copy(kineticCaptionsEnabled = true),
                feedbackMessage = if (isFa) {
                    "سناریو، زیرنویس کلمه‌ای و برچسب B-Roll روی زمان‌بندی دقیق تنظیم شد."
                } else {
                    "Script, kinetic cues, and B-Roll tags aligned to slide timeline."
                },
            )
        }
    }

    fun autoMatchSmartBRoll(isFa: Boolean) {
        draftState.update { state ->
            if (state.slides.isEmpty()) return@update state
            val assignments = SmartBRollPlanner.computeAutoBRollAssignments(
                items = state.slides,
                uriSelector = { it.uriString },
                existingPipSelector = { it.overlayPipUriString },
                captionSelector = { it.caption },
                projectTitle = state.projectTitle,
                isFa = isFa,
            )
            val thumbByUri = state.slides.associate { it.uriString to it.previewThumbnail }
            val updated = state.slides.mapIndexed { idx, slide ->
                val (pipUri, tag) = assignments[idx]
                slide.copy(
                    overlayPipUriString = pipUri,
                    overlayTag = tag,
                    overlayPreviewThumbnail = pipUri?.let { thumbByUri[it] ?: slide.overlayPreviewThumbnail },
                )
            }
            state.copy(
                slides = updated,
                feedbackMessage = if (isFa) {
                    "تصاویر کمکی B-Roll و لایه تصویر-در-تصویر خودکار متصل شدند."
                } else {
                    "Smart B-Roll tags and PiP overlays paired across slides."
                },
            )
        }
    }

    fun setSlideBRollOverlay(slideId: String, uri: Uri?) {
        if (uri == null) {
            draftState.update { state ->
                state.copy(
                    slides = state.slides.map { s ->
                        if (s.id == slideId) s.copy(overlayPipUriString = null, overlayPreviewThumbnail = null) else s
                    }
                )
            }
            return
        }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val uriStr = uri.toString()
                    AndroidImageDecoder.probeAndValidateImage(appContext, VideoImageItem(uriStr)).getOrThrow()
                    val bmp = AndroidImageDecoder.decodeBoundedBitmap(
                        context = appContext,
                        uriString = uriStr,
                        targetWidth = 240,
                        targetHeight = 240,
                    )
                    uriStr to bmp.asImageBitmap()
                }
            }
            loaded.onSuccess { (uriStr, thumb) ->
                draftState.update { state ->
                    state.copy(
                        slides = state.slides.map { s ->
                            if (s.id == slideId) {
                                s.copy(overlayPipUriString = uriStr, overlayPreviewThumbnail = thumb)
                            } else s
                        }
                    )
                }
            }.onFailure { err ->
                draftState.update { it.copy(feedbackMessage = err.message ?: "Unsupported B-Roll image.") }
            }
        }
    }

    fun importVideoClipScenes(uri: Uri, frameCount: Int = 4, alsoExtractAudio: Boolean = true) {
        viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                AndroidImageDecoder.extractVideoKeyframesToCache(appContext, uri, frameCount)
            }
            extracted.onSuccess { frameUris ->
                addSelectedImages(frameUris)
                if (alsoExtractAudio) {
                    loadSelectedAudio(uri)
                }
            }.onFailure { err ->
                draftState.update {
                    it.copy(feedbackMessage = err.message ?: "Unable to extract scenes from video clip.")
                }
            }
        }
    }

    fun addTimedCue(text: String, startMs: Long, endMs: Long) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            draftState.update { it.copy(feedbackMessage = "Subtitle cue text cannot be empty.") }
            return
        }
        val total = draftState.value.totalDurationMs.coerceAtLeast(1_000L)
        val safeStart = startMs.coerceIn(0L, total - 100L)
        val safeEnd = endMs.coerceIn(safeStart + 250L, total)
        val cue = TimedSubtitleCue(
            id = "cue-${UUID.randomUUID().toString().take(6)}",
            text = trimmed,
            startTimeMs = safeStart,
            endTimeMs = safeEnd,
        )
        draftState.update { it.copy(subtitleCues = it.subtitleCues + cue, feedbackMessage = null) }
    }

    fun removeTimedCue(id: String) {
        draftState.update { state ->
            state.copy(subtitleCues = state.subtitleCues.filterNot { it.id == id })
        }
    }

    fun updateSlideCaption(slideId: String, caption: String) {
        draftState.update { state ->
            state.copy(
                slides = state.slides.map { slide ->
                    if (slide.id == slideId) slide.copy(caption = caption) else slide
                }
            )
        }
    }

    fun addSelectedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<SelectedSlideDraft>()
            val rejected = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val uriStr = uri.toString()
                    val probeResult = AndroidImageDecoder.probeAndValidateImage(
                        context = appContext,
                        item = VideoImageItem(uriString = uriStr),
                    )
                    probeResult.onSuccess { meta ->
                        val bmp: Bitmap? = runCatching {
                            AndroidImageDecoder.decodeBoundedBitmap(
                                context = appContext,
                                uriString = uriStr,
                                targetWidth = 360,
                                targetHeight = 360,
                            )
                        }.getOrNull()
                        added += SelectedSlideDraft(
                            id = "slide-${UUID.randomUUID().toString().take(8)}",
                            uriString = uriStr,
                            mimeType = meta.mimeType,
                            width = meta.width,
                            height = meta.height,
                            previewThumbnail = bmp?.asImageBitmap(),
                        )
                    }.onFailure { err ->
                        rejected += (err.message ?: "Unsupported image")
                    }
                }
            }

            draftState.update { state ->
                val merged = (state.slides + added).take(VideoExportLimits.MAX_IMAGES)
                val note = when {
                    rejected.isNotEmpty() -> rejected.first()
                    state.slides.size + added.size > VideoExportLimits.MAX_IMAGES ->
                        "Limited to ${VideoExportLimits.MAX_IMAGES} images per MP4."
                    else -> null
                }
                state.copy(
                    slides = merged,
                    selectedSlideId = state.selectedSlideId ?: merged.firstOrNull()?.id,
                    feedbackMessage = note,
                )
            }
        }
    }

    fun moveSlide(index: Int, delta: Int) {
        draftState.update { state ->
            val target = index + delta
            if (index !in state.slides.indices || target !in state.slides.indices) return@update state
            val mutable = state.slides.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            state.copy(slides = mutable)
        }
    }

    fun removeSlide(slideId: String) {
        draftState.update { state ->
            val filtered = state.slides.filterNot { it.id == slideId }
            val nextSelected = if (state.selectedSlideId == slideId) filtered.firstOrNull()?.id else state.selectedSlideId
            val updated = state.copy(
                slides = filtered,
                selectedSlideId = nextSelected,
                isPreviewPlaying = if (filtered.isEmpty()) false else state.isPreviewPlaying,
            )
            val newTotal = updated.totalDurationMs
            updated.copy(previewTimeMs = state.previewTimeMs.coerceIn(0L, newTotal.coerceAtLeast(0L)))
        }
    }

    fun loadSelectedAudio(uri: Uri) {
        viewModelScope.launch {
            val audioAndBpm: Result<Pair<SelectedAudioDraft, Int>> = withContext(Dispatchers.IO) {
                runCatching {
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val uriStr = uri.toString()
                    val probe = StreamingAudioTranscoder.inspectAudioMetadata(appContext, uriStr).getOrThrow()
                    val name = resolveDisplayName(uri) ?: "Audio Track"
                    val defaultEnd = probe.durationMs.takeIf { it > 0L } ?: 30_000L
                    val detectedBpm = AudioBeatAnalyzer.estimateBpm(appContext, uriStr)
                    SelectedAudioDraft(
                        uriString = uriStr,
                        displayName = name,
                        mimeType = probe.mimeType,
                        sourceDurationMs = probe.durationMs.coerceAtLeast(1_000L),
                        sampleRateHz = probe.sampleRate,
                        channelCount = probe.channelCount,
                        trimStartMs = 0L,
                        trimEndMs = defaultEnd,
                    ) to detectedBpm
                }
            }

            audioAndBpm.onSuccess { (audio, detectedBpm) ->
                draftState.update { state ->
                    val nextDur = if (state.beatSyncEnabled) {
                        FrameRenderMath.computeBeatSnappedDurationMs(state.perImageDurationMs, detectedBpm)
                    } else {
                        state.perImageDurationMs
                    }
                    state.copy(
                        audioDraft = audio,
                        bpm = detectedBpm,
                        perImageDurationMs = nextDur,
                        feedbackMessage = null,
                    )
                }
            }.onFailure { err ->
                draftState.update {
                    it.copy(feedbackMessage = err.message ?: "Unsupported or unreadable audio file.")
                }
            }
        }
    }

    fun clearAudio() {
        draftState.update { it.copy(audioDraft = null) }
    }

    fun updateAudioVolume(volume: Float) {
        draftState.update { state ->
            val audio = state.audioDraft ?: return@update state
            state.copy(audioDraft = audio.copy(volume = volume.coerceIn(0f, VideoExportLimits.MAX_VOLUME)))
        }
    }

    fun updateAudioTrim(startMs: Long, endMs: Long) {
        draftState.update { state ->
            val audio = state.audioDraft ?: return@update state
            val maxDur = audio.sourceDurationMs.coerceAtLeast(1_000L)
            val safeStart = startMs.coerceIn(0L, (maxDur - 250L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn(safeStart + 250L, maxDur)
            state.copy(audioDraft = audio.copy(trimStartMs = safeStart, trimEndMs = safeEnd))
        }
    }

    fun updateAudioFades(fadeInMs: Long, fadeOutMs: Long) {
        draftState.update { state ->
            val audio = state.audioDraft ?: return@update state
            state.copy(
                audioDraft = audio.copy(
                    fadeInMs = fadeInMs.coerceIn(0L, VideoExportLimits.MAX_FADE_DURATION_MS),
                    fadeOutMs = fadeOutMs.coerceIn(0L, VideoExportLimits.MAX_FADE_DURATION_MS),
                )
            )
        }
    }

    fun toggleAudioLoop(loop: Boolean) {
        draftState.update { state ->
            val audio = state.audioDraft ?: return@update state
            state.copy(audioDraft = audio.copy(loopToMatchVideo = loop))
        }
    }

    fun setPreviewTimeMs(timeMs: Long) {
        draftState.update { state ->
            val maxDur = state.totalDurationMs.coerceAtLeast(0L)
            state.copy(previewTimeMs = timeMs.coerceIn(0L, maxDur))
        }
    }

    fun togglePreviewPlayback() {
        draftState.update { state ->
            if (state.slides.isEmpty()) return@update state
            val resetStart = if (!state.isPreviewPlaying && state.previewTimeMs >= state.totalDurationMs) {
                0L
            } else {
                state.previewTimeMs
            }
            state.copy(isPreviewPlaying = !state.isPreviewPlaying, previewTimeMs = resetStart)
        }
    }

    fun stopPreviewPlayback() {
        draftState.update { it.copy(isPreviewPlaying = false) }
    }

    fun startExport() {
        val current = draftState.value
        if (current.slides.isEmpty() || current.isSubmitting) return

        val audioSpec = current.audioDraft?.let { audio ->
            AudioTrackSpec(
                uriString = audio.uriString,
                displayName = audio.displayName,
                mimeType = audio.mimeType,
                trimStartMs = audio.trimStartMs,
                trimEndMs = audio.trimEndMs,
                volume = audio.volume,
                fadeInMs = audio.fadeInMs,
                fadeOutMs = audio.fadeOutMs,
                loopToMatchVideo = audio.loopToMatchVideo,
            )
        }

        val request = VideoCompositionRequest(
            jobId = "",
            title = current.projectTitle.ifBlank { "AFRINA Local Export" },
            images = current.slides.map {
                VideoImageItem(
                    uriString = it.uriString,
                    caption = it.caption,
                    overlayPipUriString = it.overlayPipUriString,
                    overlayTag = it.overlayTag,
                    durationMsOverride = it.durationMsOverride,
                    motionPreset = it.motionPreset,
                    scaleMode = it.scaleMode,
                    transitionToNextOverride = it.transitionToNextOverride,
                )
            },
            orientation = current.orientation,
            qualityProfile = current.qualityProfile,
            perImageDurationMs = current.perImageDurationMs,
            fps = current.fps,
            transitionType = current.transitionType,
            transitionDurationMs = current.transitionDurationMs,
            kenBurnsEnabled = current.kenBurnsEnabled,
            globalCaption = current.globalCaption,
            subtitleStyle = current.subtitleStyle,
            subtitleCues = current.subtitleCues,
            audioTrack = audioSpec,
            beatSyncEnabled = current.beatSyncEnabled,
            bpm = current.bpm,
            lookSettings = current.lookSettings,
        )

        viewModelScope.launch {
            draftState.update { it.copy(isSubmitting = true, feedbackMessage = null, isPreviewPlaying = false) }
            val result = repository.submitComposition(request)
            result.onSuccess {
                draftState.update { it.copy(isSubmitting = false, feedbackMessage = null) }
            }.onFailure { err ->
                draftState.update {
                    it.copy(
                        isSubmitting = false,
                        feedbackMessage = err.message ?: "Unable to start MP4 export.",
                    )
                }
            }
        }
    }

    fun cancelJob(jobId: String) {
        viewModelScope.launch {
            repository.cancelJob(jobId)
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            repository.deleteJob(jobId)
        }
    }

    fun copyJobMp4ToUri(job: VideoCompositionJob, targetUri: Uri) {
        val filePath = job.outputMetadata?.filePath ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(filePath)
                    require(src.exists() && src.length() > 0L) { "Exported MP4 file missing." }
                    appContext.contentResolver.openOutputStream(targetUri)?.use { out ->
                        src.inputStream().use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: error("Could not open destination URI for saving.")
                }
            }
            res.onSuccess {
                draftState.update { it.copy(feedbackMessage = "MP4 saved to selected location.") }
            }.onFailure { err ->
                draftState.update { it.copy(feedbackMessage = err.message ?: "Failed to save MP4.") }
            }
        }
    }

    fun dismissFeedback() {
        draftState.update { it.copy(feedbackMessage = null) }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
