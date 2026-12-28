package com.dawainnovation.lens.feature.dawagpt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.core.data.model.AIAction
import com.dawainnovation.lens.core.data.model.ChatMessage
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.VitalityDoseEntry
import com.dawainnovation.lens.core.data.model.VitalityRequest
import com.dawainnovation.lens.core.data.model.VitalityWellnessEntry
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.network.SseChatClient
import com.dawainnovation.lens.core.network.SseChatEvent
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.core.util.NativeMapsNavigationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import com.dawainnovation.lens.core.data.db.ChatMessageEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class PendingConfirmation(
    val botMessageId: String,
    val action: AIAction,
)

@HiltViewModel
class DawaGPTViewModel @Inject constructor(
    val repository: DawaRepository,
    private val apiService: DawaApiService,
    private val sseChatClient: SseChatClient,
    private val searchEngine: NativeSearchEngine,
    val haptics: NativeHapticsManager,
    val navigationManager: NativeMapsNavigationManager,
    private val json: Json,
) : ViewModel() {

    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _retryableBotMessageId = MutableStateFlow<String?>(null)
    val retryableBotMessageId: StateFlow<String?> = _retryableBotMessageId.asStateFlow()

    private val _hasRedFlagEmergency = MutableStateFlow(false)
    val hasRedFlagEmergency: StateFlow<Boolean> = _hasRedFlagEmergency.asStateFlow()

    private val _actionStatusBanner = MutableStateFlow<String?>(null)
    val actionStatusBanner: StateFlow<String?> = _actionStatusBanner.asStateFlow()

    private val _navigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navigationEvents: SharedFlow<String> = _navigationEvents.asSharedFlow()

    private var lastRetryUserText: String? = null
    private var activeRoute: String = "dashboard"
    private var activeStreamJob: Job? = null

    private fun currentScopeKey(): String {
        val uid = repository.activeCloudUid() ?: "local"
        val pid = repository.prefsFlow.value.selectedPatientId ?: "self"
        return "${uid}_$pid"
    }

    private fun persistMessages(list: List<ChatMessage>) {
        val key = currentScopeKey()
        val snap = list.filter { !it.isStreaming }.takeLast(40)
        viewModelScope.launch {
            runCatching {
                val baseTs = System.currentTimeMillis() - snap.size
                val entities = snap.mapIndexed { idx, msg ->
                    ChatMessageEntity.fromModel(msg, key, json, baseTs + idx)
                }
                repository.chatMessageDao.upsertAll(entities)
            }
        }
    }

    fun stopStreaming() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        _messages.value = _messages.value.map { if (it.isStreaming) it.copy(isStreaming = false) else it }
        _isTyping.value = false
        persistMessages(_messages.value)
    }

    val isOnline = repository.isOnline

    fun open(currentRoute: String = "dashboard", initialPrompt: String? = null) {
        activeRoute = currentRoute
        _isOpen.value = true
        if (_messages.value.isEmpty() && initialPrompt.isNullOrBlank()) {
            viewModelScope.launch {
                val cached = runCatching {
                    repository.chatMessageDao.getByScope(currentScopeKey()).map { it.toModel(json) }
                }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    _messages.value = cached
                } else {
                    seedWelcomeMessage(currentRoute)
                }
            }
        }
        if (!initialPrompt.isNullOrBlank()) {
            sendMessage(initialPrompt, currentRoute)
        }
    }

    fun close() {
        _isOpen.value = false
    }

    fun dismissBanner() {
        _actionStatusBanner.value = null
    }

    fun dismissEmergencyBanner() {
        _hasRedFlagEmergency.value = false
    }

    fun clearConversation() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        _isTyping.value = false
        _messages.value = emptyList()
        _pendingConfirmation.value = null
        _retryableBotMessageId.value = null
        _hasRedFlagEmergency.value = false
        val key = currentScopeKey()
        viewModelScope.launch {
            runCatching { repository.chatMessageDao.deleteByScope(key) }
        }
        seedWelcomeMessage(activeRoute)
    }

    private fun seedWelcomeMessage(route: String) {
        val selectedPatientId = repository.prefsFlow.value.selectedPatientId
        val activePatient = repository.patients.value.find { it.id == selectedPatientId }
        val profile = repository.userProfile.value
        val gender = activePatient?.gender ?: profile?.gender
        val honorific = resolveHonorific(gender)
        val rawName = activePatient?.name ?: profile?.name
        val firstName = rawName?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
        val greetingTarget = when {
            honorific.isNotEmpty() && firstName != null -> "$honorific $firstName"
            honorific.isNotEmpty() -> honorific
            firstName != null -> firstName
            else -> "there"
        }

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeGreeting = when {
            hour in 5..11 -> "Good morning, $greetingTarget."
            hour in 12..16 -> "Good afternoon, $greetingTarget."
            hour in 17..21 -> "Good evening, $greetingTarget."
            else -> "Hello, $greetingTarget."
        }

        val remCount = repository.scopedReminders.value.count { it.enabled }
        val remSuffix = if (remCount > 0) {
            " You have $remCount active medication reminder${if (remCount > 1) "s" else ""} scheduled."
        } else {
            ""
        }

        val opening = "$timeGreeting I'm DawaGPT, your Ugandan health and medication companion.$remSuffix How can I assist you today?"
        _messages.value = listOf(
            ChatMessage(
                id = "welcome",
                role = "assistant",
                text = opening,
                source = "System",
                suggestions = contextualSuggestionsFor(route),
            )
        )
    }

    private fun resolveActiveUserAge(): Int? {
        val selectedPatientId = repository.prefsFlow.value.selectedPatientId
        val activePatient = repository.patients.value.find { it.id == selectedPatientId }
        if (activePatient?.age != null) return activePatient.age
        val dob = activePatient?.dateOfBirth ?: repository.userProfile.value?.dateOfBirth
        val birthYear = dob?.trim()?.take(4)?.toIntOrNull()
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        return if (birthYear != null && birthYear in 1900 until currentYear) currentYear - birthYear else null
    }

    fun contextualSuggestionsFor(
        route: String,
        userQuery: String = "",
        assistantText: String = "",
        action: AIAction? = null,
        existingSuggestions: List<String> = emptyList(),
        messagesOverride: List<ChatMessage>? = null,
    ): List<String> = DawaGPTContextualSuggestions.generate(
        messages = messagesOverride ?: _messages.value,
        userQuery = userQuery,
        assistantText = assistantText,
        medicines = repository.scopedMedicines.value,
        userAge = resolveActiveUserAge(),
        currentRoute = route,
        action = action,
        existingSuggestions = existingSuggestions,
    )

    fun resolveActiveSuggestions(messages: List<ChatMessage>, route: String): List<String> {
        val last = messages.lastOrNull()
        val lastUser = messages.lastOrNull { it.role == "user" }?.text.orEmpty()
        val lastAssistant = if (last?.role == "assistant") last.text else ""
        val existing = if (last?.role == "assistant") last.suggestions else emptyList()
        val action = if (last?.role == "assistant") last.action else null
        return contextualSuggestionsFor(
            route = route,
            userQuery = lastUser,
            assistantText = lastAssistant,
            action = action,
            existingSuggestions = existing,
            messagesOverride = messages,
        )
    }

    fun retryMissingAction() {
        val text = lastRetryUserText ?: return
        _retryableBotMessageId.value = null
        lastRetryUserText = null
        sendMessage(text, activeRoute)
    }

    fun approvePendingConfirmation() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            runCatching { dispatchAIAction(pending.action) }
                .onFailure { err ->
                    _actionStatusBanner.value = "Action failed: ${err.message}"
                }
        }
    }

    fun cancelPendingConfirmation() {
        _pendingConfirmation.value = null
    }

    fun sendMessage(rawText: String, currentRoute: String = activeRoute) {
        val text = rawText.trim()
        if (text.isEmpty() || _isTyping.value) return
        activeRoute = currentRoute

        if (containsEmergencyRedFlag(text)) {
            _hasRedFlagEmergency.value = true
        }

        val userMsg = ChatMessage(
            id = "u-${System.currentTimeMillis()}",
            role = "user",
            text = text,
        )
        val botId = "b-${System.currentTimeMillis() + 1}"
        val placeholderBot = ChatMessage(
            id = botId,
            role = "assistant",
            text = "",
            source = "Gemini",
            isStreaming = true,
        )

        val priorHistory = _messages.value
        _messages.value = priorHistory + userMsg + placeholderBot
        _isTyping.value = true
        _retryableBotMessageId.value = null

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            val allMeds = repository.medicines.value
            val allRems = repository.reminders.value
            val allLogs = repository.doseLogs.value
            val allWell = repository.wellnessLogs.value
            val allPats = repository.patients.value
            val selectedPatientId = repository.prefsFlow.value.selectedPatientId
            val profile = repository.userProfile.value
            val activeGender = (allPats.find { it.id == selectedPatientId }?.gender) ?: profile?.gender

            // If device is offline, answer immediately using local deterministic Ugandan clinical & action engine
            if (!repository.isOnline.value) {
                val offlineReply = buildOfflineResponse(
                    query = text,
                    botId = botId,
                    gender = activeGender,
                    medicines = allMeds,
                    reminders = allRems,
                    patients = allPats,
                    route = currentRoute,
                )
                replaceBotMessage(botId, offlineReply)
                offlineReply.action?.let { handleResolvedAction(botId, text, it, offlineReply.text) }
                _isTyping.value = false
                return@launch
            }

            val payload = buildChatPayload(
                history = (priorHistory + userMsg).takeLast(20),
                medicines = allMeds,
                reminders = allRems,
                doseLogs = allLogs.take(20),
                wellnessLogs = allWell.take(10),
                patients = allPats,
                selectedPatientId = selectedPatientId,
                currentPage = "/${currentRoute.removePrefix("/")}",
            )

            var finalComplete: SseChatEvent.Complete? = null
            var streamFailed = false

            runCatching {
                sseChatClient.streamChat(payload).collect { event ->
                    when (event) {
                        is SseChatEvent.PartialText -> {
                            val clean = normalizeDisplayText(event.visibleText)
                            updateStreamingText(botId, clean)
                        }
                        is SseChatEvent.Complete -> {
                            finalComplete = event
                        }
                        is SseChatEvent.Error -> {
                            streamFailed = true
                        }
                    }
                }
            }.onFailure {
                streamFailed = true
            }

            // Fallback 1: Standard REST `/ai/chat` if SSE stream failed
            if (streamFailed || finalComplete == null || finalComplete?.text.isNullOrBlank()) {
                val restResp = runCatching { apiService.chat(payload) }.getOrNull()
                if (restResp != null && restResp.text.isNotBlank()) {
                    finalComplete = SseChatEvent.Complete(
                        text = restResp.text,
                        source = restResp.source,
                        suggestions = restResp.suggestions,
                        action = restResp.action,
                    )
                    streamFailed = false
                }
            }

            // Fallback 2: Deterministic local responder & action extractor
            if (streamFailed || finalComplete == null || finalComplete?.text.isNullOrBlank()) {
                val fallback = buildOfflineResponse(
                    query = text,
                    botId = botId,
                    gender = activeGender,
                    medicines = allMeds,
                    reminders = allRems,
                    patients = allPats,
                    route = currentRoute,
                )
                replaceBotMessage(botId, fallback)
                fallback.action?.let { handleResolvedAction(botId, text, it, fallback.text) }
                _isTyping.value = false
                return@launch
            }

            val completed = finalComplete!!
            val displayText = normalizeDisplayText(completed.text)
            val resolvedAction = completed.action
                ?: extractDeterministicAction(text, allMeds, allRems, allPats)
            val suggestions = contextualSuggestionsFor(
                route = currentRoute,
                userQuery = text,
                assistantText = displayText,
                action = resolvedAction,
                existingSuggestions = completed.suggestions,
                messagesOverride = _messages.value,
            )

            val finalMsg = ChatMessage(
                id = botId,
                role = "assistant",
                text = displayText,
                source = completed.source ?: "Gemini",
                suggestions = suggestions.take(3),
                action = resolvedAction,
                isStreaming = false,
            )
            replaceBotMessage(botId, finalMsg)

            if (resolvedAction != null) {
                handleResolvedAction(botId, text, resolvedAction, displayText)
            } else if (claimsPastTenseMutation(displayText) && !isInformationalQuestion(text)) {
                appendSystemWarning(
                    botId,
                    "⚠️ **Action note**: I couldn't automatically apply that change. Tap **Retry action** below or open [My Medications](/medications).",
                )
                lastRetryUserText = text
                _retryableBotMessageId.value = botId
            }

            _isTyping.value = false
            persistMessages(_messages.value)
        }
    }

    private suspend fun handleResolvedAction(
        botId: String,
        userText: String,
        rawAction: AIAction,
        assistantText: String,
    ) {
        val actionType = rawAction.type.uppercase(Locale.ROOT).trim()
        // Guard against unsolicited ADD_REMINDER
        if (actionType == "ADD_REMINDER" && !userRequestedReminder(userText)) {
            return
        }

        val destructiveSet = setOf(
            "REMOVE_MEDICINE", "DELETE_MEDICINE",
            "DISCONTINUE_MEDICINE",
            "REMOVE_REMINDER", "DELETE_REMINDER",
            "REMOVE_PATIENT", "DELETE_PATIENT",
        )
        val userAskedDestructive = Regex(
            "\\b(delete|remove|discontinue|stop taking|cancel|drop|clear|purge)\\b",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(userText)

        if (actionType in destructiveSet && !userAskedDestructive) {
            return
        }

        if (actionType in destructiveSet || rawAction.requiresConfirmation) {
            _pendingConfirmation.value = PendingConfirmation(botMessageId = botId, action = rawAction)
            return
        }

        runCatching { dispatchAIAction(rawAction) }
            .onFailure { err ->
                appendSystemWarning(
                    botId,
                    "⚠️ **Action failed**: ${err.message ?: "Could not complete request."}",
                )
                lastRetryUserText = userText
                _retryableBotMessageId.value = botId
            }
    }

    // ── All 19 Native AI Actions (1:1 with `useAIActions.tsx`) ──────────────────

    suspend fun dispatchAIAction(action: AIAction) {
        val type = action.type.uppercase(Locale.ROOT).trim()
        val payload = action.payload ?: JsonObject(emptyMap())

        val handled = handleMedicineAction(type, payload, action.confirmMessage) ||
            handleReminderAction(type, payload, action.confirmMessage) ||
            handleDoseOrWellnessAction(type, payload, action.confirmMessage) ||
            handlePatientOrNavigationAction(type, payload, action.confirmMessage)

        if (!handled) {
            throw IllegalArgumentException("Unsupported action type '$type'.")
        }
    }

    private suspend fun handleMedicineAction(
        type: String,
        payload: JsonObject,
        confirmMessage: String?,
    ): Boolean {
        when (type) {
            "ADD_MEDICINE" -> {
                val name = payload.str("name") ?: throw IllegalArgumentException("Medicine name is required.")
                val targetPatient = resolvePatientId(payload.str("patientId") ?: payload.str("patientName") ?: payload.str("patient"))
                val qty = payload.dbl("currentQuantity") ?: payload.dbl("quantity") ?: payload.dbl("totalQuantity")
                val total = payload.dbl("totalQuantity") ?: qty
                val perDose = payload.dbl("dosagePerDose") ?: 1.0
                val freq = payload.dbl("frequencyPerDay") ?: 1.0
                val unit = payload.str("unit") ?: "tablets"

                val created = repository.addMedicine(
                    Medicine(
                        id = "",
                        name = name,
                        genericName = payload.str("genericName"),
                        dosage = payload.str("dosage") ?: "500mg",
                        dosagePerDose = perDose,
                        frequencyPerDay = freq,
                        totalQuantity = total,
                        currentQuantity = qty,
                        unit = unit,
                        notes = payload.str("notes"),
                        patientId = targetPatient,
                    )
                )

                val remSched = payload["reminderSchedule"] as? JsonObject
                if (remSched != null) {
                    val normTime = normalizeTimeStr(remSched.str("time") ?: "08:00")
                    repository.addReminder(
                        Reminder(
                            id = "",
                            medicineId = created.id,
                            medicineName = name,
                            dose = remSched.str("dose") ?: "${perDose.toInt()} $unit",
                            time = normTime,
                            repeatSchedule = remSched.str("repeatSchedule") ?: if (normTime.contains(",")) "custom" else "daily",
                            enabled = true,
                            patientId = targetPatient,
                        )
                    )
                }
                _actionStatusBanner.value = confirmMessage ?: "$name added to your cabinet."
                return true
            }

            "UPDATE_MEDICINE", "REFILL_MEDICINE", "UPDATE_STOCK", "RESTOCK" -> {
                val med = findMedicine(payload.str("id"), payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find '${payload.str("name") ?: "medicine"}' in your cabinet.")
                val newQty = payload.dbl("currentQuantity") ?: payload.dbl("quantity") ?: payload.dbl("stock")
                val updated = med.copy(
                    dosage = payload.str("dosage") ?: med.dosage,
                    genericName = payload.str("genericName") ?: med.genericName,
                    currentQuantity = newQty ?: med.currentQuantity,
                    totalQuantity = if (newQty != null) {
                        maxOf(med.totalQuantity ?: 0.0, newQty, payload.dbl("totalQuantity") ?: 0.0)
                    } else med.totalQuantity,
                    dosagePerDose = payload.dbl("dosagePerDose") ?: med.dosagePerDose ?: 1.0,
                    frequencyPerDay = payload.dbl("frequencyPerDay") ?: med.frequencyPerDay ?: 1.0,
                    unit = payload.str("unit") ?: med.unit ?: "tablets",
                    notes = payload.str("notes") ?: med.notes,
                )
                repository.updateMedicine(updated)
                _actionStatusBanner.value = confirmMessage ?: if (newQty != null) {
                    "Updated ${med.name} stock to ${newQty.toInt()} ${updated.unit}."
                } else {
                    "Updated ${med.name}."
                }
                return true
            }

            "REMOVE_MEDICINE", "DELETE_MEDICINE" -> {
                val med = findMedicine(payload.str("id"), payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find '${payload.str("name") ?: "medicine"}' in your cabinet.")
                repository.deleteMedicine(med.id)
                _actionStatusBanner.value = confirmMessage ?: "Removed ${med.name} from your cabinet."
                return true
            }

            "DISCONTINUE_MEDICINE" -> {
                val med = findMedicine(payload.str("id"), payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find '${payload.str("name") ?: "medicine"}' to discontinue.")
                val reason = payload.str("reason") ?: "Clinician recommendation"
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                repository.updateMedicine(med.copy(notes = "Discontinued: $reason ($today)"))
                repository.reminders.value
                    .filter { it.medicineId == med.id || it.medicineName.equals(med.name, ignoreCase = true) }
                    .forEach { rem -> repository.updateReminder(rem.copy(enabled = false)) }
                _actionStatusBanner.value = confirmMessage ?: "Discontinued ${med.name} and paused its reminders."
                return true
            }
        }
        return false
    }

    private suspend fun handleReminderAction(
        type: String,
        payload: JsonObject,
        confirmMessage: String?,
    ): Boolean {
        when (type) {
            "ADD_REMINDER" -> {
                val medName = payload.str("medicineName") ?: payload.str("name")
                    ?: throw IllegalArgumentException("Medicine name is required for a reminder.")
                val targetPatient = resolvePatientId(payload.str("patientId") ?: payload.str("patientName") ?: payload.str("patient"))
                val matchedMed = findMedicine(payload.str("medicineId"), medName)
                val resolvedDose = payload.str("dose")
                    ?: matchedMed?.dosagePerDose?.let { "${it.toInt()} ${matchedMed.unit ?: "tablets"}" }
                    ?: matchedMed?.dosage?.takeIf { it.isNotBlank() }
                    ?: "1 tablet"

                var normalizedTime = normalizeTimeStr(payload.str("time") ?: "08:00")
                val freq = matchedMed?.frequencyPerDay?.toInt() ?: 1
                if (freq > 1 && !normalizedTime.contains(",")) {
                    normalizedTime = distributeTimes(normalizedTime, freq).joinToString(",")
                }
                val repeatSched = payload.str("repeatSchedule")?.lowercase(Locale.ROOT)
                    ?: if (normalizedTime.contains(",")) "custom" else "daily"

                repository.addReminder(
                    Reminder(
                        id = "",
                        medicineId = matchedMed?.id,
                        medicineName = medName,
                        dose = resolvedDose,
                        time = normalizedTime,
                        repeatSchedule = repeatSched,
                        notes = payload.str("notes"),
                        enabled = true,
                        color = payload.str("color") ?: matchedMed?.color ?: "blue",
                        icon = payload.str("icon") ?: matchedMed?.icon ?: "pill",
                        patientId = targetPatient,
                        patientName = payload.str("patientName"),
                    )
                )
                _actionStatusBanner.value = confirmMessage ?: "Scheduled $medName ($resolvedDose) at $normalizedTime."
                return true
            }

            "UPDATE_REMINDER" -> {
                val rem = findReminder(payload.str("id"), payload.str("medicineName") ?: payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find a matching reminder to update.")
                val newTime = payload.str("time")?.let { normalizeTimeStr(it) } ?: rem.time
                val updated = rem.copy(
                    dose = payload.str("dose") ?: rem.dose,
                    time = newTime,
                    repeatSchedule = payload.str("repeatSchedule") ?: rem.repeatSchedule,
                    enabled = payload.bool("enabled") ?: rem.enabled,
                    notes = payload.str("notes") ?: rem.notes,
                )
                repository.updateReminder(updated)
                _actionStatusBanner.value = confirmMessage ?: "Updated reminder for ${rem.medicineName}."
                return true
            }

            "REMOVE_REMINDER", "DELETE_REMINDER" -> {
                val rem = findReminder(payload.str("id"), payload.str("medicineName") ?: payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find a reminder to remove.")
                repository.deleteReminder(rem.id)
                _actionStatusBanner.value = confirmMessage ?: "Deleted reminder for ${rem.medicineName}."
                return true
            }

            "TOGGLE_REMINDER" -> {
                val shouldEnable = payload.bool("enabled") ?: true
                val targetId = payload.str("id")
                val targetName = payload.str("medicineName") ?: payload.str("name")
                if (targetId != null || targetName != null) {
                    val rem = findReminder(targetId, targetName)
                        ?: throw IllegalArgumentException("Could not find reminder to toggle.")
                    repository.updateReminder(rem.copy(enabled = shouldEnable))
                } else {
                    repository.reminders.value.forEach { r ->
                        repository.updateReminder(r.copy(enabled = shouldEnable))
                    }
                }
                _actionStatusBanner.value = confirmMessage ?: if (shouldEnable) "Alarms resumed." else "Alarms paused."
                return true
            }

            "SNOOZE_REMINDER" -> {
                val mins = (payload.int("snoozeMinutes") ?: 15).coerceIn(1, 240)
                val targetId = payload.str("id")
                val targetName = payload.str("medicineName") ?: payload.str("name")
                val rem = if (targetId != null || targetName != null) {
                    findReminder(targetId, targetName)
                } else {
                    repository.scopedReminders.value.firstOrNull { it.enabled }
                        ?: repository.reminders.value.firstOrNull { it.enabled }
                } ?: throw IllegalArgumentException("Could not find an active reminder to snooze.")
                repository.snoozeReminder(rem, mins)
                _actionStatusBanner.value = confirmMessage ?: "${rem.medicineName} snoozed for $mins minutes."
                return true
            }

            "BATCH_ADD_REGIMEN" -> {
                val medName = payload.str("medicineName") ?: payload.str("name") ?: "Treatment Medication"
                val targetPatient = resolvePatientId(payload.str("patientId") ?: payload.str("patientName"))
                val totalQty = payload.dbl("totalQuantity") ?: 24.0
                val freq = payload.dbl("frequencyPerDay") ?: 2.0
                val created = repository.addMedicine(
                    Medicine(
                        id = "",
                        name = medName,
                        dosage = payload.str("dosage") ?: "1 course",
                        frequencyPerDay = freq,
                        dosagePerDose = 1.0,
                        unit = "tablets",
                        currentQuantity = totalQty,
                        totalQuantity = totalQty,
                        patientId = targetPatient,
                    )
                )
                val normTime = normalizeTimeStr(payload.str("times") ?: payload.str("time") ?: "08:00,20:00")
                repository.addReminder(
                    Reminder(
                        id = "",
                        medicineId = created.id,
                        medicineName = medName,
                        dose = payload.str("dose") ?: "1 tablet",
                        time = normTime,
                        repeatSchedule = "custom",
                        enabled = true,
                        patientId = targetPatient,
                    )
                )
                _actionStatusBanner.value = confirmMessage ?: "Scheduled regimen & alarms for $medName."
                return true
            }
        }
        return false
    }

    private suspend fun handleDoseOrWellnessAction(
        type: String,
        payload: JsonObject,
        confirmMessage: String?,
    ): Boolean {
        when (type) {
            "LOG_DOSE" -> {
                val medName = payload.str("medicineName") ?: payload.str("name")
                    ?: repository.scopedReminders.value.firstOrNull()?.medicineName
                    ?: throw IllegalArgumentException("Medicine name is required to log a dose.")
                val matchedRem = findReminder(payload.str("reminderId"), medName)
                val status = payload.str("status") ?: payload.str("action") ?: "taken"
                val targetPatient = resolvePatientId(payload.str("patientId") ?: payload.str("patientName"))
                repository.logDose(
                    reminderId = matchedRem?.id.orEmpty(),
                    medicineName = medName,
                    dose = payload.str("dose") ?: matchedRem?.dose ?: "1 dose",
                    scheduledTime = payload.str("scheduledTime") ?: ScheduleLogic.nowIso(),
                    action = status,
                    patientId = targetPatient,
                )
                _actionStatusBanner.value = confirmMessage ?: "Logged $medName as $status."
                return true
            }

            "UNDO_DOSE_LOG" -> {
                val logs = repository.doseLogs.value
                val target = payload.str("id")?.let { id -> logs.find { it.id == id } } ?: logs.firstOrNull()
                if (target == null) {
                    _actionStatusBanner.value = "No recent dose log found to undo."
                    return true
                }
                repository.deleteDoseLog(target.id)
                if (target.action == "taken") {
                    val med = findMedicine(target.medicineId, target.medicineName)
                    if (med != null && med.currentQuantity != null) {
                        val restore = med.dosagePerDose ?: 1.0
                        val nextQty = if (med.totalQuantity != null) {
                            minOf(med.totalQuantity, med.currentQuantity + restore)
                        } else {
                            med.currentQuantity + restore
                        }
                        repository.updateMedicine(med.copy(currentQuantity = nextQty))
                    }
                }
                _actionStatusBanner.value = confirmMessage ?: "Reverted dose log for ${target.medicineName}."
                return true
            }

            "LOG_WELLNESS" -> {
                val targetPatient = resolvePatientId(payload.str("patientId") ?: payload.str("patientName"))
                val dataObj = (payload["data"] as? JsonObject) ?: payload
                val mood = normalizeScale(dataObj["mood"] ?: payload["mood"], isMood = true)
                val energy = normalizeScale(dataObj["energy"] ?: payload["energy"], isMood = false)
                val symptoms = ((dataObj["symptoms"] ?: payload["symptoms"]) as? JsonArray)
                    ?.mapNotNull { runCatching { it.jsonPrimitive.content.trim() }.getOrNull() }
                    ?.filter { it.isNotEmpty() }
                    ?: emptyList()

                val rawType = payload.str("type")?.lowercase(Locale.ROOT)
                val normalizedType = if (rawType == "food") "food" else "symptom"
                repository.addWellnessLog(
                    WellnessLog(
                        id = "",
                        type = normalizedType,
                        timestamp = ScheduleLogic.nowIso(),
                        mood = mood,
                        energy = energy,
                        symptoms = symptoms,
                        notes = dataObj.str("notes") ?: payload.str("notes"),
                        patientId = targetPatient,
                    )
                )
                _actionStatusBanner.value = confirmMessage ?: "Wellness logged (Mood $mood/5 · Vitality ${energy * 20}%)."
                return true
            }
        }
        return false
    }

    private suspend fun handlePatientOrNavigationAction(
        type: String,
        payload: JsonObject,
        confirmMessage: String?,
    ): Boolean {
        when (type) {
            "ADD_PATIENT" -> {
                val name = payload.str("name") ?: throw IllegalArgumentException("Profile name is required.")
                repository.addPatient(
                    Patient(
                        id = "",
                        name = name,
                        age = payload.int("age"),
                        dateOfBirth = payload.str("dateOfBirth"),
                        gender = payload.str("gender"),
                        relation = payload.str("relation"),
                        type = payload.str("type") ?: "family",
                        bloodType = payload.str("bloodType"),
                        color = payload.str("color") ?: "blue",
                        notes = payload.str("notes"),
                    )
                )
                _actionStatusBanner.value = confirmMessage ?: "Added $name to Family Hub."
                return true
            }

            "UPDATE_PATIENT" -> {
                val pat = findPatient(payload.str("id"), payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find '${payload.str("name") ?: "profile"}' in Family Hub.")
                repository.updatePatient(
                    pat.copy(
                        name = payload.str("name") ?: pat.name,
                        age = payload.int("age") ?: pat.age,
                        gender = payload.str("gender") ?: pat.gender,
                        relation = payload.str("relation") ?: pat.relation,
                        bloodType = payload.str("bloodType") ?: pat.bloodType,
                        notes = payload.str("notes") ?: pat.notes,
                    )
                )
                _actionStatusBanner.value = confirmMessage ?: "Updated profile for ${pat.name}."
                return true
            }

            "REMOVE_PATIENT", "DELETE_PATIENT" -> {
                val pat = findPatient(payload.str("id"), payload.str("name"))
                    ?: throw IllegalArgumentException("Could not find '${payload.str("name") ?: "profile"}' in Family Hub.")
                repository.deletePatient(pat.id)
                _actionStatusBanner.value = confirmMessage ?: "Removed ${pat.name} from Family Hub."
                return true
            }

            "SWITCH_PATIENT_SCOPE" -> {
                val raw = payload.str("patientId") ?: payload.str("patientName") ?: payload.str("name")
                val resolved = resolvePatientId(raw)
                repository.setSelectedPatient(resolved)
                val targetLabel = resolved?.let { id -> repository.patients.value.find { it.id == id }?.name } ?: "Personal Profile"
                _actionStatusBanner.value = confirmMessage ?: "Switched active scope to $targetLabel."
                return true
            }

            "OPEN_PHARMACY_MODAL" -> {
                _isOpen.value = false
                _navigationEvents.tryEmit("pharmacies")
                return true
            }

            "NAVIGATE_PAGE" -> {
                val rawTarget = payload.str("targetRoute") ?: payload.str("route") ?: payload.str("page")
                val mapped = resolveInternalComposeRoute(rawTarget.orEmpty())
                if (mapped != null) {
                    _isOpen.value = false
                    _navigationEvents.tryEmit(mapped)
                }
                return true
            }
        }
        return false
    }

    // ── Helpers & Offline Clinical Intelligence ─────────────────────────────────

    private suspend fun buildChatPayload(
        history: List<ChatMessage>,
        medicines: List<Medicine>,
        reminders: List<Reminder>,
        doseLogs: List<com.dawainnovation.lens.core.data.model.DoseLog>,
        wellnessLogs: List<WellnessLog>,
        patients: List<Patient>,
        selectedPatientId: String?,
        currentPage: String,
    ): JsonObject {
        val sanitizedMeds = medicines.map { it.copy(imageUrl = null) }
        val vitality = computeVitalityViaRust(doseLogs, wellnessLogs)
        val profile = repository.userProfile.value

        return buildJsonObject {
            put(
                "messages",
                JsonArray(
                    history.map { msg ->
                        buildJsonObject {
                            put("id", msg.id)
                            put("role", msg.role)
                            put("text", scrubOutboundPii(msg.text))
                        }
                    }
                ),
            )
            put("medicines", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Medicine.serializer()), sanitizedMeds))
            put("userProfile", if (profile != null) json.encodeToJsonElement(com.dawainnovation.lens.core.data.model.UserProfile.serializer(), profile) else JsonNull)
            put("doseLogs", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(com.dawainnovation.lens.core.data.model.DoseLog.serializer()), doseLogs))
            put("reminders", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Reminder.serializer()), reminders))
            put("wellnessLogs", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(WellnessLog.serializer()), wellnessLogs))
            put("vitalitySummary", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(com.dawainnovation.lens.core.data.model.VitalityDataPoint.serializer()), vitality))
            put("patients", json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Patient.serializer()), patients))
            if (selectedPatientId != null) put("selectedPatientId", selectedPatientId) else put("selectedPatientId", JsonNull)
            put("currentPage", currentPage)
        }
    }

    private suspend fun computeVitalityViaRust(
        doseLogs: List<com.dawainnovation.lens.core.data.model.DoseLog>,
        wellnessLogs: List<WellnessLog>,
    ): List<com.dawainnovation.lens.core.data.model.VitalityDataPoint> {
        return runCatching {
            val cal = Calendar.getInstance()
            val dayFmt = SimpleDateFormat("EEE", Locale.US)
            val keyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
            val dayKeys = mutableListOf<Int>()
            val dayNames = mutableListOf<String>()
            for (offset in 6 downTo 0) {
                val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                dayKeys += keyFmt.format(c.time).toInt()
                dayNames += dayFmt.format(c.time)
            }
            val doseEntries = doseLogs.mapNotNull { l ->
                val dt = ScheduleLogic.parseIsoToDate(l.actionTime.ifBlank { l.scheduledTime }) ?: return@mapNotNull null
                VitalityDoseEntry(dayKey = keyFmt.format(dt).toInt(), taken = l.action == "taken")
            }
            val wellEntries = wellnessLogs.mapNotNull { w ->
                val dt = ScheduleLogic.parseIsoToDate(w.timestamp) ?: return@mapNotNull null
                VitalityWellnessEntry(
                    dayKey = keyFmt.format(dt).toInt(),
                    ts = dt.time.toDouble(),
                    mood = w.mood?.toDouble(),
                    energy = w.energy?.toDouble(),
                )
            }
            searchEngine.computeVitalitySummary(
                VitalityRequest(
                    dayKeys = dayKeys,
                    dayNames = dayNames,
                    doseLogs = doseEntries,
                    wellnessLogs = wellEntries,
                )
            )
        }.getOrDefault(emptyList())
    }

    private suspend fun buildOfflineResponse(
        query: String,
        botId: String,
        gender: String?,
        medicines: List<Medicine>,
        reminders: List<Reminder>,
        patients: List<Patient>,
        route: String,
    ): ChatMessage {
        val lower = query.lowercase(Locale.ROOT).trim()
        val honorific = resolveHonorific(gender)
        val salutation = if (honorific.isNotEmpty()) " $honorific" else ""

        // 1. Deterministic local action extraction (works 100% offline!)
        val extracted = extractDeterministicAction(query, medicines, reminders, patients)
        if (extracted != null) {
            val reply = "Kale$salutation! Executing your request locally right now."
            return ChatMessage(
                id = botId,
                role = "assistant",
                text = reply,
                source = "System",
                suggestions = contextualSuggestionsFor(
                    route = route,
                    userQuery = query,
                    assistantText = reply,
                    action = extracted,
                ),
                action = extracted,
            )
        }

        // 2. Multilingual Luganda & Swahili greetings + Clinical Profile + NDA Uganda directory
        val selectedPatient = repository.prefsFlow.value.selectedPatientId?.let { id -> patients.find { it.id == id } }
        val ownerProfile = repository.userProfile.value
        val activeConditions = selectedPatient?.conditions ?: ownerProfile?.conditions.orEmpty()
        val activeAllergies = selectedPatient?.allergies ?: ownerProfile?.allergies.orEmpty()
        val isProfileQuery = Regex("\\b(my|own)\\b.*\\b(profile|clinical profile|conditions?|allerg(?:y|ies)|health profile)\\b").containsMatchIn(lower)

        val text = when {
            isProfileQuery -> {
                val subjectName = selectedPatient?.name ?: ownerProfile?.name?.takeIf { it.isNotBlank() } ?: "Primary User"
                val subjectGender = (selectedPatient?.gender ?: ownerProfile?.gender) ?: "Not specified"
                val condStr = if (activeConditions.isNotEmpty()) activeConditions.joinToString(", ") else "None recorded"
                val algStr = if (activeAllergies.isNotEmpty()) activeAllergies.joinToString(", ") else "None recorded"
                "Here is your saved **Clinical Profile**$salutation:\n\n" +
                    "• **Name**: $subjectName\n" +
                    "• **Gender**: $subjectGender\n" +
                    "• **Medical Conditions**: $condStr\n" +
                    "• **Drug Allergies**: $algStr\n\n" +
                    "You can update this anytime in [Settings](/settings)."
            }
            lower.contains("oli otya") || lower.contains("wasuze otya") || lower.contains("osiibye otya") ->
                "Oli otya$salutation! Gyendi. I'm ready to help you manage your medications, reminders, and drug safety even while offline."
            lower.contains("habari") || lower.contains("mambo") || lower.contains("shikamoo") ->
                "Habari yako$salutation! Mimi ni DawaGPT. Naweza kukusaidia kupanga ratiba ya dawa zako na kuangalia mwingiliano wa dawa."
            lower.contains("support") || lower.contains("hotline") || lower.contains("nda") || lower.contains("emergency") ->
                "Official **Support Directory for Uganda**:\n\n" +
                    "• **National Drug Authority (NDA) Uganda**: Toll-Free **0800 101 999** | WhatsApp **+256 791 415 555**\n" +
                    "• **Ministry of Health Emergency**: Toll-Free **0800 100 066** | Police/Ambulance **999**\n" +
                    "• **Mental Health Support (StrongMinds / Butabika)**: **0800 200 600** / **0800 211 306**"
            lower.contains("stock") || lower.contains("vault") || lower.contains("left") -> {
                if (medicines.isEmpty()) {
                    "Your [Med Vault](/medvault) is currently empty$salutation. Add your prescriptions in [My Medications](/medications) to track remaining days of supply."
                } else {
                    val summary = medicines.joinToString("\n") { m ->
                        val qty = m.currentQuantity?.toInt()?.toString() ?: "untracked"
                        "• **${m.name}** (${m.dosage}): **$qty ${m.unit ?: "tablets"}** remaining"
                    }
                    "Here is your offline [Med Vault](/medvault) inventory$salutation:\n\n$summary"
                }
            }
            lower.contains("interact") && medicines.size >= 2 -> {
                val hits = searchEngine.checkInteractions(medicines.map { "${it.name} ${it.genericName.orEmpty()}" })
                val allergyMatches = activeAllergies.flatMap { alg ->
                    val token = alg.trim().lowercase(Locale.ROOT)
                    if (token.isEmpty()) emptyList()
                    else medicines.filter { m ->
                        m.name.lowercase(Locale.ROOT).contains(token) ||
                            (m.genericName?.lowercase(Locale.ROOT)?.contains(token) == true)
                    }.map { "• 🚨 **Allergy Alert**: **${it.name}** may conflict with recorded allergy **$alg**" }
                }
                val profileNote = if (activeConditions.isNotEmpty() || activeAllergies.isNotEmpty()) {
                    "\n\n**Clinical Profile Checked** — Conditions: ${activeConditions.ifEmpty { listOf("None") }.joinToString(", ")} | Allergies: ${activeAllergies.ifEmpty { listOf("None") }.joinToString(", ")}"
                } else ""
                val allergySection = if (allergyMatches.isNotEmpty()) "\n\n${allergyMatches.joinToString("\n")}" else ""
                if (hits.isEmpty()) {
                    "Our offline Rust interaction engine found **no high-risk conflicts** among your ${medicines.size} cabinet medications$salutation.$allergySection$profileNote\n\nOpen [Interactions](/interactions) for food & herbal checks."
                } else {
                    val list = hits.joinToString("\n") { h ->
                        "• ⚠️ **${h.drug1} + ${h.drug2}** (${h.severity.uppercase()}): ${h.description}"
                    }
                    "Offline interaction screening detected ${hits.size} alert(s)$salutation:\n\n$list$allergySection$profileNote\n\nReview full details in [Interactions](/interactions)."
                }
            }
            else ->
                "You're currently offline$salutation, so live cloud AI generation is paused — however, **offline commands work right here**! Try saying:\n" +
                    "• *\"Add a reminder for Coartem at 08:00\"*\n" +
                    "• *\"Log my dose of Panadol\"*\n" +
                    "• *\"Open Med Vault\"* or *\"Find NDA pharmacies\"*"
        }

        return ChatMessage(
            id = botId,
            role = "assistant",
            text = text,
            source = "System",
            suggestions = contextualSuggestionsFor(
                route = route,
                userQuery = query,
                assistantText = text,
            ),
        )
    }

    private fun extractDeterministicAction(
        query: String,
        medicines: List<Medicine>,
        reminders: List<Reminder>,
        patients: List<Patient>,
    ): AIAction? {
        val lower = query.lowercase(Locale.ROOT).trim()

        // Pharmacy locator
        if (Regex("\\b(find|nearest|nearby|locate|open)\\b.*\\b(pharmac|drug\\s*shop|chemist)\\b").containsMatchIn(lower)) {
            return AIAction(type = "OPEN_PHARMACY_MODAL")
        }

        // Page navigation
        val navMatch = Regex("^(?:open|go to|show|view|navigate to)\\s+(?:my\\s+)?(.+)$").find(lower)
        if (navMatch != null) {
            val target = resolveInternalComposeRoute(navMatch.groupValues[1].trim())
            if (target != null) {
                return AIAction(
                    type = "NAVIGATE_PAGE",
                    payload = buildJsonObject { put("targetRoute", target) },
                )
            }
        }

        // Refill stock: "Refill my Metformin stock to 30"
        val refillMatch = Regex("\\b(?:refill|restock|update stock(?: of)?)\\s+(?:my\\s+)?([a-z0-9\\s-]+?)\\s+(?:stock\\s+)?to\\s+(\\d+)").find(lower)
        if (refillMatch != null) {
            val rawMed = refillMatch.groupValues[1].trim()
            val qty = refillMatch.groupValues[2].toDoubleOrNull()
            if (qty != null) {
                return AIAction(
                    type = "UPDATE_MEDICINE",
                    payload = buildJsonObject {
                        put("name", rawMed)
                        put("currentQuantity", qty)
                    },
                )
            }
        }

        // Log dose: "Log my morning dose of Metformin" / "I took my Panadol"
        val logMatch = Regex("\\b(?:log(?: my)?(?: morning| evening| night)? dose of|i(?:'ve| have)? taken(?: my)?|mark)\\s+([a-z0-9\\s-]+?)(?:\\s+as taken)?$").find(lower)
        if (logMatch != null) {
            val medName = logMatch.groupValues[1].trim()
            val matched = medicines.find { it.name.lowercase(Locale.ROOT).contains(medName) || medName.contains(it.name.lowercase(Locale.ROOT)) }
            return AIAction(
                type = "LOG_DOSE",
                payload = buildJsonObject {
                    put("medicineName", matched?.name ?: medName.replaceFirstChar { it.uppercase() })
                    put("action", "taken")
                },
            )
        }

        // Add reminder: "Add a reminder for Coartem at 8:00 AM"
        val remMatch = Regex("\\b(?:add|set|create|schedule)\\s+(?:a\\s+)?(?:medicine\\s+)?reminder\\s+for\\s+([a-z0-9\\s-]+?)\\s+(?:at|for)\\s+([0-9:apm\\s,]+|twice daily|morning|evening|night)").find(lower)
        if (remMatch != null) {
            val medName = remMatch.groupValues[1].trim().replaceFirstChar { it.uppercase() }
            val timeRaw = remMatch.groupValues[2].trim()
            return AIAction(
                type = "ADD_REMINDER",
                payload = buildJsonObject {
                    put("medicineName", medName)
                    put("time", normalizeTimeStr(timeRaw))
                },
            )
        }

        // Switch patient scope
        val switchMatch = Regex("\\bswitch(?: profile| scope)? to\\s+(.+)$").find(lower)
        if (switchMatch != null) {
            val target = switchMatch.groupValues[1].trim()
            val matchedPat = patients.find { it.name.equals(target, ignoreCase = true) }
            return AIAction(
                type = "SWITCH_PATIENT_SCOPE",
                payload = buildJsonObject {
                    put("patientName", matchedPat?.name ?: target)
                },
            )
        }

        return null
    }

    private fun updateStreamingText(botId: String, text: String) {
        _messages.value = _messages.value.map { m ->
            if (m.id == botId) m.copy(text = text, isStreaming = true) else m
        }
    }

    private fun replaceBotMessage(botId: String, updated: ChatMessage) {
        _messages.value = _messages.value.map { m ->
            if (m.id == botId) updated.copy(isStreaming = false) else m
        }
    }

    private fun appendSystemWarning(botId: String, note: String) {
        _messages.value = _messages.value.map { m ->
            if (m.id == botId) m.copy(text = "${m.text}\n\n$note", source = "System") else m
        }
    }

    private fun resolvePatientId(raw: String?): String? {
        val clean = raw?.trim() ?: return repository.prefsFlow.value.selectedPatientId
        if (clean.isEmpty() || clean.lowercase(Locale.ROOT) in setOf("self", "me", "myself", "owner", "personal", "null", "undefined")) {
            return null
        }
        val pats = repository.patients.value
        val match = pats.find { it.id == clean }
            ?: pats.find { it.name.equals(clean, ignoreCase = true) }
            ?: pats.find { it.name.contains(clean, ignoreCase = true) || clean.contains(it.name, ignoreCase = true) }
        return match?.id ?: clean
    }

    private fun findMedicine(id: String?, name: String?): Medicine? {
        val meds = repository.medicines.value
        if (!id.isNullOrBlank()) {
            meds.find { it.id == id }?.let { return it }
        }
        val clean = name?.trim()?.lowercase(Locale.ROOT) ?: return null
        return meds.find { it.name.lowercase(Locale.ROOT) == clean || it.genericName?.lowercase(Locale.ROOT) == clean }
            ?: meds.find {
                it.name.lowercase(Locale.ROOT).contains(clean) ||
                    clean.contains(it.name.lowercase(Locale.ROOT)) ||
                    (it.genericName?.lowercase(Locale.ROOT)?.contains(clean) == true)
            }
    }

    private fun findReminder(id: String?, medName: String?): Reminder? {
        val rems = repository.reminders.value
        if (!id.isNullOrBlank()) {
            rems.find { it.id == id }?.let { return it }
        }
        val clean = medName?.trim()?.lowercase(Locale.ROOT) ?: return null
        return rems.find { it.medicineName.lowercase(Locale.ROOT) == clean }
            ?: rems.find { it.medicineName.lowercase(Locale.ROOT).contains(clean) || clean.contains(it.medicineName.lowercase(Locale.ROOT)) }
    }

    private fun findPatient(id: String?, name: String?): Patient? {
        val pats = repository.patients.value
        if (!id.isNullOrBlank()) {
            pats.find { it.id == id }?.let { return it }
        }
        val clean = name?.trim()?.lowercase(Locale.ROOT) ?: return null
        return pats.find { it.name.lowercase(Locale.ROOT) == clean }
            ?: pats.find { it.name.lowercase(Locale.ROOT).contains(clean) || clean.contains(it.name.lowercase(Locale.ROOT)) }
    }

    companion object {
        fun resolveHonorific(gender: String?): String = when (gender?.trim()?.lowercase(Locale.ROOT)) {
            "female", "f", "woman" -> "Nyabo"
            "male", "m", "man" -> "Ssebo"
            else -> ""
        }

        fun resolveInternalComposeRoute(rawHref: String, label: String = ""): String? {
            var clean = rawHref.trim()
                .replace(Regex("^https?://[^/]+", RegexOption.IGNORE_CASE), "")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
                .lowercase(Locale.ROOT)
            if (!clean.startsWith("/") && clean.isNotEmpty()) clean = "/$clean"

            return when (clean) {
                "/", "/dashboard", "/home", "/main", "/index" -> "dashboard"
                "/medications", "/medication", "/meds", "/medicine", "/medicines", "/cabinet", "/my-medications", "/prescriptions" -> "medications"
                "/medvault", "/med-vault", "/vault", "/stock", "/inventory", "/pills", "/refill", "/refills" -> "medvault"
                "/reminders", "/reminder", "/alarms", "/alarm", "/schedule", "/schedules" -> "reminders"
                "/reminders/new", "/reminder/new", "/new-reminder", "/add-reminder", "/create-reminder" -> "add_reminder"
                "/history", "/logs", "/dose-history", "/dose-logs", "/adherence", "/streak" -> "history"
                "/interactions", "/interaction", "/safety", "/drug-interactions", "/food-interactions" -> "interactions"
                "/family", "/family-hub", "/clients", "/patients", "/dependents", "/profiles" -> "family"
                "/wellness", "/wellness-hub", "/symptoms", "/mood", "/vitality", "/meal-journal" -> "wellness"
                "/travel", "/travel-companion", "/trip", "/flight", "/timezone" -> "travel"
                "/report", "/reports", "/care-report", "/doctor-report", "/pdf", "/export" -> "report"
                "/scan", "/scanner", "/scan-pill", "/camera", "/ocr" -> "scan"
                "/pharmacies", "/pharmacy", "/nda", "/locator" -> "pharmacies"
                "/settings", "/profile", "/preferences", "/account" -> "settings"
                "/results" -> "results"
                else -> {
                    val combined = "$clean ${label.lowercase(Locale.ROOT)}"
                    when {
                        combined.contains("vault") || combined.contains("stock") -> "medvault"
                        combined.contains("medication") || combined.contains("cabinet") -> "medications"
                        combined.contains("remind") || combined.contains("alarm") -> "reminders"
                        combined.contains("interact") -> "interactions"
                        combined.contains("pharmac") -> "pharmacies"
                        combined.contains("family") || combined.contains("dependent") -> "family"
                        combined.contains("wellness") || combined.contains("mood") -> "wellness"
                        combined.contains("travel") -> "travel"
                        combined.contains("report") -> "report"
                        combined.contains("history") -> "history"
                        combined.contains("setting") -> "settings"
                        else -> null
                    }
                }
            }
        }

        private fun normalizeDisplayText(raw: String): String =
            raw.replace(Regex("(^|[^/\\w@.-])Dawa-Lens\\b"), "$1Dawa Lens").trim()

        private fun scrubOutboundPii(text: String): String =
            text.replace(Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"), "[REDACTED_EMAIL]")
                .replace(Regex("\\+?256\\s?\\d{3}\\s?\\d{3}\\s?\\d{3}|\\b07\\d{8}\\b"), "[REDACTED_PHONE]")

        private fun containsEmergencyRedFlag(text: String): Boolean =
            Regex(
                "\\b(chest pain|trouble breathing|can't breathe|shortness of breath|overdose|took too many|seizure|unconscious|fainted|severe bleeding|throat swelling|anaphylaxis|suicid|kill myself|end my life|self[- ]harm|omusaayi|okussa|okuzirika|damu|kupumua|kuzimia)\\b",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(text)

        private fun userRequestedReminder(text: String): Boolean =
            Regex("\\b(remind|reminder|alarm|schedule|notify|alert me|every day at|twice daily)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

        private fun claimsPastTenseMutation(text: String): Boolean =
            Regex("\\b(i've|i have|added|logged|created|updated|removed|deleted|scheduled|recorded|refilled|discontinued)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

        private fun isInformationalQuestion(text: String): Boolean =
            Regex("\\b(side effects?|what is|what are|can i take|should i take|how do i|interact|does)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

        private fun normalizeTimeStr(raw: String): String {
            val clean = raw.lowercase(Locale.ROOT).trim()
            if (clean.contains("twice") || clean.contains("2x") || clean.contains("two times")) return "08:00,20:00"
            if (clean.contains("three times") || clean.contains("thrice") || clean.contains("3x")) return "08:00,16:00,00:00"
            if (clean.contains("four times") || clean.contains("4x")) return "08:00,14:00,20:00,02:00"

            return clean.split(",").joinToString(",") { token ->
                val t = token.trim()
                val m12 = Regex("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)$").find(t)
                if (m12 != null) {
                    var h = m12.groupValues[1].toInt()
                    val mins = m12.groupValues[2].ifEmpty { "00" }
                    val ampm = m12.groupValues[3]
                    if (ampm == "pm" && h < 12) h += 12
                    if (ampm == "am" && h == 12) h = 0
                    return@joinToString "%02d:%s".format(Locale.US, h, mins)
                }
                val m24 = Regex("^(\\d{1,2})(?::(\\d{2}))?$").find(t)
                if (m24 != null) {
                    val h = m24.groupValues[1].toInt().coerceIn(0, 23)
                    val mins = m24.groupValues[2].ifEmpty { "00" }
                    return@joinToString "%02d:%s".format(Locale.US, h, mins)
                }
                when {
                    t.contains("morning") || t.contains("breakfast") -> "08:00"
                    t.contains("noon") || t.contains("lunch") || t.contains("afternoon") -> "13:00"
                    t.contains("evening") || t.contains("dinner") -> "18:00"
                    t.contains("night") || t.contains("bedtime") -> "21:00"
                    else -> "08:00"
                }
            }
        }

        private fun distributeTimes(startTime: String, count: Int): List<String> {
            if (count <= 1) return listOf(startTime)
            val parts = startTime.split(":")
            val baseHour = parts.getOrNull(0)?.toIntOrNull() ?: 8
            val baseMin = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val stepHours = (24 / count).coerceAtLeast(1)
            return (0 until count).map { idx ->
                val h = (baseHour + idx * stepHours) % 24
                "%02d:%02d".format(Locale.US, h, baseMin)
            }
        }

        private fun normalizeScale(el: JsonElement?, isMood: Boolean): Int {
            val prim = el as? JsonPrimitive ?: return 3
            prim.intOrNull?.let { return it.coerceIn(1, 5) }
            val s = prim.content.lowercase(Locale.ROOT)
            return if (isMood) {
                when {
                    s.contains("great") || s.contains("ecstatic") -> 5
                    s.contains("good") || s.contains("happy") -> 4
                    s.contains("okay") || s.contains("fine") -> 3
                    s.contains("meh") || s.contains("bad") || s.contains("stress") -> 2
                    s.contains("low") || s.contains("terrible") -> 1
                    else -> 3
                }
            } else {
                when {
                    s.contains("full") || s.contains("100") -> 5
                    s.contains("high") || s.contains("strong") -> 4
                    s.contains("moderate") || s.contains("normal") -> 3
                    s.contains("low") || s.contains("tired") -> 2
                    s.contains("drain") || s.contains("exhaust") -> 1
                    else -> 3
                }
            }
        }
    }
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() && it != "null" }

private fun JsonObject.dbl(key: String): Double? =
    (this[key] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull
