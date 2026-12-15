package com.example.afrina.core.video

/**
 * Explicitly distinguishes real on-device rendering from future cloud AI video or simulated output.
 * Local image-to-MP4 composition MUST always use [LOCAL_COMPOSITION].
 */
enum class VideoExecutionMode {
    LOCAL_COMPOSITION,
    CLOUD_GENERATIVE_VIDEO,
    SIMULATED,
}

enum class VideoOrientation(
    val width: Int,
    val height: Int,
    val labelEn: String,
    val labelFa: String,
) {
    PORTRAIT_720P(720, 1280, "9:16 Portrait (720p)", "عمودی ۹:۱۶ (720p)"),
    LANDSCAPE_720P(1280, 720, "16:9 Landscape (720p)", "افقی ۱۶:۹ (720p)"),
    SQUARE_720P(720, 720, "1:1 Square (720p)", "مربع ۱:۱ (720p)"),
    PORTRAIT_540P(544, 960, "9:16 Fast Draft (540p)", "عمودی سریع (540p)"),
    LANDSCAPE_540P(960, 544, "16:9 Fast Draft (540p)", "افقی سریع (540p)"),
    PORTRAIT_1080P(1080, 1920, "9:16 Full HD (1080p)", "عمودی Full HD (1080p)"),
    LANDSCAPE_1080P(1920, 1080, "16:9 Full HD (1080p)", "افقی Full HD (1080p)"),
}

enum class VideoQualityProfile(
    val baseBitrate720p: Int,
    val labelEn: String,
    val labelFa: String,
) {
    FAST_DRAFT(2_200_000, "Fast Draft", "سریع و سبک (Note 8)"),
    STANDARD_HQ(3_800_000, "Standard HQ", "کیفیت استاندارد"),
    STUDIO_MASTER(6_500_000, "Studio Master", "مستر استودیو"),
}

enum class VideoTransitionType(
    val labelEn: String,
    val labelFa: String,
) {
    CROSS_FADE("Cross Fade", "محو متقاطع"),
    SLIDE_LEFT("Slide Left", "اسلاید افقی"),
    SLIDE_UP("Slide Up", "اسلاید عمودی"),
    ZOOM_DISSOLVE("Zoom Dissolve", "دیزالو زوم"),
    WIPE_REVEAL("Wipe Reveal", "پرده سینمایی"),
    CUT("Hard Cut", "کات مستقیم"),
}

enum class KenBurnsMotionPreset(
    val labelEn: String,
    val labelFa: String,
) {
    AUTO("Auto Motion", "خودکار"),
    ZOOM_IN("Zoom In", "زوم به داخل"),
    ZOOM_OUT("Zoom Out", "زوم به بیرون"),
    PAN_LEFT("Pan Left", "حرکت به چپ"),
    PAN_RIGHT("Pan Right", "حرکت به راست"),
    STATIC("Still Frame", "ثابت بدون حرکت"),
}

enum class SlideScaleMode(
    val labelEn: String,
    val labelFa: String,
) {
    SMART_FIT("Smart Fit", "تطبیق هوشمند"),
    FILL_CROP("Fill Frame", "پر کردن کادر"),
    FIT_WITH_BACKDROP("Full Image + Backdrop", "کادر کامل با پس‌زمینه"),
}

enum class SubtitlePosition {
    BOTTOM,
    CENTER,
    TOP,
}

enum class SubtitleTextAlignment {
    AUTO_BIDI,
    RTL,
    LTR,
    CENTER,
}

enum class VideoJobStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

enum class AudioMuxStatus {
    NO_AUDIO_REQUESTED,
    AUDIO_MUXED_AAC,
    FAILED,
}

data class SubtitleStyle(
    val textColorArgb: Int = 0xFFF4EFE6.toInt(),
    val backgroundColorArgb: Int = 0xB81A1613.toInt(),
    val fontSizeSp: Float = 26f,
    val bold: Boolean = true,
    val position: SubtitlePosition = SubtitlePosition.BOTTOM,
    val alignment: SubtitleTextAlignment = SubtitleTextAlignment.AUTO_BIDI,
    val roundedPill: Boolean = true,
    val outlineEnabled: Boolean = true,
    val kineticCaptionsEnabled: Boolean = false,
    val kineticHighlightColorArgb: Int = 0xFFD6B58A.toInt(),
)

data class TimedSubtitleCue(
    val id: String,
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val style: SubtitleStyle? = null,
)

