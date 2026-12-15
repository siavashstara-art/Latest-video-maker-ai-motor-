package com.example.afrina.feature.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.MonoChip
import com.example.afrina.core.designsystem.SectionHeader
import com.example.afrina.core.video.KenBurnsMotionPreset
import com.example.afrina.core.video.SlideScaleMode
import com.example.afrina.core.video.VideoColorGradePreset
import com.example.afrina.core.video.VideoExportLimits
import com.example.afrina.core.video.VideoLookSettings
import com.example.afrina.core.video.VideoTransitionType
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoColorLookCard(
    lookSettings: VideoLookSettings,
    isFa: Boolean,
    onColorGradePresetChange: (VideoColorGradePreset) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onVignetteChange: (Float) -> Unit,
    onWatermarkTextChange: (String) -> Unit,
) {
    AfrinaSurfaceCard(highlightColor = AfrinaPalette.ChampagneGold) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeader(
                title = if (isFa) "تنظیم رنگ، وینیت و برندینگ (WYSIWYG)" else "Color Grade, Vignette & Watermark",
                icon = Icons.Outlined.ColorLens,
            )
            MonoChip(text = if (isFa) lookSettings.preset.displayNameFa else lookSettings.preset.displayNameEn)
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = if (isFa) "پریست رنگ سینمایی" else "Color Preset",
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VideoColorGradePreset.entries.forEach { preset ->
                FilterChip(
                    selected = lookSettings.preset == preset,
                    onClick = { onColorGradePresetChange(preset) },
                    label = { Text(if (isFa) preset.displayNameFa else preset.displayNameEn) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("color_preset_${preset.name.lowercase()}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = if (isFa) {
                "کنتراست: ${(lookSettings.contrast * 100).roundToInt()}%"
            } else {
                "Contrast: ${(lookSettings.contrast * 100).roundToInt()}%"
            },
            style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = lookSettings.contrast,
            onValueChange = onContrastChange,
            valueRange = 0.80f..1.35f,
            modifier = Modifier.testTag("look_contrast_slider"),
        )

        Text(
            text = if (isFa) {
                "اشباع رنگ: ${(lookSettings.saturation * 100).roundToInt()}%"
            } else {
                "Saturation: ${(lookSettings.saturation * 100).roundToInt()}%"
            },
            style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = lookSettings.saturation,
            onValueChange = onSaturationChange,
            valueRange = 0.0f..1.50f,
            modifier = Modifier.testTag("look_saturation_slider"),
        )

        Text(
            text = if (isFa) {
                "وینیت لبه‌ها: ${(lookSettings.vignetteIntensity * 100).roundToInt()}%"
            } else {
                "Edge Vignette: ${(lookSettings.vignetteIntensity * 100).roundToInt()}%"
            },
            style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = lookSettings.vignetteIntensity,
            onValueChange = onVignetteChange,
            valueRange = 0.0f..0.75f,
            modifier = Modifier.testTag("look_vignette_slider"),
        )

        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = lookSettings.watermarkText,
            onValueChange = onWatermarkTextChange,
            singleLine = true,
            label = {
                Text(if (isFa) "واترمارک متنی گوشه تصویر (اختیاری)" else "Corner Watermark Text (optional)")
            },
            placeholder = {
                Text(if (isFa) "مثلاً @AfrinaStudio" else "e.g. @YourBrand")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("watermark_text_input"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlideProInspectorPanel(
    slideIndex: Int,
    slide: SelectedSlideDraft,
    globalDurationMs: Long,
    hasNextSlide: Boolean,
    isFa: Boolean,
    onDurationOverrideChange: (Long?) -> Unit,
    onMotionPresetChange: (KenBurnsMotionPreset) -> Unit,
    onScaleModeChange: (SlideScaleMode) -> Unit,
    onTransitionOverrideChange: (VideoTransitionType?) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, AfrinaPalette.ChampagneGold.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeDur = slide.durationMsOverride ?: globalDurationMs
                Text(
                    text = if (isFa) {
                        "زمان اسلاید #${slideIndex + 1}: ${formatSeconds(activeDur)}" +
                            if (slide.durationMsOverride == null) " (پیش‌فرض)" else " (سفارشی)"
                    } else {
                        "Slide #${slideIndex + 1} Duration: ${formatSeconds(activeDur)}" +
                            if (slide.durationMsOverride == null) " (Global)" else " (Custom)"
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
                if (slide.durationMsOverride != null) {
                    TextButton(
                        onClick = { onDurationOverrideChange(null) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFa) "بازنشانی" else "Reset")
                    }
                }
            }

            Slider(
                value = (slide.durationMsOverride ?: globalDurationMs).toFloat(),
                onValueChange = { onDurationOverrideChange(it.roundToInt().toLong()) },
                valueRange = VideoExportLimits.MIN_IMAGE_DURATION_MS.toFloat()..VideoExportLimits.MAX_IMAGE_DURATION_MS.toFloat(),
                modifier = Modifier.testTag("slide_custom_duration_slider"),
            )

            Text(
                text = if (isFa) "حالت کادربندی تصویر" else "Frame Scaling Mode",
                style = MaterialTheme.typography.labelSmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SlideScaleMode.entries.forEach { mode ->
                    FilterChip(
                        selected = slide.scaleMode == mode,
                        onClick = { onScaleModeChange(mode) },
                        label = { Text(if (isFa) mode.labelFa else mode.labelEn) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
            }

            Text(
                text = if (isFa) "مسیر حرکت دوربین (Ken Burns)" else "Camera Motion Preset",
                style = MaterialTheme.typography.labelSmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                KenBurnsMotionPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = slide.motionPreset == preset,
                        onClick = { onMotionPresetChange(preset) },
                        label = { Text(if (isFa) preset.labelFa else preset.labelEn) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }
            }

            if (hasNextSlide) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Text(
                    text = if (isFa) "گذار به اسلاید بعدی" else "Transition to Next Slide",
                    style = MaterialTheme.typography.labelSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = slide.transitionToNextOverride == null,
                        onClick = { onTransitionOverrideChange(null) },
                        label = { Text(if (isFa) "سراسری" else "Global") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                    VideoTransitionType.entries.forEach { tType ->
                        FilterChip(
                            selected = slide.transitionToNextOverride == tType,
                            onClick = { onTransitionOverrideChange(tType) },
                            label = { Text(if (isFa) tType.labelFa else tType.labelEn) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SrtImportExportDialog(
    initialSrtText: String,
    isFa: Boolean,
    onDismiss: () -> Unit,
    onImportSrt: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var srtDraft by remember(initialSrtText) { mutableStateOf(initialSrtText) }
    var copiedBanner by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Subtitles, contentDescription = null) },
        title = {
            Text(if (isFa) "مدیریت فایل زیرنویس SRT" else "SRT Subtitles Import / Export")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isFa) {
                        "متن استاندارد SRT را برای بارگذاری مستقیم زمان‌بندی زیرنویس وارد کنید یا خروجی زیرنویس‌های فعلی را کپی نمایید."
                    } else {
                        "Paste standard SubRip (.srt) text to import timed captions, or copy the exported SRT timeline below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = srtDraft,
                    onValueChange = {
                        srtDraft = it
                        copiedBanner = false
                    },
                    minLines = 6,
                    maxLines = 10,
                    label = { Text("SRT") },
                    placeholder = {
                        Text(
                            "1\n00:00:00,000 --> 00:00:02,500\n" +
                                if (isFa) "سلام آفرینا" else "Hello AFRINA"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("srt_text_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(srtDraft))
                            copiedBanner = true
                        },
                        enabled = srtDraft.isNotBlank(),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (copiedBanner) {
                                if (isFa) "کپی شد" else "Copied"
                            } else {
                                if (isFa) "کپی SRT" else "Copy SRT"
                            }
                        )
                    }
                    TextButton(
                        onClick = {
                            srtDraft = if (isFa) {
                                "1\n00:00:00,000 --> 00:00:02,200\nشروع داستان با آفرینا\n\n2\n00:00:02,400 --> 00:00:05,000\nرندر آفلاین روی دستگاه"
                            } else {
                                "1\n00:00:00,000 --> 00:00:02,200\nStory opens with AFRINA\n\n2\n00:00:02,400 --> 00:00:05,000\nRendered offline on device"
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(if (isFa) "نمونه SRT" else "Sample")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onImportSrt(srtDraft)
                    onDismiss()
                },
                enabled = srtDraft.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("srt_import_confirm_button"),
            ) {
                Text(if (isFa) "اعمال SRT" else "Import SRT")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(if (isFa) "بستن" else "Close")
            }
        },
    )
}
