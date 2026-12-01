package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AiEvaluationResult
import com.example.data.model.BillReminder
import com.example.data.model.ChatMessage
import com.example.data.model.MonthlyReport
import com.example.data.model.UiState
import com.example.data.repository.AiFinanceRepository
import com.example.domain.FinanceAnalyticsEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "AiAdvisorVM"

class AiAdvisorViewModel(
    private val aiRepository: AiFinanceRepository
) : ViewModel() {

    private val _evaluationState = MutableStateFlow<UiState<AiEvaluationResult>?>(null)
    val evaluationState: StateFlow<UiState<AiEvaluationResult>?> = _evaluationState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    fun evaluateMonthlyFinances(
        report: MonthlyReport,
        bills: List<BillReminder>,
        totalTransactionCount: Int
    ) {
        viewModelScope.launch {
            _evaluationState.value = UiState.Loading
            val contextText = FinanceAnalyticsEngine.buildAiContext(report, bills, totalTransactionCount)
            val result = aiRepository.evaluateMonthlyFinances(contextText)
            result.onSuccess { eval ->
                _evaluationState.value = UiState.Success(eval)
            }.onFailure { err ->
                _evaluationState.value = UiState.Error(
                    err.localizedMessage ?: "Gagal mengevaluasi pengeluaran dengan Gemini AI."
                )
            }
        }
    }

    fun sendChatMessage(
        question: String,
        report: MonthlyReport,
        bills: List<BillReminder>,
        totalTransactionCount: Int
    ) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty() || _isChatStreaming.value) return

        val priorHistory = _chatMessages.value
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = cleanQuestion
        )
        val aiMsgId = UUID.randomUUID().toString()
        val placeholderAi = ChatMessage(
            id = aiMsgId,
            isUser = false,
            text = "",
            isStreaming = true
        )

        _chatError.value = null
        _chatMessages.value = priorHistory + userMsg + placeholderAi
        _isChatStreaming.value = true

        viewModelScope.launch {
            try {
                val contextText = FinanceAnalyticsEngine.buildAiContext(report, bills, totalTransactionCount)
                aiRepository.streamFinanceChat(
                    financialContext = contextText,
                    history = priorHistory,
                    userQuestion = cleanQuestion
                ).collect { partial ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == aiMsgId) msg.copy(text = partial, isStreaming = true) else msg
                    }
                }
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat streaming timed out", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { if (it.id == aiMsgId) it.copy(isStreaming = false) else it }
                _chatError.value = "Waktu tanya jawab AI habis (60 detik). Silakan kirim ulang."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { if (it.id == aiMsgId) it.copy(isStreaming = false) else it }
                _chatError.value = e.localizedMessage ?: "Gagal terhubung ke Gemini AI."
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    fun clearChat() {
        if (_isChatStreaming.value) return
        _chatMessages.value = emptyList()
        _chatError.value = null
    }
}
