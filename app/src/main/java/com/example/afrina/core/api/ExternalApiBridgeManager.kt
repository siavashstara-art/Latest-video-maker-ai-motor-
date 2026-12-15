package com.example.afrina.core.api

import android.content.Intent
import android.net.Uri
import com.example.afrina.core.assistant.FounderExecutiveAssistant
import com.example.afrina.core.assistant.StewardActionType
import com.example.afrina.core.assistant.StewardAutomationCommand
import com.example.afrina.core.authority.UapsActorContext
import com.example.afrina.core.authority.UapsAuthorizationRequest
import com.example.afrina.core.authority.UapsPermissionDecision
import com.example.afrina.core.authority.UapsScopes
import com.example.afrina.core.authority.UniversalAuthoritySystem
import com.example.afrina.core.domain.VaultCryptoManager
import com.example.afrina.core.domain.VaultTransportSecretProvider
import com.example.afrina.core.gateway.ExecutionPermissionLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

enum class ExternalClientOwnership(val labelFa: String, val labelEn: String) {
    OWN_APP("برنامه‌های خود من", "My Own App"),
    THIRD_PARTY_APP("برنامه همکار / دیگران", "Partner / 3rd-Party App"),
}

object ViraApiScopes {
    const val VIDEO_COMPOSE = "studio:video:compose"
    const val IMAGE_GENERATE = "studio:image:generate"
    const val STEWARD_COMMAND = "assistant:command:execute"
    const val PROJECTS_READ = "projects:status:read"
    const val CONTENT_FACTORY = UapsScopes.FACTORY_CREATE

    val allScopes = listOf(
        VIDEO_COMPOSE,
        IMAGE_GENERATE,
        STEWARD_COMMAND,
        PROJECTS_READ,
        CONTENT_FACTORY,
    )
}

object ViraApiActions {
    const val INTENT_ACTION = "com.aistudio.afrina.action.EXTERNAL_API"
    const val URI_SCHEME = "vira"
    const val URI_HOST = "api"

    const val PING = "ping"
    const val COMPOSE_VIDEO = "video/compose"
    const val GENERATE_IMAGE = "image/generate"
    const val STEWARD_COMMAND = "steward/command"
    const val STATUS_READ = "status/read"
}

data class ExternalApiClientRecord(
    val clientId: String,
    val displayName: String,
    val ownership: ExternalClientOwnership,
    val grantedScopes: List<String>,
    val grantIds: List<String>,
    val maskedKeyPreview: String,
    val keyHashSha256: String,
    val revoked: Boolean = false,
    val createdAtEpochMs: Long,
)

data class ExternalApiCallLog(
    val callId: String,
    val clientId: String,
    val action: String,
    val allowed: Boolean,
    val statusCode: Int,
    val messageFa: String,
    val auditId: String?,
    val timestampEpochMs: Long,
)

data class ExternalApiRequest(
    val clientId: String,
    val apiKey: String,
    val action: String,
    val title: String = "",
    val caption: String = "",
    val prompt: String = "",
    val preset: String = "",
    val rawCommand: String = "",
)

data class ExternalApiDispatchResult(
    val allowed: Boolean,
    val statusCode: Int,
    val messageFa: String,
    val messageEn: String,
    val auditId: String? = null,
    val responseJson: String,
)

data class ExternalApiBridgeState(
    val clients: List<ExternalApiClientRecord> = emptyList(),
    val lastIssuedApiKeyOnce: String? = null,
    val lastIssuedClientId: String? = null,
    val recentCalls: List<ExternalApiCallLog> = emptyList(),
    val lastBridgeFeedbackFa: String? = null,
)

/**
 * Enables both Founder-owned apps and authorized 3rd-party apps to connect securely
 * to Vira Studio's API via Android Deep-Link/Intent contracts (`vira://api/v1/...`)
 * or REST client tokens (`Authorization: Bearer vira_live_...`).
 *
 * All external clients are zero-trust isolated by [UniversalAuthoritySystem] (UAPS),
 * authenticated via SHA-256 hashed API keys, and logged to the tamper-evident audit chain.
 */
