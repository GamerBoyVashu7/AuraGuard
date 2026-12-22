package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class AiAdvisorViewModel : ViewModel() {

    private val systemPrompt: Content = content {
        text(
            "You are the AuraGuard AI Security Advisor embedded inside a family anti-theft & lost-phone recovery Android app. " +
                "Provide actionable, calm, privacy-respecting cybersecurity and physical device recovery advice. " +
                "When asked about stolen/lost phone steps, nearby police stations, carrier support, or current Android security threats, " +
                "ground your guidance with Google Search results and concrete location context if coordinates are provided. " +
                "Never suggest bypassing OS security or covert surveillance."
        )
    }

    private val primarySearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch())
        )
    }

    private val fallbackSearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch())
        )
    }

    private val deepThinkingModel: GenerativeModel by lazy {
        // High thinking mode per configuration: gemini-4-carbon with ThinkingLevel.HIGH and no maxOutputTokens
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt,
            tools = listOf(Tool.googleSearch())
        )
    }

    private val _uiState = MutableStateFlow<AiAdvisorUiState>(AiAdvisorUiState.Idle)
    val uiState: StateFlow<AiAdvisorUiState> = _uiState.asStateFlow()

    fun askSecurityAdvisor(
        userQuery: String,
        dashboardContext: String,
        useDeepThinking: Boolean
    ) {
        if (userQuery.isBlank()) return
        viewModelScope.launch {
            _uiState.value = AiAdvisorUiState.Loading
            val fullPrompt = buildString {
                appendLine("Family Security Telemetry Context:")
                appendLine(dashboardContext)
                appendLine()
                appendLine("User Request:")
                appendLine(userQuery.trim())
            }

            try {
                if (useDeepThinking) {
                    val text = runWithFallback(
                        primary = deepThinkingModel,
                        fallback = primarySearchModel,
                        primaryLabel = "gemini-4-carbon (High Thinking)",
                        fallbackLabel = "gemini-4-hydrogen"
                    ) { model, label ->
                        streamResponse(model, label, fullPrompt)
                    }
                    emitFinal(text.first, text.second, text.third)
                } else {
                    val text = runWithFallback(
                        primary = primarySearchModel,
                        fallback = fallbackSearchModel,
                        primaryLabel = "gemini-4-hydrogen",
                        fallbackLabel = "gemini-3.5-flash-lite"
                    ) { model, label ->
                        streamResponse(model, label, fullPrompt)
                    }
                    emitFinal(text.first, text.second, text.third)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Security Advisor timed out", e)
                _uiState.value = AiAdvisorUiState.Error("Security analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Security Advisor failed", e)
                _uiState.value = AiAdvisorUiState.Error(e.localizedMessage ?: "Security analysis failed.")
            }
        }
    }

    private suspend fun streamResponse(
        model: GenerativeModel,
        label: String,
        prompt: String
    ): Triple<String, String, List<String>> {
        val accumulated = StringBuilder()
        val queries = linkedSetOf<String>()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                _uiState.value = AiAdvisorUiState.Streaming(accumulated.toString(), label)
            }
            chunk.candidates.firstOrNull()?.groundingMetadata?.webSearchQueries?.let {
                queries.addAll(it)
            }
        }
        return Triple(accumulated.toString(), label, queries.toList())
    }

    private fun emitFinal(text: String, modelLabel: String, queries: List<String>) {
        if (text.isNotBlank()) {
            _uiState.value = AiAdvisorUiState.Success(text, modelLabel, queries)
        } else {
            _uiState.value = AiAdvisorUiState.Error("Advisor returned an empty response.")
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryLabel: String,
        fallbackLabel: String,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryLabel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryLabel timed out; failing over to $fallbackLabel", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "$primaryLabel hit transient error; failing over to $fallbackLabel", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackLabel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private companion object {
        const val TAG = "AiAdvisorVM"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
