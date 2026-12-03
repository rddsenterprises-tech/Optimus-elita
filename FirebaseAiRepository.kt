package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AssistantPersona
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:429|503|504)\b""")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("""\b(?:400|401|403)\b""")
private val TRANSIENT_SERVER_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class FirebaseAiRepository {

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        persona: AssistantPersona
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(persona.buildSystemInstruction("the user"))
            }
        )
    }

    private val elitaPrimary by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, AssistantPersona.ELITA) }
    private val elitaFallback by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AssistantPersona.ELITA) }
    private val optimusPrimary by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, AssistantPersona.OPTIMUS) }
    private val optimusFallback by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AssistantPersona.OPTIMUS) }

    private fun modelsFor(persona: AssistantPersona): Pair<GenerativeModel, GenerativeModel> =
        when (persona) {
            AssistantPersona.ELITA -> elitaPrimary to elitaFallback
            AssistantPersona.OPTIMUS -> optimusPrimary to optimusFallback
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
                TRANSIENT_SERVER_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        persona: AssistantPersona,
        block: suspend (GenerativeModel) -> T
    ): T {
        val (primary, fallback) = modelsFor(persona)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamCompanionReply(
        persona: AssistantPersona,
        history: List<Content>,
        userPrompt: String,
        attachedImage: Bitmap? = null,
        onPartialDisplayText: (String) -> Unit
    ): String {
        return runWithFallback(persona) { model ->
            val accumulated = StringBuilder()
            val inputContent = content("user") {
                if (attachedImage != null) {
                    image(attachedImage)
                }
                text(userPrompt)
            }

            val flow = if (attachedImage == null && history.isNotEmpty()) {
                val chat = model.startChat(history = history)
                chat.sendMessageStream(inputContent)
            } else {
                model.generateContentStream(inputContent)
            }

            flow.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val visibleSoFar = stripPartialActionTags(accumulated.toString())
                    if (visibleSoFar.isNotBlank()) {
                        onPartialDisplayText(visibleSoFar)
                    }
                }
            }
            accumulated.toString()
        }
    }

    private fun stripPartialActionTags(raw: String): String {
        val fullTagPattern = Regex("""\[\[ACTION:[^\]]*]]""")
        val withoutFull = raw.replace(fullTagPattern, "")
        val openIndex = withoutFull.indexOf("[[ACTION")
        return if (openIndex >= 0) {
            withoutFull.substring(0, openIndex).trimEnd()
        } else {
            withoutFull.trimEnd()
        }
    }
}