class ExternalApiBridgeManager(
    private val uaps: UniversalAuthoritySystem,
    private val vaultCryptoManager: VaultCryptoManager? = null,
    private val vaultSecretProvider: VaultTransportSecretProvider? = null,
    private val assistant: FounderExecutiveAssistant? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()
    private val random = SecureRandom()
    private val stateFlow = MutableStateFlow(ExternalApiBridgeState())
    fun observeState(): StateFlow<ExternalApiBridgeState> = stateFlow.asStateFlow()

    suspend fun hydrateFromVault() {
        val raw = vaultSecretProvider?.readCredentialForAuthorizedTransport(VAULT_REGISTRY_ALIAS).orEmpty()
        if (raw.isBlank()) return
        val restored = runCatching { decodeClientsJson(raw) }.getOrDefault(emptyList())
        mutex.withLock {
            stateFlow.value = stateFlow.value.copy(clients = restored)
        }
    }

    suspend fun registerExternalAppClient(
        clientId: String,
        displayName: String,
        ownership: ExternalClientOwnership,
        scopes: List<String>,
        ttlDays: Long = 90L,
    ): Result<Pair<ExternalApiClientRecord, String>> {
        val cleanId = clientId.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        val cleanName = displayName.trim()
        if (cleanId.length < 3 || cleanName.isBlank() || scopes.isEmpty()) {
            return Result.failure(IllegalArgumentException("شناسه برنامه (حداقل ۳ کاراکتر)، نام و حداقل یک دسترسی الزامی است."))
        }

        val actor = uaps.currentFounderActor()
        val grantIds = mutableListOf<String>()
        for (scope in scopes.distinct()) {
            val grantRes = uaps.grantClientPermission(
                actor = actor,
                clientId = cleanId,
                resource = "*",
                operation = "*",
                scope = scope,
                ttlMillis = ttlDays.coerceIn(1L, 365L) * 24L * 3600L * 1000L,
            )
            if (grantRes.isFailure) {
                val err = grantRes.exceptionOrNull() ?: SecurityException("نیاز به تأیید نشست بنیان‌گذار")
                stateFlow.value = stateFlow.value.copy(
                    lastBridgeFeedbackFa = err.message ?: "برای ثبت کلاینت جدید، ابتدا هویت بنیان‌گذار را در منو تأیید کنید.",
                )
                return Result.failure(err)
            }
            grantIds += grantRes.getOrThrow().grantId
        }

        val rawApiKey = generateSecureApiKey()
        val keyHash = sha256Hex(rawApiKey)
        val record = ExternalApiClientRecord(
            clientId = cleanId,
            displayName = cleanName,
            ownership = ownership,
            grantedScopes = scopes.distinct(),
            grantIds = grantIds,
            maskedKeyPreview = "${rawApiKey.take(12)}••••${rawApiKey.takeLast(4)}",
            keyHashSha256 = keyHash,
            revoked = false,
            createdAtEpochMs = clockMs(),
        )

        mutex.withLock {
            val updated = listOf(record) + stateFlow.value.clients.filterNot { it.clientId == cleanId }
            persistClientsToVault(updated)
            stateFlow.value = stateFlow.value.copy(
                clients = updated,
                lastIssuedApiKeyOnce = rawApiKey,
                lastIssuedClientId = cleanId,
                lastBridgeFeedbackFa = "کلید API برای «$cleanName» صادر شد. این کلید فقط یک‌بار نمایش داده می‌شود؛ آن را کپی کنید.",
            )
        }
        return Result.success(record to rawApiKey)
    }

    suspend fun revokeExternalClient(clientId: String): Result<Unit> {
        val existing = stateFlow.value.clients.firstOrNull { it.clientId == clientId }
            ?: return Result.failure(IllegalArgumentException("کلاینت $clientId یافت نشد."))
        val actor = uaps.currentFounderActor()
        for (gid in existing.grantIds) {
            uaps.revokeClientPermission(actor, gid)
        }
        mutex.withLock {
            val updated = stateFlow.value.clients.map { c ->
                if (c.clientId == clientId) c.copy(revoked = true) else c
            }
            persistClientsToVault(updated)
            stateFlow.value = stateFlow.value.copy(
                clients = updated,
                lastBridgeFeedbackFa = "دسترسی API برنامه «${existing.displayName}» فوراً مسدود و ابطال شد.",
            )
        }
        return Result.success(Unit)
    }

    fun dismissIssuedKey() {
        stateFlow.value = stateFlow.value.copy(lastIssuedApiKeyOnce = null, lastIssuedClientId = null)
    }

    suspend fun dispatchExternalApiRequest(request: ExternalApiRequest): ExternalApiDispatchResult {
        val now = clockMs()
        val cleanClientId = request.clientId.trim().lowercase()
        val cleanAction = request.action.trim().trimStart('/')
        val requiredScope = scopeForAction(cleanAction)

        if (cleanAction == ViraApiActions.PING && cleanClientId.isBlank()) {
            val payload = JSONObject().apply {
                put("ok", true)
                put("service", "Vira Studio External API")
                put("protocol", "vira://api/v1")
                put("actions", JSONArray(listOf(
                    ViraApiActions.PING,
                    ViraApiActions.COMPOSE_VIDEO,
                    ViraApiActions.GENERATE_IMAGE,
                    ViraApiActions.STEWARD_COMMAND,
                    ViraApiActions.STATUS_READ,
                )))
            }.toString()
            return ExternalApiDispatchResult(
                allowed = true,
                statusCode = 200,
                messageFa = "درگاه API استودیو ویرا آماده اتصال است.",
                messageEn = "Vira Studio External API is reachable.",
                responseJson = payload,
            )
        }

        val client = stateFlow.value.clients.firstOrNull { it.clientId == cleanClientId }
        val suppliedHash = sha256Hex(request.apiKey.trim())
        val keyValid = client != null && !client.revoked &&
            constantTimeEquals(client.keyHashSha256, suppliedHash)

        if (client == null || !keyValid) {
            val audit = uaps.recordExecutionOutcomeAudit(
                actor = UapsActorContext.ClientActor(clientId = cleanClientId.ifBlank { "unknown" }, authenticated = false),
                targetSubject = cleanClientId.ifBlank { "unknown" },
                platform = "VIRA_EXTERNAL_API",
                resource = cleanAction,
                operation = "CALL",
                decision = "DENIED",
                grantedScope = null,
                executionResult = "INVALID_OR_REVOKED_API_KEY",
            )
            recordCallLog(
                ExternalApiCallLog(
                    callId = "api-${now.toString().takeLast(6)}",
                    clientId = cleanClientId.ifBlank { "unknown" },
                    action = cleanAction,
                    allowed = false,
                    statusCode = 401,
                    messageFa = "کلید API نامعتبر یا باطل شده است.",
                    auditId = audit.auditId,
                    timestampEpochMs = now,
                )
            )
            return ExternalApiDispatchResult(
                allowed = false,
                statusCode = 401,
                messageFa = "کلید API نامعتبر، منقضی یا ابطال شده است.",
                messageEn = "Invalid or revoked API key.",
                auditId = audit.auditId,
                responseJson = JSONObject().apply {
                    put("ok", false)
                    put("code", 401)
                    put("error", "INVALID_API_KEY")
                }.toString(),
            )
        }

        // Verify UAPS client delegated grant
        val decision = uaps.authorize(
            actor = UapsActorContext.ClientActor(clientId = client.clientId, authenticated = true),
            request = UapsAuthorizationRequest(
                targetTenantId = client.clientId,
                platform = "VIRA_EXTERNAL_API",
                resource = cleanAction,
                operation = "EXECUTE",
                requiredScope = requiredScope,
                permissionLevel = ExecutionPermissionLevel.LEVEL_2_CONTROLLED_ENGINEERING,
                summaryEn = "External app '${client.displayName}' calling $cleanAction",
                summaryFa = "درخواست برنامه متصل «${client.displayName}» برای $cleanAction",
            ),
        )

        if (decision !is UapsPermissionDecision.Allowed) {
            val reasonFa = (decision as? UapsPermissionDecision.Denied)?.reasonFa
                ?: "دسترسی اسکوپ $requiredScope برای این برنامه مجاز نیست."
            recordCallLog(
                ExternalApiCallLog(
                    callId = "api-${now.toString().takeLast(6)}",
                    clientId = client.clientId,
                    action = cleanAction,
                    allowed = false,
                    statusCode = 403,
                    messageFa = reasonFa,
                    auditId = decision.auditId,
                    timestampEpochMs = now,
                )
            )
            return ExternalApiDispatchResult(
                allowed = false,
                statusCode = 403,
                messageFa = reasonFa,
                messageEn = "Scope '$requiredScope' not granted to client '${client.clientId}'.",
                auditId = decision.auditId,
                responseJson = JSONObject().apply {
                    put("ok", false)
                    put("code", 403)
                    put("error", "INSUFFICIENT_SCOPE")
                    put("requiredScope", requiredScope)
                }.toString(),
            )
        }

        // Dispatch real studio / assistant action
        when (cleanAction) {
            ViraApiActions.COMPOSE_VIDEO -> {
                assistant?.emitAutomationCommand(
                    StewardAutomationCommand(
                        actionType = StewardActionType.CREATE_VIDEO_DRAFT,
                        suggestedTitle = request.title.ifBlank { "پروژه ارسالی از ${client.displayName}" },
                        suggestedCaption = request.caption,
                        suggestedPreset = request.preset,
                    )
                )
            }
            ViraApiActions.GENERATE_IMAGE -> {
                assistant?.emitAutomationCommand(
                    StewardAutomationCommand(
                        actionType = StewardActionType.CREATE_IMAGE_DRAFT,
                        suggestedPrompt = request.prompt,
                    )
                )
            }
            ViraApiActions.STEWARD_COMMAND -> {
                val cmd = request.rawCommand.ifBlank { request.prompt }
                if (cmd.isNotBlank() && assistant != null) {
                    assistant.handleFounderRequest(rawText = cmd, isVoiceInput = false, speakResponseAloud = false)
                }
            }
            ViraApiActions.STATUS_READ -> Unit
            ViraApiActions.PING -> Unit
        }

        val okMsgFa = "درخواست برنامه «${client.displayName}» ($cleanAction) با موفقیت احراز و اجرا شد."
        recordCallLog(
            ExternalApiCallLog(
                callId = "api-${now.toString().takeLast(6)}",
                clientId = client.clientId,
                action = cleanAction,
                allowed = true,
                statusCode = 200,
                messageFa = okMsgFa,
                auditId = decision.auditId,
                timestampEpochMs = now,
            )
        )
        return ExternalApiDispatchResult(
            allowed = true,
            statusCode = 200,
            messageFa = okMsgFa,
            messageEn = "Authorized and dispatched '$cleanAction' for client '${client.clientId}'.",
            auditId = decision.auditId,
            responseJson = JSONObject().apply {
                put("ok", true)
                put("code", 200)
                put("clientId", client.clientId)
                put("action", cleanAction)
                put("grantedScope", decision.grantedScope)
                put("auditId", decision.auditId)
            }.toString(),
        )
    }

    fun parseIncomingIntent(intent: Intent?): ExternalApiRequest? {
        if (intent == null) return null
        val data: Uri? = intent.data
        if (data != null && data.scheme == ViraApiActions.URI_SCHEME && data.host == ViraApiActions.URI_HOST) {
            val actionPath = data.path.orEmpty()
                .removePrefix("/v1/")
                .removePrefix("/")
                .ifBlank { ViraApiActions.PING }
            return ExternalApiRequest(
                clientId = data.getQueryParameter("clientId").orEmpty(),
                apiKey = data.getQueryParameter("apiKey").orEmpty(),
                action = actionPath,
                title = data.getQueryParameter("title").orEmpty(),
                caption = data.getQueryParameter("caption").orEmpty(),
                prompt = data.getQueryParameter("prompt").orEmpty(),
                preset = data.getQueryParameter("preset").orEmpty(),
                rawCommand = data.getQueryParameter("command").orEmpty(),
            )
        }
        if (intent.action == ViraApiActions.INTENT_ACTION) {
            return ExternalApiRequest(
                clientId = intent.getStringExtra("client_id").orEmpty(),
                apiKey = intent.getStringExtra("api_key").orEmpty(),
                action = intent.getStringExtra("action").orEmpty().ifBlank { ViraApiActions.PING },
                title = intent.getStringExtra("title").orEmpty(),
                caption = intent.getStringExtra("caption").orEmpty(),
                prompt = intent.getStringExtra("prompt").orEmpty(),
                preset = intent.getStringExtra("preset").orEmpty(),
                rawCommand = intent.getStringExtra("command").orEmpty(),
            )
        }
        return null
    }

    private fun scopeForAction(action: String): String = when (action) {
        ViraApiActions.COMPOSE_VIDEO -> ViraApiScopes.VIDEO_COMPOSE
        ViraApiActions.GENERATE_IMAGE -> ViraApiScopes.IMAGE_GENERATE
        ViraApiActions.STEWARD_COMMAND -> ViraApiScopes.STEWARD_COMMAND
        ViraApiActions.STATUS_READ, ViraApiActions.PING -> ViraApiScopes.PROJECTS_READ
        else -> ViraApiScopes.PROJECTS_READ
    }

    private fun recordCallLog(entry: ExternalApiCallLog) {
        stateFlow.value = stateFlow.value.copy(
            recentCalls = (listOf(entry) + stateFlow.value.recentCalls).take(20),
            lastBridgeFeedbackFa = entry.messageFa,
        )
    }

    private fun generateSecureApiKey(): String {
        val alphabet = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789"
        val sb = StringBuilder("vira_live_")
        repeat(24) {
            sb.append(alphabet[random.nextInt(alphabet.length)])
        }
        return sb.toString()
    }

    private fun persistClientsToVault(clients: List<ExternalApiClientRecord>) {
        val arr = JSONArray()
        clients.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("clientId", c.clientId)
                    put("displayName", c.displayName)
                    put("ownership", c.ownership.name)
                    put("grantedScopes", JSONArray(c.grantedScopes))
                    put("grantIds", JSONArray(c.grantIds))
                    put("maskedKeyPreview", c.maskedKeyPreview)
                    put("keyHashSha256", c.keyHashSha256)
                    put("revoked", c.revoked)
                    put("createdAtEpochMs", c.createdAtEpochMs)
                }
            )
        }
        vaultCryptoManager?.storeEncryptedCredential(VAULT_REGISTRY_ALIAS, arr.toString())
    }

    private fun decodeClientsJson(raw: String): List<ExternalApiClientRecord> {
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val scopesArr = o.optJSONArray("grantedScopes") ?: JSONArray()
            val grantsArr = o.optJSONArray("grantIds") ?: JSONArray()
            ExternalApiClientRecord(
                clientId = o.getString("clientId"),
                displayName = o.getString("displayName"),
                ownership = runCatching { ExternalClientOwnership.valueOf(o.getString("ownership")) }
                    .getOrDefault(ExternalClientOwnership.OWN_APP),
                grantedScopes = (0 until scopesArr.length()).map { scopesArr.getString(it) },
                grantIds = (0 until grantsArr.length()).map { grantsArr.getString(it) },
                maskedKeyPreview = o.optString("maskedKeyPreview", "vira_live_••••"),
                keyHashSha256 = o.optString("keyHashSha256", ""),
                revoked = o.optBoolean("revoked", false),
                createdAtEpochMs = o.optLong("createdAtEpochMs", 0L),
            )
        }
    }

    companion object {
        private const val VAULT_REGISTRY_ALIAS = "vira_external_api_clients_registry"

        fun sha256Hex(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(
                a.toByteArray(StandardCharsets.UTF_8),
                b.toByteArray(StandardCharsets.UTF_8),
            )
    }
}
