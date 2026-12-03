package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebaseAiRepository
import com.example.data.local.AssistantDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryNoteEntity
import com.example.data.local.PhoneActionLogEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.AssistantPersona
import com.example.data.model.PhoneAction
import com.example.data.model.WebSource
import com.example.data.remote.WebAccessRepository
import com.example.data.system.DeviceTelemetry
import com.example.data.system.DeviceTelemetryProvider
import com.example.data.system.PhoneActionExecutor
import com.example.data.system.VoiceEngine
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val TAG = "AssistantViewModel"

sealed interface AiTurnState {
    data object Idle : AiTurnState
    data object Loading : AiTurnState
    data class Streaming(val partialText: String) : AiTurnState
    data object Success : AiTurnState
    data class Error(val message: String) : AiTurnState
}

sealed interface VisionState {
    data object Idle : VisionState
    data object Analyzing : VisionState
    data class Result(val observation: String, val persona: AssistantPersona) : VisionState
    data class Error(val message: String) : VisionState
}

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AssistantDatabase.getInstance(application).assistantDao()
    private val prefsRepo = UserPreferencesRepository(application)
    private val aiRepo = FirebaseAiRepository()
    private val webRepo = WebAccessRepository()
    private val telemetryProvider = DeviceTelemetryProvider(application)
    private val actionExecutor = PhoneActionExecutor(application)
    val voiceEngine = VoiceEngine(application)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val messages: StateFlow<List<ChatMessageEntity>> = dao.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<MemoryNoteEntity>> = dao.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<PhoneActionLogEntity>> = dao.observeActionLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _aiTurnState = MutableStateFlow<AiTurnState>(AiTurnState.Idle)
    val aiTurnState: StateFlow<AiTurnState> = _aiTurnState.asStateFlow()

    private val _visionState = MutableStateFlow<VisionState>(VisionState.Idle)
    val visionState: StateFlow<VisionState> = _visionState.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryProvider.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isFlashlightOn = MutableStateFlow(false)
    val isFlashlightOn: StateFlow<Boolean> = _isFlashlightOn.asStateFlow()

    private val _isWebSearching = MutableStateFlow(false)
    val isWebSearching: StateFlow<Boolean> = _isWebSearching.asStateFlow()

    private val _webResults = MutableStateFlow<List<WebSource>>(emptyList())
    val webResults: StateFlow<List<WebSource>> = _webResults.asStateFlow()

    private val _webStatusMessage = MutableStateFlow<String?>(null)
    val webStatusMessage: StateFlow<String?> = _webStatusMessage.asStateFlow()

    private val _navigateToVisionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val navigateToVisionEvents = _navigateToVisionEvents.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            if (dao.getRecentMessages(1).isEmpty()) {
                val prefs = preferences.value
                val persona = prefs.activePersona
                dao.insertMessage(
                    ChatMessageEntity(
                        isFromUser = false,
                        personaName = persona.displayName,
                        text = persona.greetingTemplate.format(prefs.userName)
                    )
                )
            }
        }
    }

    fun refreshTelemetry() {
        _telemetry.value = telemetryProvider.snapshot()
    }

    fun switchPersona(persona: AssistantPersona) {
        if (preferences.value.activePersona == persona) return
        viewModelScope.launch {
            voiceEngine.stopSpeaking()
            prefsRepo.setActivePersona(persona)
            val userName = preferences.value.userName
            val handoffMessage = when (persona) {
                AssistantPersona.ELITA ->
                    "Hi $userName! Elita here—I've got you. Tell me what's on your mind or how your day is going."
                AssistantPersona.OPTIMUS ->
                    "Optimus online, $userName. Ready to help you run tasks, explore the web, or check your surroundings."
            }
            dao.insertMessage(
                ChatMessageEntity(
                    isFromUser = false,
                    personaName = persona.displayName,
                    text = handoffMessage
                )
            )
            if (preferences.value.autoSpeakReplies) {
                speakWithCurrentSettings(handoffMessage, persona)
            }
        }
    }

    fun sendMessage(
        rawText: String,
        attachedImageUri: Uri? = null,
        attachedBitmap: Bitmap? = null
    ) {
        val text = rawText.trim()
        if (text.isEmpty() && attachedImageUri == null && attachedBitmap == null) return
        if (_aiTurnState.value is AiTurnState.Loading || _aiTurnState.value is AiTurnState.Streaming) return

        val effectivePrompt = text.ifEmpty { "Look at this image and tell me what you notice naturally." }

        viewModelScope.launch {
            _aiTurnState.value = AiTurnState.Loading
            refreshTelemetry()

            val prefs = preferences.value
            val persona = prefs.activePersona
            val savedBitmap = attachedBitmap ?: attachedImageUri?.let { decodeScaledBitmap(it) }
            val persistedImagePath = savedBitmap?.let { saveBitmapToCache(it) }

            dao.insertMessage(
                ChatMessageEntity(
                    isFromUser = true,
                    personaName = persona.displayName,
                    text = effectivePrompt,
                    imageUri = persistedImagePath
                )
            )

            try {
                // Build recent conversation history
                val historyEntities = dao.getRecentMessages(12).reversed().dropLast(1)
                val historyContents = historyEntities.map { msg ->
                    content(if (msg.isFromUser) "user" else "model") {
                        text(msg.text)
                    }
                }

                // Live Internet Access grounding when relevant
                val webSources = mutableListOf<WebSource>()
                if (prefs.liveInternetEnabled && telemetry.value.isOnline) {
                    val directUrl = webRepo.extractFirstUrl(effectivePrompt)
                    if (directUrl != null) {
                        webRepo.fetchWebPageSummary(directUrl)?.let { webSources.add(it) }
                    } else if (webRepo.shouldFetchLiveWeb(effectivePrompt)) {
                        webSources.addAll(webRepo.searchLiveWeb(effectivePrompt))
                    }
                }

                val recentNotes = dao.getRecentNotes()
                val enrichedPrompt = buildEnrichedPrompt(
                    userPrompt = effectivePrompt,
                    userName = prefs.userName,
                    deviceTelemetry = telemetry.value,
                    notes = recentNotes,
                    webSources = webSources
                )

                val rawReply = aiRepo.streamCompanionReply(
                    persona = persona,
                    history = historyContents,
                    userPrompt = enrichedPrompt,
                    attachedImage = savedBitmap,
                    onPartialDisplayText = { partial ->
                        _aiTurnState.value = AiTurnState.Streaming(partial)
                    }
                )

                val parsed = actionExecutor.parseReplyAndActions(rawReply)
                val actionSummaries = mutableListOf<String>()

                for (action in parsed.actions) {
                    val execResult = when (action) {
                        is PhoneAction.SaveNote -> {
                            dao.insertNote(
                                MemoryNoteEntity(
                                    title = action.title,
                                    content = action.content,
                                    createdByPersona = persona.displayName
                                )
                            )
                            actionExecutor.execute(action)
                        }
                        is PhoneAction.OpenVision -> {
                            _navigateToVisionEvents.tryEmit(Unit)
                            actionExecutor.execute(action)
                        }
                        is PhoneAction.ToggleFlashlight -> {
                            val res = actionExecutor.execute(action)
                            if (res.success) _isFlashlightOn.value = action.turnOn
                            res
                        }
                        else -> actionExecutor.execute(action)
                    }
                    actionSummaries.add(execResult.summary)
                    dao.insertActionLog(
                        PhoneActionLogEntity(
                            personaName = persona.displayName,
                            actionTitle = action.label,
                            resultSummary = execResult.summary,
                            succeeded = execResult.success
                        )
                    )
                }

                val finalText = parsed.displayText.ifBlank {
                    actionSummaries.firstOrNull() ?: "Done!"
                }

                dao.insertMessage(
                    ChatMessageEntity(
                        isFromUser = false,
                        personaName = persona.displayName,
                        text = finalText,
                        actionSummary = actionSummaries.takeIf { it.isNotEmpty() }?.joinToString(" • "),
                        webSourcesSerialized = serializeSources(webSources)
                    )
                )

                _aiTurnState.value = AiTurnState.Success
                if (prefs.autoSpeakReplies) {
                    speakWithCurrentSettings(finalText, persona)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI turn timed out", e)
                _aiTurnState.value = AiTurnState.Error("Response timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI turn failed", e)
                _aiTurnState.value = AiTurnState.Error(
                    e.localizedMessage ?: "Couldn't reach Gemini AI. Check network & Firebase setup."
                )
            }
        }
    }

    fun analyzeCameraEnvironment(bitmap: Bitmap, customQuestion: String) {
        val prefs = preferences.value
        val persona = prefs.activePersona
        val question = customQuestion.trim().ifBlank {
            when (persona) {
                AssistantPersona.ELITA ->
                    "Look closely at my surroundings through my camera. Describe what you see around me in a warm, caring, human way—notice the setting, lighting, objects, or anything helpful."
                AssistantPersona.OPTIMUS ->
                    "Scan this camera view and describe the environment, objects, text, and context clearly like a reliable co-pilot."
            }
        }

        viewModelScope.launch {
            _visionState.value = VisionState.Analyzing
            refreshTelemetry()
            try {
                val scaled = scaleBitmap(bitmap, 1024)
                val savedPath = saveBitmapToCache(scaled)
                val prompt = """
                    [USER_PROFILE] Name=${prefs.userName}
                    [DEVICE_STATUS] ${telemetry.value.toPromptSummary()}
                    [LIVE_CAMERA_VIEW] The user is showing you their live phone/webcam view.
                    Request: $question
                """.trimIndent()

                val rawReply = aiRepo.streamCompanionReply(
                    persona = persona,
                    history = emptyList(),
                    userPrompt = prompt,
                    attachedImage = scaled,
                    onPartialDisplayText = { partial ->
                        _visionState.value = VisionState.Result(partial, persona)
                    }
                )

                val parsed = actionExecutor.parseReplyAndActions(rawReply)
                val finalObservation = parsed.displayText.ifBlank { "I looked at your surroundings." }
                _visionState.value = VisionState.Result(finalObservation, persona)

                // Also log into conversation history so user can continue chatting about what was seen!
                dao.insertMessage(
                    ChatMessageEntity(
                        isFromUser = true,
                        personaName = persona.displayName,
                        text = customQuestion.trim().ifBlank { "What do you see in my surroundings?" },
                        imageUri = savedPath
                    )
                )
                dao.insertMessage(
                    ChatMessageEntity(
                        isFromUser = false,
                        personaName = persona.displayName,
                        text = finalObservation
                    )
                )

                if (prefs.autoSpeakReplies) {
                    speakWithCurrentSettings(finalObservation, persona)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision timed out", e)
                _visionState.value = VisionState.Error("Camera analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _visionState.value = VisionState.Error(
                    e.localizedMessage ?: "Couldn't analyze camera frame."
                )
            }
        }
    }

    fun executeDirectPhoneAction(action: PhoneAction) {
        viewModelScope.launch {
            val persona = preferences.value.activePersona
            val result = when (action) {
                is PhoneAction.ToggleFlashlight -> {
                    val res = actionExecutor.execute(action)
                    if (res.success) _isFlashlightOn.value = action.turnOn
                    res
                }
                is PhoneAction.SaveNote -> {
                    dao.insertNote(
                        MemoryNoteEntity(
                            title = action.title,
                            content = action.content,
                            createdByPersona = persona.displayName
                        )
                    )
                    actionExecutor.execute(action)
                }
                is PhoneAction.OpenVision -> {
                    _navigateToVisionEvents.tryEmit(Unit)
                    actionExecutor.execute(action)
                }
                else -> actionExecutor.execute(action)
            }

            dao.insertActionLog(
                PhoneActionLogEntity(
                    personaName = persona.displayName,
                    actionTitle = action.label,
                    resultSummary = result.summary,
                    succeeded = result.success
                )
            )
            _snackbarEvents.tryEmit(result.summary)
            refreshTelemetry()
        }
    }

    fun searchLiveWebDirect(queryOrUrl: String) {
        val trimmed = queryOrUrl.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _isWebSearching.value = true
            _webStatusMessage.value = null
            refreshTelemetry()
            try {
                if (!telemetry.value.isOnline) {
                    _webStatusMessage.value = "Device appears offline. Connect to Wi-Fi or Mobile Data."
                    _webResults.value = emptyList()
                } else if (trimmed.startsWith("http://") || trimmed.startsWith("https://") ||
                    Regex("""^[a-z0-9-]+\.[a-z]{2,}(/.*)?$""", RegexOption.IGNORE_CASE).matches(trimmed)
                ) {
                    val page = webRepo.fetchWebPageSummary(trimmed)
                    if (page != null) {
                        _webResults.value = listOf(page)
                    } else {
                        _webResults.value = emptyList()
                        _webStatusMessage.value = "Couldn't read that page—try opening it directly in your browser."
                    }
                } else {
                    val results = webRepo.searchLiveWeb(trimmed)
                    _webResults.value = results
                    if (results.isEmpty()) {
                        _webStatusMessage.value = "No instant snippets found. Tap 'Open in Browser' for full web search."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _webStatusMessage.value = e.localizedMessage ?: "Web lookup failed."
            } finally {
                _isWebSearching.value = false
            }
        }
    }

    fun addManualNote(title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            dao.insertNote(
                MemoryNoteEntity(
                    title = title.trim().ifBlank { "Note" },
                    content = content.trim(),
                    createdByPersona = preferences.value.activePersona.displayName
                )
            )
            _snackbarEvents.tryEmit("Saved note to your Vault")
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { dao.deleteNote(id) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            dao.clearMessages()
            val prefs = preferences.value
            dao.insertMessage(
                ChatMessageEntity(
                    isFromUser = false,
                    personaName = prefs.activePersona.displayName,
                    text = prefs.activePersona.greetingTemplate.format(prefs.userName)
                )
            )
        }
    }

    fun dismissError() {
        if (_aiTurnState.value is AiTurnState.Error) {
            _aiTurnState.value = AiTurnState.Idle
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch { prefsRepo.setUserName(name) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoSpeak(enabled)
            if (!enabled) voiceEngine.stopSpeaking()
        }
    }

    fun setLiveInternet(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setLiveInternetEnabled(enabled) }
    }

    fun setElitaPitch(pitch: Float) {
        viewModelScope.launch { prefsRepo.setElitaPitch(pitch) }
    }

    fun setOptimusPitch(pitch: Float) {
        viewModelScope.launch { prefsRepo.setOptimusPitch(pitch) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { prefsRepo.setSpeechRate(rate) }
    }

    fun speakWithCurrentSettings(text: String, persona: AssistantPersona = preferences.value.activePersona) {
        val prefs = preferences.value
        val pitch = when (persona) {
            AssistantPersona.ELITA -> prefs.elitaPitch
            AssistantPersona.OPTIMUS -> prefs.optimusPitch
        }
        voiceEngine.speak(text, persona, pitch, prefs.speechRate)
    }

    fun testPersonaVoice(persona: AssistantPersona) {
        val prefs = preferences.value
        val sample = when (persona) {
            AssistantPersona.ELITA ->
                "Hey ${prefs.userName}! It's Elita. I'm always right here whenever you want to talk or need a hand."
            AssistantPersona.OPTIMUS ->
                "Optimus ready, ${prefs.userName}. Everything is calibrated and I've got your back."
        }
        speakWithCurrentSettings(sample, persona)
    }

    private fun buildEnrichedPrompt(
        userPrompt: String,
        userName: String,
        deviceTelemetry: DeviceTelemetry,
        notes: List<MemoryNoteEntity>,
        webSources: List<WebSource>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("[USER_PROFILE] User's preferred name: $userName")
        sb.appendLine("[DEVICE_STATUS] ${deviceTelemetry.toPromptSummary()}")
        if (notes.isNotEmpty()) {
            sb.appendLine("[SAVED_MEMORIES]")
            notes.take(5).forEach { note ->
                sb.appendLine("- ${note.title}: ${note.content}")
            }
        }
        if (webSources.isNotEmpty()) {
            sb.appendLine("[LIVE_INTERNET_CONTEXT]")
            webSources.forEachIndexed { idx, src ->
                sb.appendLine("${idx + 1}. ${src.title} (${src.url}): ${src.snippet}")
            }
        }
        sb.appendLine()
        sb.append(userPrompt)
        return sb.toString()
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(resolver, uri)
            }
            scaleBitmap(raw, 1024)
        }.getOrNull()
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = minOf(maxDimension.toFloat() / width, maxDimension.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private suspend fun saveBitmapToCache(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(getApplication<Application>().cacheDir, "vision_captures")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            file.absolutePath
        }.getOrNull()
    }

    private fun serializeSources(sources: List<WebSource>): String? {
        if (sources.isEmpty()) return null
        val arr = JSONArray()
        sources.forEach { src ->
            arr.put(
                JSONObject().apply {
                    put("title", src.title)
                    put("url", src.url)
                    put("snippet", src.snippet)
                }
            )
        }
        return arr.toString()
    }

    fun deserializeSources(raw: String?): List<WebSource> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                WebSource(
                    title = obj.optString("title"),
                    url = obj.optString("url"),
                    snippet = obj.optString("snippet")
                )
            }
        }.getOrDefault(emptyList())
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.shutdown()
    }
}
