package com.example

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.example.afrina.core.designsystem.AfrinaTheme
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.ThemePreference
import com.example.afrina.core.video.FrameRenderMath
import com.example.afrina.core.video.KenBurnsMotionPreset
import com.example.afrina.core.video.SlideScaleMode
import com.example.afrina.core.video.SubtitleCodec
import com.example.afrina.core.video.SubtitlePosition
import com.example.afrina.core.video.SubtitleStyle
import com.example.afrina.core.video.SubtitleTextAlignment
import com.example.afrina.core.video.TimedSubtitleCue
import com.example.afrina.core.video.VideoColorGradePreset
import com.example.afrina.core.video.VideoColorMath
import com.example.afrina.core.video.VideoFrameCanvasRenderer
import com.example.afrina.core.video.VideoLookSettings
import com.example.afrina.core.video.VideoOrientation
import com.example.afrina.core.video.VideoQualityProfile
import com.example.afrina.core.video.VideoTransitionType
import com.example.afrina.feature.video.SelectedSlideDraft
import com.example.afrina.feature.video.VideoStudioScreen
import com.example.afrina.feature.video.VideoStudioUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoProEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `variable slide timeline supports per-slide durations and transition overrides`() {
        val windows = FrameRenderMath.buildSlideTimeline(
            slideDurationsMs = listOf(2_000L, 4_500L, 3_000L),
            requestedTransitionMs = 500L,
            defaultTransitionType = VideoTransitionType.CROSS_FADE,
            transitionOverrides = listOf(VideoTransitionType.WIPE_REVEAL, VideoTransitionType.CUT, null),
        )
        assertEquals(3, windows.size)
        assertEquals(9_500L, FrameRenderMath.computeTotalDurationMs(windows))

        // Slide 0 -> 1 has WIPE_REVEAL for 500ms at [1500..2000)
        val wipeSample = FrameRenderMath.sampleTimelineFrameState(1_750L, windows)
        assertEquals(0, wipeSample.slideIndex)
        assertEquals(1, wipeSample.nextSlideIndex)
        assertEquals(VideoTransitionType.WIPE_REVEAL, wipeSample.activeTransitionType)
        assertEquals(0.5f, wipeSample.transitionProgress, 0.02f)

        // Slide 1 -> 2 has CUT override so transition is suppressed even near boundary
        val cutSample = FrameRenderMath.sampleTimelineFrameState(6_400L, windows)
        assertEquals(1, cutSample.slideIndex)
        assertNull(cutSample.nextSlideIndex)
        assertEquals(0L, windows[1].transitionToNextMs)

        // Slide 2 starts cleanly at 6500ms
        val thirdSlideSample = FrameRenderMath.sampleTimelineFrameState(7_000L, windows)
        assertEquals(2, thirdSlideSample.slideIndex)
        assertEquals(6_500L, thirdSlideSample.slideStartMs)
        assertEquals(3_000L, thirdSlideSample.slideDurationMs)
    }

    @Test
    fun `ken burns presets and fill crop scale mode behave predictably`() {
        val staticStart = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = 1000,
            srcHeight = 1000,
            dstWidth = 720,
            dstHeight = 1280,
            slideIndex = 0,
            slideProgress = 0f,
            kenBurnsEnabled = true,
            motionPreset = KenBurnsMotionPreset.STATIC,
            scaleMode = SlideScaleMode.FILL_CROP,
        )
        val staticEnd = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = 1000,
            srcHeight = 1000,
            dstWidth = 720,
            dstHeight = 1280,
            slideIndex = 0,
            slideProgress = 1f,
            kenBurnsEnabled = true,
            motionPreset = KenBurnsMotionPreset.STATIC,
            scaleMode = SlideScaleMode.FILL_CROP,
        )
        assertEquals(staticStart.width, staticEnd.width, 0.01f)
        assertTrue("FILL_CROP must cover full 1280 height", staticStart.height >= 1279.9f)

        val zoomOutStart = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 720,
            dstHeight = 1280,
            slideIndex = 0,
            slideProgress = 0f,
            kenBurnsEnabled = true,
            motionPreset = KenBurnsMotionPreset.ZOOM_OUT,
            scaleMode = SlideScaleMode.SMART_FIT,
        )
        val zoomOutEnd = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 720,
            dstHeight = 1280,
            slideIndex = 0,
            slideProgress = 1f,
            kenBurnsEnabled = true,
            motionPreset = KenBurnsMotionPreset.ZOOM_OUT,
            scaleMode = SlideScaleMode.SMART_FIT,
        )
        assertTrue("ZOOM_OUT should shrink rectangle over slide duration", zoomOutStart.width > zoomOutEnd.width)
    }

    @Test
    fun `color grading matrix and bitrate scaling compute valid values`() {
        val noirMatrix = VideoColorMath.buildColorMatrixValues(
            VideoLookSettings(
                preset = VideoColorGradePreset.NOIR_MONO,
                contrast = VideoColorGradePreset.NOIR_MONO.defaultContrast,
                saturation = VideoColorGradePreset.NOIR_MONO.defaultSaturation,
                warmth = VideoColorGradePreset.NOIR_MONO.defaultWarmth,
            )
        )
        assertEquals(20, noirMatrix.size)
        // With 0 saturation and 0 warmth, R, G, B rows carry identical luminance weights
        assertEquals(noirMatrix[0], noirMatrix[5], 0.001f)
        assertEquals(noirMatrix[1], noirMatrix[6], 0.001f)
        assertEquals(noirMatrix[2], noirMatrix[7], 0.001f)

        val draft540 = VideoColorMath.computeEffectiveBitrate(
            VideoOrientation.PORTRAIT_540P,
            VideoQualityProfile.FAST_DRAFT,
        )
        val master1080 = VideoColorMath.computeEffectiveBitrate(
            VideoOrientation.PORTRAIT_1080P,
            VideoQualityProfile.STUDIO_MASTER,
        )
        assertTrue("1080p Studio Master bitrate should exceed 540p Fast Draft", master1080 > draft540 * 3)
    }

    @Test
    fun `srt parser and exporter handle bilingual cues and malformed blocks`() {
        val sampleSrt = """
            1
            00:00:00,250 --> 00:00:02,500
            سلام آفرینا

            broken block without timestamps

            2
            00:00:03.000 --> 00:00:05.750
            English Line 1
            Line 2
        """.trimIndent()

        val parsed = SubtitleCodec.parseSrt(sampleSrt, maxTotalDurationMs = 10_000L)
        assertEquals(2, parsed.size)
        assertEquals(250L, parsed[0].startTimeMs)
        assertEquals(2_500L, parsed[0].endTimeMs)
        assertEquals("سلام آفرینا", parsed[0].text)
        assertEquals(3_000L, parsed[1].startTimeMs)
        assertEquals("English Line 1\nLine 2", parsed[1].text)

        val exported = SubtitleCodec.exportSrt(parsed)
        val reParsed = SubtitleCodec.parseSrt(exported)
        assertEquals(2, reParsed.size)
        assertEquals(parsed[0].text, reParsed[0].text)
        assertEquals(parsed[1].startTimeMs, reParsed[1].startTimeMs)
    }

    @Test
    fun `canvas renderer applies color look vignette watermark and stacked captions`() {
        val renderer = VideoFrameCanvasRenderer(targetWidth = 360, targetHeight = 640, context = null)
        val slide1 = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFDD6633.toInt()) }
        val slide2 = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3388BB.toInt()) }
        try {
            val windows = FrameRenderMath.buildSlideTimeline(
                slideDurationsMs = listOf(3_000L, 3_000L),
                requestedTransitionMs = 500L,
                defaultTransitionType = VideoTransitionType.ZOOM_DISSOLVE,
            )
            val sample = FrameRenderMath.sampleTimelineFrameState(2_750L, windows)
            val cues = listOf(
                TimedSubtitleCue("c1", "خط اول زیرنویس", 0L, 4_000L),
                TimedSubtitleCue("c2", "Second simultaneous cue", 0L, 4_000L),
            )
            val captions = FrameRenderMath.resolveCaptionsForTimestamp(
                timeMs = 2_750L,
                slideCaption = "",
                globalCaption = "",
                subtitleCues = cues,
                defaultStyle = SubtitleStyle(position = SubtitlePosition.BOTTOM, alignment = SubtitleTextAlignment.AUTO_BIDI),
            )
            assertEquals(2, captions.size)

            renderer.drawFrame(
                currentBitmap = slide1,
                nextBitmap = slide2,
                sampleState = sample,
                transitionType = VideoTransitionType.ZOOM_DISSOLVE,
                kenBurnsEnabled = true,
                captions = captions,
                lookSettings = VideoLookSettings(
                    preset = VideoColorGradePreset.NATURAL,
                    vignetteIntensity = 0f,
                ),
            )
            val cornerWithoutVignette = renderer.frameBitmap.getPixel(4, 4)

            renderer.drawFrame(
                currentBitmap = slide1,
                nextBitmap = slide2,
                sampleState = sample,
                transitionType = VideoTransitionType.ZOOM_DISSOLVE,
                kenBurnsEnabled = true,
                captions = captions,
                lookSettings = VideoLookSettings(
                    preset = VideoColorGradePreset.NOIR_MONO,
                    contrast = 1.2f,
                    saturation = 0f,
                    vignetteIntensity = 0.7f,
                    watermarkText = "@Afrina",
                ),
            )
            val cornerWithVignette = renderer.frameBitmap.getPixel(4, 4)
            assertNotEquals(cornerWithoutVignette, cornerWithVignette)
        } finally {
            slide1.recycle()
            slide2.recycle()
            renderer.release()
        }
    }

    @Test
    fun `video studio screen exposes pro controls including video clip import color look and srt button`() {
        val sampleState = VideoStudioUiState(
            slides = listOf(
                SelectedSlideDraft(
                    id = "s1",
                    uriString = "content://img/1",
                    mimeType = "image/jpeg",
                    width = 1080,
                    height = 1920,
                    caption = "اسلاید آزمایشی",
                )
            ),
            selectedSlideId = "s1",
        )
        composeRule.setContent {
            AfrinaTheme(language = AppLanguage.PERSIAN, themePreference = ThemePreference.DARK) {
                VideoStudioScreen(
                    uiState = sampleState,
                    onTitleChange = {},
                    onAddImages = {},
                    onMoveSlide = { _, _ -> },
                    onRemoveSlide = {},
                    onSlideCaptionChange = { _, _ -> },
                    onOrientationChange = {},
                    onPerImageDurationChange = {},
                    onTransitionChange = {},
                    onKenBurnsChange = {},
                    onGlobalCaptionChange = {},
                    onSubtitlePositionChange = {},
                    onSubtitleAlignmentChange = {},
                    onSubtitleFontSizeChange = {},
                    onSubtitleBoldChange = {},
                    onAddTimedCue = { _, _, _ -> },
                    onRemoveTimedCue = {},
                    onAudioSelected = {},
                    onClearAudio = {},
                    onAudioVolumeChange = {},
                    onAudioTrimChange = { _, _ -> },
                    onAudioFadesChange = { _, _ -> },
                    onAudioLoopChange = {},
                    onSeekPreviewMs = {},
                    onTogglePreviewPlay = {},
                    onStopPreviewPlay = {},
                    onExportClick = {},
                    onCancelJob = {},
                    onDeleteJob = {},
                    onSaveJobToUri = { _, _ -> },
                    onDismissFeedback = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_video_clip_button").assertIsDisplayed()

        composeRule.onNodeWithTag("video_studio_list")
            .performScrollToNode(hasTestTag("toggle_safe_zone_chip"))
        composeRule.onNodeWithTag("toggle_safe_zone_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("video_studio_list")
            .performScrollToNode(hasTestTag("watermark_text_input"))
        composeRule.onNodeWithTag("watermark_text_input").assertIsDisplayed()

        composeRule.onNodeWithTag("video_studio_list")
            .performScrollToNode(hasTestTag("srt_dialog_button"))
        composeRule.onNodeWithTag("srt_dialog_button").assertIsDisplayed()
    }
}
