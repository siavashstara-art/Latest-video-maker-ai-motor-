package com.example.afrina.feature.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.video.VideoColorMath

/**
 * Interactive multi-track timeline strip showing:
 * 1. Proportional video slide blocks (tap to jump playhead & select slide)
 * 2. Timed subtitle cue spans aligned on the timeline
 * 3. Active audio trim/envelope track bar
 * 4. Real-time playhead needle
 */
@Composable
fun MultiTrackTimelineStrip(
    uiState: VideoStudioUiState,
    isFa: Boolean,
    onSelectSlide: (String) -> Unit,
    onSeekMs: (Long) -> Unit,
) {
    val windows = uiState.slideWindows
    val totalMs = uiState.totalDurationMs.coerceAtLeast(1L)
    if (windows.isEmpty()) return

    val playheadFraction = (uiState.previewTimeMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF14110F))
            .padding(8.dp)
            .testTag("multi_track_timeline"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isFa) "تایم‌لاین چندلایه (برای پرش لمس کنید)" else "Multi-Track Timeline (tap clip to jump)",
                style = MaterialTheme.typography.labelSmall,
                color = AfrinaPalette.WarmTaupe,
            )
            Text(
                text = "${uiState.fps}fps • ${uiState.orientation.width}×${uiState.orientation.height}",
                style = MaterialTheme.typography.labelSmall,
                color = AfrinaPalette.ChampagneGold,
            )
        }

        // Track 1: Video Slides proportional to duration
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
        ) {
            val totalWidthDp = maxWidth
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                windows.forEach { win ->
                    val slide = uiState.slides.getOrNull(win.slideIndex) ?: return@forEach
                    val weight = (win.durationMs.toFloat() / totalMs.toFloat()).coerceAtLeast(0.05f)
                    val isSelected = slide.id == uiState.selectedSlideId
                    val isCurrentPlayhead = uiState.previewTimeMs in win.startMs until win.endMs

                    Surface(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                onSelectSlide(slide.id)
                                onSeekMs(win.startMs)
                            },
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFF28211C),
                        border = BorderStroke(
                            width = if (isSelected || isCurrentPlayhead) 1.5.dp else 0.5.dp,
                            color = when {
                                isSelected -> AfrinaPalette.ChampagneGold
                                isCurrentPlayhead -> AfrinaPalette.TerracottaCopper
                                else -> AfrinaPalette.WarmTaupe.copy(alpha = 0.4f)
                            },
                        ),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (slide.previewThumbnail != null) {
                                Image(
                                    bitmap = slide.previewThumbnail,
                                    contentDescription = "Timeline slide ${win.slideIndex + 1}",
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.55f,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#${win.slideIndex + 1}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = VideoColorMath.formatTimecode(win.durationMs),
                                    color = Color(0xFFEAE2D6),
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    }
                }
            }

            // Playhead needle across video track
            Box(
                modifier = Modifier
                    .offset(x = totalWidthDp * playheadFraction)
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(AfrinaPalette.ChampagneGold),
            )
        }

        // Track 2: Timed Subtitles track
        if (uiState.subtitleCues.isNotEmpty()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1E1916)),
            ) {
                val trackW = maxWidth
                uiState.subtitleCues.forEach { cue ->
                    val startFrac = (cue.startTimeMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val durFrac = ((cue.endTimeMs - cue.startTimeMs).toFloat() / totalMs.toFloat()).coerceIn(0.02f, 1f - startFrac)
                    Box(
                        modifier = Modifier
                            .offset(x = trackW * startFrac)
                            .width((trackW * durFrac).coerceAtLeast(4.dp))
                            .fillMaxHeight()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(AfrinaPalette.ChampagneGold.copy(alpha = 0.72f))
                            .clickable { onSeekMs(cue.startTimeMs) },
                    )
                }
            }
        }

        // Track 3: Audio Track indicator
        if (uiState.audioDraft != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(AfrinaPalette.SageHealthy.copy(alpha = 0.22f))
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "♪ ${uiState.audioDraft.displayName}",
                    color = AfrinaPalette.SageHealthy,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (uiState.audioDraft.loopToMatchVideo) "LOOP" else "ONCE",
                    color = AfrinaPalette.SageHealthy,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