data class AudioTrackSpec(
    val uriString: String,
    val displayName: String,
    val mimeType: String? = null,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val volume: Float = 1.0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val loopToMatchVideo: Boolean = true,
)

data class VideoImageItem(
    val uriString: String,
    val caption: String = "",
    val overlayPipUriString: String? = null,
    val overlayTag: String? = null,
    val durationMsOverride: Long? = null,
    val motionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
    val scaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
    val transitionToNextOverride: VideoTransitionType? = null,
)

data class VideoTrimSpec(
    val clipId: String,
    val sourceUriString: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val cutActive: Boolean = true,
    val volume: Float = 1.0f,
)

data class SlideTimelineWindow(
    val slideIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val transitionToNextMs: Long,
    val transitionType: VideoTransitionType,
)

data class VideoCompositionRequest(
    val jobId: String,
    val title: String = "AFRINA Local Export",
    val images: List<VideoImageItem>,
    val videoClips: List<VideoTrimSpec> = emptyList(),
    val orientation: VideoOrientation = VideoOrientation.PORTRAIT_720P,
    val qualityProfile: VideoQualityProfile = VideoQualityProfile.STANDARD_HQ,
    val perImageDurationMs: Long = 3_000L,
    val fps: Int = 24,
    val transitionType: VideoTransitionType = VideoTransitionType.CROSS_FADE,
    val transitionDurationMs: Long = 500L,
    val kenBurnsEnabled: Boolean = true,
    val globalCaption: String = "",
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val subtitleCues: List<TimedSubtitleCue> = emptyList(),
    val audioTrack: AudioTrackSpec? = null,
    val beatSyncEnabled: Boolean = false,
    val bpm: Int = 120,
    val lookSettings: VideoLookSettings = VideoLookSettings(),
)

data class ValidatedImageMetadata(
    val uriString: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val caption: String,
    val overlayPipUriString: String? = null,
    val overlayTag: String? = null,
    val durationMsOverride: Long? = null,
    val motionPreset: KenBurnsMotionPreset = KenBurnsMotionPreset.AUTO,
    val scaleMode: SlideScaleMode = SlideScaleMode.SMART_FIT,
    val transitionToNextOverride: VideoTransitionType? = null,
)

data class ValidatedAudioMetadata(
    val uriString: String,
    val mimeType: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val volume: Float,
    val fadeInMs: Long,
    val fadeOutMs: Long,
    val loopToMatchVideo: Boolean,
)

data class ValidatedVideoPlan(
    val request: VideoCompositionRequest,
    val images: List<ValidatedImageMetadata>,
    val audio: ValidatedAudioMetadata?,
    val effectiveTransitionMs: Long,
    val totalFrames: Int,
    val totalDurationMs: Long,
    val slideWindows: List<SlideTimelineWindow> = emptyList(),
    val effectiveBitrate: Int = VideoExportLimits.VIDEO_BITRATE_720P,
)

data class VideoOutputMetadata(
    val outputUriString: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean,
    val videoMimeType: String,
    val audioMimeType: String?,
    val audioStatus: AudioMuxStatus,
    val verifiedAtEpochMs: Long,
    val bitrateKbps: Int? = null,
    val fps: Int? = null,
)

data class VideoCompositionJob(
    val jobId: String,
    val title: String,
    val status: VideoJobStatus,
    val progress: Float,
    val stageLabelEn: String,
    val stageLabelFa: String,
    val executionMode: VideoExecutionMode = VideoExecutionMode.LOCAL_COMPOSITION,
    val engineLabel: String = "Android MediaCodec H.264 + AAC + MediaMuxer (Local)",
    val orientation: VideoOrientation,
    val imageCount: Int,
    val audioAttached: Boolean,
    val audioStatus: AudioMuxStatus,
    val outputMetadata: VideoOutputMetadata? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

data class VideoChapterSegment(
    val chapterId: String,
    val chapterTitle: String,
    val segmentIndex: Int,
    val startTimeMs: Long,
    val durationMs: Long,
    val prompt: String,
    val referenceImageUriString: String? = null,
    val isCompleted: Boolean = false,
    val outputFilePath: String? = null,
)

data class LongFormProductionPlan(
    val projectId: String,
    val projectTitle: String,
    val totalDurationSeconds: Int,
    val orientation: VideoOrientation,
    val chapters: List<VideoChapterSegment>,
    val currentCheckpointIndex: Int = 0,
)
