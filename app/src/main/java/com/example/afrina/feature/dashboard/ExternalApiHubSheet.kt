package com.example.afrina.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.afrina.core.api.ExternalApiBridgeState
import com.example.afrina.core.api.ExternalApiClientRecord
import com.example.afrina.core.api.ExternalApiRequest
import com.example.afrina.core.api.ExternalClientOwnership
import com.example.afrina.core.api.ViraApiActions
import com.example.afrina.core.api.ViraApiScopes
import com.example.afrina.core.designsystem.AfrinaPalette
import com.example.afrina.core.designsystem.AfrinaSurfaceCard
import com.example.afrina.core.designsystem.MonoChip
import com.example.afrina.core.designsystem.StatusPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExternalApiHubSheet(
    state: ExternalApiBridgeState,
    onRegisterApp: (clientId: String, displayName: String, ownership: ExternalClientOwnership, scopes: List<String>) -> Unit,
    onRevokeApp: (clientId: String) -> Unit,
    onDismissIssuedKey: () -> Unit,
    onTestDispatch: (ExternalApiRequest) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboardManager = LocalClipboardManager.current
    var isRegistering by remember { mutableStateOf(false) }
    var selectedOwnership by remember { mutableStateOf(ExternalClientOwnership.OWN_APP) }
    var newAppId by remember { mutableStateOf("") }
    var newAppName by remember { mutableStateOf("") }
    val selectedScopes = remember { mutableStateListOf(ViraApiScopes.VIDEO_COMPOSE, ViraApiScopes.STEWARD_COMMAND) }

    var testAction by remember { mutableStateOf(ViraApiActions.COMPOSE_VIDEO) }
    var testTitle by remember { mutableStateOf("پروژه تستی از برنامه من") }
    var testPrompt by remember { mutableStateOf("ساخت ویدیوی معرفی با سبک پرانرژی") }
    var testApiKey by remember { mutableStateOf("") }
    var testClientId by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.testTag("external_api_sheet"),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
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
                            imageVector = Icons.Outlined.Hub,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "درگاه اتصال برنامه‌ها (External API Gateway)",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "اتصال برنامه‌های خودتان یا همکاران به موتور ویرا با امنیت UAPS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }

            // One-time Key Notice
            state.lastIssuedApiKeyOnce?.let { apiKey ->
                item {
                    AfrinaSurfaceCard(
                        highlightColor = AfrinaPalette.SageHealthy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("issued_api_key_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.Key, contentDescription = null, tint = AfrinaPalette.SageHealthy)
                                Text(
                                    text = "کلید API جدید صادر شد (تنها یک‌بار نمایش داده می‌شود)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AfrinaPalette.SageHealthy,
                                )
                            }
                            IconButton(onClick = onDismissIssuedKey) {
                                Icon(Icons.Outlined.Check, contentDescription = "تأیید کپی")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SelectionContainer {
                            Text(
                                text = apiKey,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(apiKey))
                                    copiedNotice = "کلید API در کلیپ‌بورد کپی شد."
                                    testApiKey = apiKey
                                    state.lastIssuedClientId?.let { testClientId = it }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("کپی کلید API")
                            }
                        }
                    }
                }
            }

            // Last Bridge Feedback
            state.lastBridgeFeedbackFa?.let { msg ->
                item {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Register App Button / Form
            item {
                if (!isRegistering) {
                    Button(
                        onClick = { isRegistering = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("register_new_app_button"),
                    ) {
                        Icon(Icons.Outlined.Key, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("اتصال و ثبت برنامه جدید")
                    }
                } else {
                    AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "ثبت مشخصات برنامه متقاضی اتصال",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = selectedOwnership == ExternalClientOwnership.OWN_APP,
                                onClick = { selectedOwnership = ExternalClientOwnership.OWN_APP },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            ) {
                                Text("برنامه خود من")
                            }
                            SegmentedButton(
                                selected = selectedOwnership == ExternalClientOwnership.THIRD_PARTY_APP,
                                onClick = { selectedOwnership = ExternalClientOwnership.THIRD_PARTY_APP },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            ) {
                                Text("برنامه همکار / دیگران")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newAppId,
                            onValueChange = { newAppId = it },
                            label = { Text("شناسه برنامه (انگلیسی، مثلاً my_cms_app)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("client_id_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newAppName,
                            onValueChange = { newAppName = it },
                            label = { Text("نام نمایشی برنامه (مثلاً ربات مدیریت محتوا)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("client_name_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "دسترسی‌های مجاز (Scopes):",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ViraApiScopes.allScopes.forEach { sc ->
                                FilterChip(
                                    selected = sc in selectedScopes,
                                    onClick = {
                                        if (sc in selectedScopes) selectedScopes.remove(sc) else selectedScopes.add(sc)
                                    },
                                    label = { Text(sc) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (newAppId.isNotBlank() && newAppName.isNotBlank() && selectedScopes.isNotEmpty()) {
                                        onRegisterApp(newAppId, newAppName, selectedOwnership, selectedScopes.toList())
                                        isRegistering = false
                                        newAppId = ""
                                        newAppName = ""
                                    }
                                },
                                enabled = newAppId.isNotBlank() && newAppName.isNotBlank() && selectedScopes.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("confirm_register_button"),
                            ) {
                                Text("صدور کلید و ثبت دسترسی")
                            }
                            OutlinedButton(
                                onClick = { isRegistering = false },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("انصراف")
                            }
                        }
                    }
                }
            }

            // Registered Clients List
            item {
                Text(
                    text = "برنامه‌های مجاز ثبت‌شده (${state.clients.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            if (state.clients.isEmpty()) {
                item {
                    Text(
                        text = "هنوز برنامه‌ای برای اتصال ثبت نشده است. روی دکمه بالا کلیک کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.clients, key = { it.clientId }) { client ->
                    ClientRecordCard(
                        client = client,
                        onRevoke = { onRevokeApp(client.clientId) },
                        onUseInTest = {
                            testClientId = client.clientId
                        },
                    )
                }
            }

            // Quick Code Integration Snippet Generator
            item {
                CodeSnippetSection(
                    testClientId = testClientId.ifBlank { "my_cms_app" },
                    clipboardManager = clipboardManager,
                    onCopied = { copiedNotice = it },
                )
            }

            // Live Handshake & Dispatch Tester
            item {
                AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "تست و شبیه‌سازی زنده فراخوانی API",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = testClientId,
                        onValueChange = { testClientId = it },
                        label = { Text("شناسه کلاینت (Client ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = testApiKey,
                        onValueChange = { testApiKey = it },
                        label = { Text("کلید API (vira_live_...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = testAction == ViraApiActions.COMPOSE_VIDEO,
                            onClick = { testAction = ViraApiActions.COMPOSE_VIDEO },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        ) {
                            Text("ویدیو")
                        }
                        SegmentedButton(
                            selected = testAction == ViraApiActions.GENERATE_IMAGE,
                            onClick = { testAction = ViraApiActions.GENERATE_IMAGE },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        ) {
                            Text("تصویر")
                        }
                        SegmentedButton(
                            selected = testAction == ViraApiActions.STEWARD_COMMAND,
                            onClick = { testAction = ViraApiActions.STEWARD_COMMAND },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        ) {
                            Text("دستور")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = if (testAction == ViraApiActions.COMPOSE_VIDEO) testTitle else testPrompt,
                        onValueChange = {
                            if (testAction == ViraApiActions.COMPOSE_VIDEO) testTitle = it else testPrompt = it
                        },
                        label = {
                            Text(if (testAction == ViraApiActions.COMPOSE_VIDEO) "عنوان ویدیو" else "پرامپت یا دستور")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onTestDispatch(
                                ExternalApiRequest(
                                    clientId = testClientId,
                                    apiKey = testApiKey,
                                    action = testAction,
                                    title = testTitle,
                                    caption = "ارسال خودکار از درگاه API",
                                    prompt = testPrompt,
                                    rawCommand = testPrompt,
                                )
                            )
                        },
                        enabled = testClientId.isNotBlank() && testApiKey.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("test_dispatch_button"),
                    ) {
                        Icon(Icons.Outlined.Send, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("ارسال و ارزیابی دسترسی")
                    }
                }
            }

            // Recent API Calls Log
            item {
                Text(
                    text = "تاریخچه فراخوانی‌های اخیر API",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            if (state.recentCalls.isEmpty()) {
                item {
                    Text(
                        text = "هنوز تماسی با درگاه ثبت نشده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.recentCalls.take(6), key = { it.callId }) { call ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), MaterialTheme.shapes.small)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${call.clientId} • ${call.action}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = call.messageFa,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill(
                            label = "${call.statusCode}",
                            color = if (call.allowed) AfrinaPalette.SageHealthy else AfrinaPalette.RustAlert,
                            mono = true,
                        )
                    }
                }
            }

            copiedNotice?.let { notice ->
                item {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = AfrinaPalette.SageHealthy,
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ClientRecordCard(
    client: ExternalApiClientRecord,
    onRevoke: () -> Unit,
    onUseInTest: () -> Unit,
) {
    AfrinaSurfaceCard(
        highlightColor = if (client.revoked) AfrinaPalette.RustAlert else AfrinaPalette.SageHealthy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = client.displayName,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${client.clientId} • ${client.ownership.labelFa}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                label = if (client.revoked) "مسدود" else "فعال",
                color = if (client.revoked) AfrinaPalette.RustAlert else AfrinaPalette.SageHealthy,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoChip(text = client.maskedKeyPreview)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!client.revoked) {
                    TextButton(onClick = onUseInTest) {
                        Text("انتخاب برای تست")
                    }
                    IconButton(onClick = onRevoke) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "ابطال دسترسی",
                            tint = AfrinaPalette.RustAlert,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeSnippetSection(
    testClientId: String,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    onCopied: (String) -> Unit,
) {
    var snippetTab by remember { mutableStateOf(0) }
    val intentSnippet = """
        // اتصال از اپلیکیشن اندروید دیگر به استودیو ویرا:
        val intent = Intent("com.aistudio.afrina.action.EXTERNAL_API").apply {
            data = Uri.parse("vira://api/v1/video/compose?clientId=$testClientId&apiKey=YOUR_API_KEY&title=تیزر_جدید")
        }
        startActivity(intent)
    """.trimIndent()

    val restSnippet = """
        # اتصال از طریق REST cURL به درگاه بک‌اند ویرا:
        curl -X POST https://your-server-url/v1/external/dispatch \
          -H "Authorization: Bearer vira_live_YOUR_KEY" \
          -H "Content-Type: application/json" \
          -d '{"targetTenantId":"$testClientId","action":"video/compose","title":"پروژه خودکار"}'
    """.trimIndent()

    AfrinaSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "نمونه کدهای اتصال برای برنامه‌نویسان",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            TextButton(
                onClick = {
                    val textToCopy = if (snippetTab == 0) intentSnippet else restSnippet
                    clipboardManager.setText(AnnotatedString(textToCopy))
                    onCopied("نمونه کد در کلیپ‌بورد کپی شد.")
                }
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("کپی کد")
            }
        }
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = snippetTab == 0,
                onClick = { snippetTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
                Text("Android Kotlin Intent")
            }
            SegmentedButton(
                selected = snippetTab == 1,
                onClick = { snippetTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
                Text("HTTP / REST cURL")
            }
        }
        Spacer(Modifier.height(8.dp))
        SelectionContainer {
            Text(
                text = if (snippetTab == 0) intentSnippet else restSnippet,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
