package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DayEvent
import com.example.data.DayExpense
import com.example.data.DayNote
import com.example.data.DayTask
import com.example.ui.DateFormatUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "DaygoAssistantVM"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

data class DailyPlanResult(
    val focusSummary: String,
    val topPriorities: List<String>,
    val budgetTip: String
)

sealed interface DailyPlanUiState {
    data object Idle : DailyPlanUiState
    data object Loading : DailyPlanUiState
    data class Success(val plan: DailyPlanResult) : DailyPlanUiState
    data class Error(val message: String) : DailyPlanUiState
}

data class AssistantUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val errorMessage: String? = null,
    val planState: DailyPlanUiState = DailyPlanUiState.Idle
)

data class DaygoContextSnapshot(
    val userName: String,
    val currencySymbol: String,
    val monthlyBudget: Double,
    val tasks: List<DayTask>,
    val notes: List<DayNote>,
    val expenses: List<DayExpense>,
    val events: List<DayEvent>
)

class DaygoAssistantViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private val conversationHistory = mutableListOf<Content>()

    private val systemPromptContent by lazy {
        content {
            text(
                "You are DAYGO Assistant, a friendly, concise, and practical personal productivity companion " +
                    "inside the DAYGO Android app. Help the user plan their day, prioritize tasks, draft notes, " +
                    "review expenses and budgets, and prepare for upcoming events. Keep responses clear, well-structured, " +
                    "and easy to read on a phone screen. When referencing currency, use the symbol provided in the user context."
            )
        }
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptContent
        )

    private val primaryChatModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low.
        createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val dailyPlanSchema = Schema.obj(
        properties = mapOf(
            "focusSummary" to Schema.string(description = "One motivating 1-2 sentence summary for today"),
            "topPriorities" to Schema.array(
                items = Schema.string(),
                description = "Up to 3 concise actionable priorities for today"
            ),
            "budgetTip" to Schema.string(description = "One short, practical tip based on expenses and budget")
        )
    )

    private fun createPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dailyPlanSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptContent
        )

    private val primaryPlanModel by lazy {
        createPlanModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackPlanModel by lazy {
        createPlanModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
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

    private fun buildContextText(snapshot: DaygoContextSnapshot): String {
        val today = DateFormatUtils.todayIso()
        val pendingTasks = snapshot.tasks.filterNot { it.completed }
        val completedCount = snapshot.tasks.count { it.completed }
        val totalSpent = snapshot.expenses.sumOf { it.amount }
        val todayEvents = snapshot.events.filter { it.date == today }

        return buildString {
            appendLine("[DAYGO Context for ${DateFormatUtils.displayFullDate(today)}]")
            appendLine("User: ${snapshot.userName.ifBlank { "Friend" }}")
            appendLine("Tasks: $completedCount completed, ${pendingTasks.size} pending")
            if (pendingTasks.isNotEmpty()) {
                appendLine("Pending tasks: ${pendingTasks.take(10).joinToString("; ") { "${it.title} (${it.priority})" }}")
            }
            appendLine("Expenses total: ${DateFormatUtils.formatCurrency(totalSpent, snapshot.currencySymbol)} across ${snapshot.expenses.size} entries")
            if (snapshot.monthlyBudget > 0.0) {
                appendLine("Monthly budget: ${DateFormatUtils.formatCurrency(snapshot.monthlyBudget, snapshot.currencySymbol)}")
            }
            if (snapshot.expenses.isNotEmpty()) {
                appendLine("Recent expenses: ${snapshot.expenses.take(6).joinToString("; ") { "${it.title} ${DateFormatUtils.formatCurrency(it.amount, snapshot.currencySymbol)} (${it.category})" }}")
            }
            appendLine("Notes saved: ${snapshot.notes.size}")
            if (todayEvents.isNotEmpty()) {
                appendLine("Today's events: ${todayEvents.joinToString("; ") { if (it.time.isNotBlank()) "${it.title} at ${it.time}" else it.title }}")
            } else {
                appendLine("Today's events: none scheduled")
            }
        }
    }

    fun sendMessage(userText: String, snapshot: DaygoContextSnapshot) {
        val prompt = userText.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return

        val userMsg = ChatMessage(isUser = true, text = prompt)
        val placeholderAiId = System.nanoTime() + 1L
        val placeholderMsg = ChatMessage(id = placeholderAiId, isUser = false, text = "", isStreaming = true)

        _uiState.update {
            it.copy(
                messages = it.messages + userMsg + placeholderMsg,
                isGenerating = true,
                errorMessage = null
            )
        }

        val fullPrompt = if (conversationHistory.isEmpty()) {
            "${buildContextText(snapshot)}\nUser question: $prompt"
        } else {
            prompt
        }

        viewModelScope.launch {
            try {
                val replyText = runWithFallback(
                    primary = primaryChatModel,
                    fallback = fallbackChatModel
                ) { model ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val buffer = StringBuilder()
                    chat.sendMessageStream(fullPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val updated = buffer.toString()
                            _uiState.update { state ->
                                state.copy(
                                    messages = state.messages.map { msg ->
                                        if (msg.id == placeholderAiId) {
                                            msg.copy(text = updated, isStreaming = true)
                                        } else msg
                                    }
                                )
                            }
                        }
                    }
                    buffer.toString()
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(fullPrompt) })
                    conversationHistory.add(content("model") { text(replyText) })
                    _uiState.update { state ->
                        state.copy(
                            isGenerating = false,
                            messages = state.messages.map { msg ->
                                if (msg.id == placeholderAiId) {
                                    msg.copy(text = replyText, isStreaming = false)
                                } else msg
                            }
                        )
                    }
                } else {
                    removeMessageAndSetError(placeholderAiId, "Gemini returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out after fallback attempt", e)
                removeMessageAndSetError(placeholderAiId, "Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI chat generation failed", e)
                removeMessageAndSetError(
                    placeholderAiId,
                    e.localizedMessage ?: "Failed to connect to Gemini AI."
                )
            }
        }
    }

    private fun removeMessageAndSetError(messageId: Long, error: String) {
        _uiState.update { state ->
            state.copy(
                isGenerating = false,
                messages = state.messages.filterNot { it.id == messageId },
                errorMessage = error
            )
        }
    }

    fun generateDailyPlan(snapshot: DaygoContextSnapshot) {
        if (_uiState.value.planState is DailyPlanUiState.Loading) return

        _uiState.update { it.copy(planState = DailyPlanUiState.Loading) }

        val prompt = buildString {
            appendLine(buildContextText(snapshot))
            appendLine("Create a concise daily plan JSON with focusSummary, topPriorities (up to 3 short action items), and budgetTip.")
        }

        viewModelScope.launch {
            try {
                val jsonString = runWithFallback(
                    primary = primaryPlanModel,
                    fallback = fallbackPlanModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _uiState.update {
                        it.copy(planState = DailyPlanUiState.Error("Gemini returned an empty daily plan."))
                    }
                    return@launch
                }

                val json = JSONObject(jsonString)
                val summary = json.optString("focusSummary", "Stay focused on your top priorities today.")
                val prioritiesArray = json.optJSONArray("topPriorities")
                val priorities = if (prioritiesArray != null) {
                    (0 until prioritiesArray.length()).mapNotNull { idx ->
                        prioritiesArray.optString(idx).takeIf { it.isNotBlank() }
                    }
                } else emptyList()
                val budgetTip = json.optString("budgetTip", "Track every expense to stay mindful of your budget.")

                _uiState.update {
                    it.copy(
                        planState = DailyPlanUiState.Success(
                            DailyPlanResult(
                                focusSummary = summary,
                                topPriorities = priorities,
                                budgetTip = budgetTip
                            )
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Daily plan timed out after fallback attempt", e)
                _uiState.update {
                    it.copy(planState = DailyPlanUiState.Error("Plan generation timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate daily plan", e)
                _uiState.update {
                    it.copy(
                        planState = DailyPlanUiState.Error(
                            e.localizedMessage ?: "Failed to generate daily plan."
                        )
                    )
                }
            }
        }
    }

    fun clearChat() {
        conversationHistory.clear()
        _uiState.update { it.copy(messages = emptyList(), errorMessage = null, isGenerating = false) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
