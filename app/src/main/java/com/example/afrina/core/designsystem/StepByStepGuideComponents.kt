package com.example.afrina.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class WorkflowGuideTopic(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val icon: ImageVector,
) {
    VIDEO_STUDIO("video", "راهنمای ساخت ویدیو", "Video Studio", Icons.Outlined.Movie),
    IMAGE_STUDIO("image", "راهنمای تصویر هوش مصنوعی", "AI Image Studio", Icons.Outlined.Image),
    EXTERNAL_API("api", "راهنمای اتصال برنامه‌ها (API)", "External API", Icons.Outlined.Hub),
    STEWARD_AI("steward", "راهنمای پیشکار هوشمند ویرا", "AI Steward", Icons.Outlined.SmartToy),
}

data class GuideStepItem(
    val stepNumber: Int,
    val titleFa: String,
    val descriptionFa: String,
    val tipFa: String? = null,
)

object WorkflowGuideCatalog {
    fun getSteps(topic: WorkflowGuideTopic): List<GuideStepItem> = when (topic) {
        WorkflowGuideTopic.VIDEO_STUDIO -> listOf(
            GuideStepItem(
                stepNumber = 1,
                titleFa = "انتخاب تصاویر یا کلیپ ویدیویی",
                descriptionFa = "تصاویر مدنظر خود را از طریق انتخاب‌گر امن گالری اضافه کنید یا از یک کلیپ ویدیویی صحنه‌های کلیدی را استخراج کنید.",
                tipFa = "نکته گوشی‌های قدیمی‌تر مثل نوت ۸: انتخاب ۲ تا ۵ تصویر در ابعاد 540p سریع‌ترین زمان رندر را ارائه می‌دهد.",
            ),
            GuideStepItem(
                stepNumber = 2,
                titleFa = "تنظیم موسیقی، برش صدا و هماهنگی با ریتم",
                descriptionFa = "فایل صوتی اضافه کنید، بلندی صدا، فید ورود/خروج را تنظیم نموده و در صورت نیاز کلید Beat Sync را برای تطبیق خودکار با ضرب‌آهنگ فعال کنید.",
            ),
            GuideStepItem(
                stepNumber = 3,
                titleFa = "تنظیم ابعاد، پریست رنگی و زیرنویس دوزبانه",
                descriptionFa = "جهت عمودی (مخصوص استوری/ریلز) یا افقی را انتخاب نموده، پریست رنگی دلخواه را اعمال کنید و زیرنویس با فونت خوانا اضافه نمایید.",
                tipFa = "پشتیبانی کامل از زبان فارسی راست‌به‌چپ و انگلیسی چپ‌به‌راست.",
            ),
            GuideStepItem(
                stepNumber = 4,
                titleFa = "پیش‌نمایش بلادرنگ و خروجی نهایی MP4",
                descriptionFa = "تایم‌لاین را قبل از خروجی بررسی کنید، سپس دکمه «ساخت فایل MP4» را بزنید. فایل به کمک شتاب‌دهنده سخت‌افزاری پردازش و ذخیره می‌شود.",
            ),
        )

        WorkflowGuideTopic.IMAGE_STUDIO -> listOf(
            GuideStepItem(
                stepNumber = 1,
                titleFa = "ورود پرامپت (توصیف تصویر)",
                descriptionFa = "تصویر مورد نظر خود را به زبان فارسی یا انگلیسی توصیف کنید و در صورت تمایل موارد ناخواسته را در پرامپت منفی ذکر کنید.",
            ),
            GuideStepItem(
                stepNumber = 2,
                titleFa = "تعیین نسبت تصویر و وضوح",
                descriptionFa = "نسبت تصویر (مربعی، پرتره یا افقی) و مدل مناسب جمینای را انتخاب نمایید.",
            ),
            GuideStepItem(
                stepNumber = 3,
                titleFa = "بررسی سقف بودجه مالک و ارسال",
                descriptionFa = "سیاست بودجه ۰ دلاری هزینه تخمینی را بررسی کرده و با تایید صریح شما درخواست ارسال می‌شود.",
            ),
            GuideStepItem(
                stepNumber = 4,
                titleFa = "دریافت تصویر و استفاده مستقیم در ویدیو",
                descriptionFa = "فایل PNG راستی‌آزمایی‌شده را ذخیره کنید یا تنها با یک کلیک آن را مستقیماً به استودیوی ساخت ویدیو ارسال نمایید.",
            ),
        )

        WorkflowGuideTopic.EXTERNAL_API -> listOf(
            GuideStepItem(
                stepNumber = 1,
                titleFa = "ثبت مشخصات برنامه متصل",
                descriptionFa = "مشخص کنید برنامه متعلق به خودتان است یا دیگران، سپس شناسه و دسترسی‌های مجاز (مانند ساخت ویدیو، تصویر یا ارسال دستور) را انتخاب کنید.",
            ),
            GuideStepItem(
                stepNumber = 2,
                titleFa = "دریافت و کپی کلید امن API",
                descriptionFa = "یک کلید یکتا با پیشوند vira_live_ صادر می‌شود. این کلید با هش SHA-256 در گاوصندوق سخت‌افزاری دستگاه محافظت می‌شود.",
            ),
            GuideStepItem(
                stepNumber = 3,
                titleFa = "ارسال درخواست از طریق Intent یا REST",
                descriptionFa = "برنامه‌های اندرویدی با استفاده از ساختار vira://api/v1/ و برنامه‌های وب از طریق cURL می‌توانند با ارسال توکن درخواست بدهند.",
            ),
            GuideStepItem(
                stepNumber = 4,
                titleFa = "پایش لاگ‌ها و امکان ابطال فوری",
                descriptionFa = "تمام درخواست‌ها در تاریخچه ثبت می‌شوند و بنیان‌گذار می‌تواند هر زمان دسترسی هر برنامه‌ای را فوراً مسدود کند.",
            ),
        )

        WorkflowGuideTopic.STEWARD_AI -> listOf(
            GuideStepItem(
                stepNumber = 1,
                titleFa = "درخواست صوتی یا متنی در لحظه ورود",
                descriptionFa = "پیشکار وفادار ویرا در ابتدای برنامه در خدمت شماست؛ می‌توانید با فشردن دکمه میکروفون صحبت کنید یا بنویسید.",
            ),
            GuideStepItem(
                stepNumber = 2,
                titleFa = "اتوماسیون سریع فرامین",
                descriptionFa = "مثلاً بگویید «یک ویدیوی پرتره با پریست سینمایی باز کن» یا «راهنمای API را نشان بده»؛ ویرا خودکار پارامترها را تنظیم می‌کند.",
            ),
            GuideStepItem(
                stepNumber = 3,
                titleFa = "وفاداری، صداقت و راستی‌آزمایی",
                descriptionFa = "ویرا هیچ‌گاه نتیجه ساختگی گزارش نمی‌کند و در صورت بروز خطای شبکه یا سهمیه، صادقانه گزارش می‌دهد.",
            ),
        )
    }
}

