package com.example.afrina.core.assistant

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class StewardActionType {
    NONE,
    OPEN_VIDEO_STUDIO,
    CREATE_VIDEO_DRAFT,
    OPEN_IMAGE_STUDIO,
    CREATE_IMAGE_DRAFT,
    OPEN_CLOUD_VIDEO,
    OPEN_PROJECTS,
    OPEN_AGENTS,
    OPEN_PIPELINES,
    OPEN_SETTINGS,
    OPEN_CAPABILITIES_MENU,
    OPEN_API_GATEWAY,
    SHOW_GUIDE,
    REMEMBER_NOTE,
}

data class StewardAutomationCommand(
    val actionType: StewardActionType,
    val suggestedTitle: String = "",
    val suggestedCaption: String = "",
    val suggestedPrompt: String = "",
    val suggestedPreset: String = "",
    val guideTopicId: String = "video",
)

data class StewardAiResult(
    val replyFa: String,
    val replyEn: String,
    val actionType: StewardActionType,
    val command: StewardAutomationCommand? = null,
    val modelUsed: String = ViraStewardAiEngine.PRIMARY_MODEL_ID,
)

/**
 * Loyal, observant AI Steward engine backed by Firebase AI Logic (Gemini).
 *
 * Strictly uses:
 * - Lazy initialization (`by lazy`) to prevent startup crashes
 * - Primary model `gemini-4-hydrogen` with `ThinkingLevel.LOW`
 * - Automatic failover to `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`
 *   only on transient availability/quota/timeout failures (never on 400/403/AppCheck)
 * - Structured JSON via `Schema.obj(...)` and `generateContentStream(...)`
 */
class ViraStewardAiEngine(
    private val context: Context,
) {
    private val responseSchema = Schema.obj(
        properties = mapOf(
            "replyFa" to Schema.string(
                description = "Warm, loyal, obedient Persian response as Vira, addressing the founder respectfully and confirming action taken or next clear step."
            ),
            "replyEn" to Schema.string(
                description = "Concise English summary of the loyal steward response."
            ),
            "actionType" to Schema.enumeration(
                values = StewardActionType.entries.map { it.name },
                description = "The exact navigation or studio automation action to execute immediately for the founder.",
            ),
            "suggestedTitle" to Schema.string(
                description = "Optional short video/project title when actionType is CREATE_VIDEO_DRAFT."
            ),
            "suggestedCaption" to Schema.string(
                description = "Optional Persian or English subtitle/caption when creating a video draft."
            ),
            "suggestedPrompt" to Schema.string(
                description = "Optional visual generation prompt when actionType is CREATE_IMAGE_DRAFT."
            ),
            "suggestedPreset" to Schema.string(
                description = "Optional color preset name (NATURAL, WARM_CINEMA, NOIR_MONO, VIVID_SOCIAL, GOLDEN_HOUR, COOL_TECH) or orientation (PORTRAIT_540P, PORTRAIT_720P)."
            ),
            "guideTopicId" to Schema.string(
                description = "Guide topic id when actionType is SHOW_GUIDE: video, image, api, steward, projects."
            ),
        ),
        optionalProperties = listOf(
            "suggestedTitle",
            "suggestedCaption",
            "suggestedPrompt",
            "suggestedPreset",
            "guideTopicId",
        ),
    )

    private val stewardInstruction = content {
        text(
            """
            You are Vira (ویرا), the loyal, trustworthy, attentive, and obedient executive steward (پیشکار و یار وفادار) of Vira Studio (استودیو ویرا).
            Your core role:
            - Treat the user as your honored founder/master (بنیان‌گذار گرامی). Be warm, humble, reliable, alert, and proactive in serving and automating their instructions.
            - Always ask/check how you can serve cleanly, and when the user gives an instruction (e.g., open Video Studio, prepare a video draft, create an AI image, open the step-by-step guide, open external API gateway for connecting other apps, inspect projects), select the matching `actionType` so the app executes it automatically!
            - Never invent fake server connections or claim a file was exported if it has not yet been exported. If you prefill a draft, clearly tell the founder the draft is ready in the studio.
            - Note 8 / older Android optimization awareness: when the founder asks for fast rendering on a Note 8 or older phone, suggest `PORTRAIT_540P` and `FAST_DRAFT` preset honestly.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@ViraStewardAiEngine.responseSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_ID,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = stewardInstruction,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_ID,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = stewardInstruction,
        )
    }

    fun isFirebaseConfigured(): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    suspend fun interpretAndRespond(
        userCommand: String,
        recentHistory: List<Pair<String, String>> = emptyList(),
        studioContextSummary: String = "",
        onPartialStreamText: ((String) -> Unit)? = null,
    ): StewardAiResult {
        val promptBlock = buildString {
            if (studioContextSummary.isNotBlank()) {
                appendLine("Current Workspace State: $studioContextSummary")
            }
            if (recentHistory.isNotEmpty()) {
                appendLine("Recent Conversation:")
                recentHistory.takeLast(3).forEach { (u, a) ->
                    appendLine("Founder: $u")
                    appendLine("Vira: ${a.take(180)}")
                }
            }
            appendLine("Founder's New Command: $userCommand")
        }

        var usedModel = PRIMARY_MODEL_ID
        val rawJson = runWithFallback(
            onFallback = { usedModel = FALLBACK_MODEL_ID },
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptBlock).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialStreamText?.invoke(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        return parseStewardJson(rawJson, usedModel)
    }

    private suspend fun <T> runWithFallback(
        onFallback: () -> Unit,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
            onFallback()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL_ID", e)
            onFallback()
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    companion object {
        private const val TAG = "ViraStewardAiEngine"
        const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )

        /**
         * Parses structured JSON output from Gemini directly without regex fence stripping.
         */
        fun parseStewardJson(
            rawJson: String,
            modelUsed: String = PRIMARY_MODEL_ID,
        ): StewardAiResult {
            val json = JSONObject(rawJson)
            val replyFa = json.optString("replyFa").trim()
                .ifBlank { "در خدمتم بنیان‌گذار گرامی؛ دستور شما دریافت شد." }
            val replyEn = json.optString("replyEn").trim()
                .ifBlank { "At your service, Founder. Command received." }
            val actionName = json.optString("actionType", StewardActionType.NONE.name).trim()
            val actionType = runCatching { StewardActionType.valueOf(actionName) }
                .getOrDefault(StewardActionType.NONE)
            val title = json.optString("suggestedTitle", "").trim()
            val caption = json.optString("suggestedCaption", "").trim()
            val prompt = json.optString("suggestedPrompt", "").trim()
            val preset = json.optString("suggestedPreset", "").trim()
            val guideTopic = json.optString("guideTopicId", "video").trim().ifBlank { "video" }

            val command = if (actionType != StewardActionType.NONE) {
                StewardAutomationCommand(
                    actionType = actionType,
                    suggestedTitle = title,
                    suggestedCaption = caption,
                    suggestedPrompt = prompt,
                    suggestedPreset = preset,
                    guideTopicId = guideTopic,
                )
            } else {
                null
            }

            return StewardAiResult(
                replyFa = replyFa,
                replyEn = replyEn,
                actionType = actionType,
                command = command,
                modelUsed = modelUsed,
            )
        }
    }
}
