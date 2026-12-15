package com.example.afrina.feature.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.StatusPill

@Composable
fun ViraPhotoShowcaseSection(
    onNavigateVideoStudio: () -> Unit,
    onNavigateImageStudio: () -> Unit,
    onOpenExternalApiHub: () -> Unit,
    onOpenGuideForTopic: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .testTag("vira_photo_showcase_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "معرفی تصویری قابلیت‌های استودیو ویرا",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            StatusPill(
                label = "عکس‌محور",
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // 1. Video Studio Card (Photo Showcase)
        ShowcaseFeatureCard(
            drawableResId = R.drawable.img_showcase_video_studio_1797307404675,
            tag = "showcase_card_video",
            titleFa = "موتور تخصصی ساخت ویدیو (MediaCodec)",
            descriptionFa = "ترکیب عکس‌ها و موسیقی به MP4 با ترنزیشن‌های نرم، هماهنگی ریتم، پریست‌های رنگی سینمایی و خروجی سبک ۵۴۰p/۷۲۰p بهینه برای نوت ۸ و موبایل‌های قدیمی.",
            actionLabel = "ورود به استودیو ویدیو",
            onAction = onNavigateVideoStudio,
            onGuide = { onOpenGuideForTopic("video") },
        )

        // 2. Real AI Image Studio Card (Photo Showcase)
        ShowcaseFeatureCard(
            drawableResId = R.drawable.img_showcase_ai_art_1797307404562,
            tag = "showcase_card_image",
            titleFa = "استودیوی هوش مصنوعی جمینای (Firebase AI)",
            descriptionFa = "تولید تصاویر خلاقانه با هوش مصنوعی و سقف بودجه ۰ دلاری تضمینی؛ خروجی‌ها را می‌توانید مستقیم به عنوان اسلاید وارد پروژه ویدیو کنید.",
            actionLabel = "ورود به استودیو تصویر",
            onAction = onNavigateImageStudio,
            onGuide = { onOpenGuideForTopic("image") },
        )

        // 3. External API Bridge & Automation (Photo Showcase)
        ShowcaseFeatureCard(
            drawableResId = R.drawable.img_showcase_automation_1797307403164,
            tag = "showcase_card_api",
            titleFa = "درگاه اتصال برنامه‌ها (External API Bridge)",
            descriptionFa = "قابلیت اتصال برنامه‌های دیگر شما یا همکارانتان با کلید اختصاصی امن vira_live_... و ارسال اتوماتیک درخواست‌های ساخت ویدیو و فرمان به ویرا.",
            actionLabel = "مدیریت درگاه API",
            onAction = onOpenExternalApiHub,
            onGuide = { onOpenGuideForTopic("api") },
        )
    }
}

@Composable
private fun ShowcaseFeatureCard(
    drawableResId: Int,
    tag: String,
    titleFa: String,
    descriptionFa: String,
    actionLabel: String,
    onAction: () -> Unit,
    onGuide: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            ) {
                Image(
                    painter = painterResource(id = drawableResId),
                    contentDescription = titleFa,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            ) {
                Text(
                    text = titleFa,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = descriptionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onAction,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Text(actionLabel)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onGuide,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "راهنمای گام‌به‌گام",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("راهنما")
                    }
                }
            }
        }
    }
}