@Composable
fun StepByStepWorkflowGuideBanner(
    topic: WorkflowGuideTopic,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val steps = remember(topic) { WorkflowGuideCatalog.getSteps(topic) }

    AfrinaSurfaceCard(
        highlightColor = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .testTag("step_guide_banner_${topic.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = topic.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        text = topic.titleFa,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "راهنمای گام‌به‌گام و ۴ مرحله‌ای برای تسلط سریع",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                steps.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${step.stepNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.titleFa,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = step.descriptionFa,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            step.tipFa?.let { tip ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AfrinaPalette.SageHealthy,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowGuideSheet(
    initialTopic: WorkflowGuideTopic = WorkflowGuideTopic.VIDEO_STUDIO,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTopic by remember { mutableStateOf(initialTopic) }
    val steps = remember(selectedTopic) { WorkflowGuideCatalog.getSteps(selectedTopic) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.testTag("workflow_guide_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "راهنمای گام‌به‌گام کارکردهای استودیو ویرا",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("بستن")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                WorkflowGuideTopic.entries.forEachIndexed { index, topic ->
                    SegmentedButton(
                        selected = selectedTopic == topic,
                        onClick = { selectedTopic = topic },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = WorkflowGuideTopic.entries.size),
                    ) {
                        Text(topic.titleEn, maxLines = 1)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(steps, key = { it.stepNumber }) { step ->
                    AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${step.stepNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.titleFa,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = step.descriptionFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                step.tipFa?.let { tip ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = tip,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AfrinaPalette.SageHealthy,
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
