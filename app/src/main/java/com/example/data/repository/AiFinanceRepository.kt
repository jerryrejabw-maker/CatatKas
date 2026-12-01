package com.example.data.repository

import android.util.Log
import com.example.data.model.AiEvaluationResult
import com.example.data.model.AutoCategorySuggestion
import com.example.data.model.ChatMessage
import com.example.data.model.FinanceCategories
import com.example.data.model.TransactionType
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

import com.google.firebase.ai.type.thinkingConfig
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "AiFinanceRepo"

class AiFinanceRepository {

    private val classificationCache = ConcurrentHashMap<String, AutoCategorySuggestion>()

    private val categorizationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "type" to Schema.enumeration(
                    values = listOf("EXPENSE", "INCOME"),
                    description = "EXPENSE atau INCOME"
                ),
                "category" to Schema.string(
                    description = "Kategori persis dari daftar"
                ),
                "paymentMethod" to Schema.string(
                    description = "Metode pembayaran jika eksplisit",
                    nullable = true
                )
            ),
            optionalProperties = listOf("paymentMethod")
        )
    }

    private val categorizationSystemInstruction by lazy {
        content {
            text(
                "Klasifikasikan catatan keuangan Indonesia ke JSON. " +
                    "EXPENSE: ${FinanceCategories.expenseCategories.joinToString("|")}. " +
                    "INCOME: ${FinanceCategories.incomeCategories.joinToString("|")}. " +
                    "paymentMethod (opsional): ${FinanceCategories.paymentMethods.joinToString("|")}."
            )
        }
    }

    private val categorizationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = categorizationSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = categorizationSchema
                temperature = 0.0f
                topK = 1
                maxOutputTokens = 64
                thinkingConfig = thinkingConfig {
                    thinkingBudget = 0
                }
            }
        )
    }

    private val evaluationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "healthScore" to Schema.integer(
                    description = "Skor kesehatan keuangan bulanan dari 0 sampai 100"
                ),
                "headline" to Schema.string(
                    description = "Judul singkat kondisi keuangan bulan ini dalam Bahasa Indonesia"
                ),
                "summary" to Schema.string(
                    description = "Ringkasan evaluasi 2-3 kalimat berdasarkan angka nyata"
                ),
                "leakageHighlights" to Schema.array(
                    items = Schema.string(),
                    description = "Maksimal 3 temuan kebocoran atau kenaikan pengeluaran dibanding bulan lalu"
                ),
                "savingTips" to Schema.array(
                    items = Schema.string(),
                    description = "Maksimal 3 langkah penghematan konkret dengan nominal Rupiah"
                )
            )
        )
    }

    private val evaluationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = evaluationSchema
            }
        )
    }

    fun getCachedClassification(note: String): AutoCategorySuggestion? {
        val key = note.trim().lowercase()
        if (key.length < 2) return null
        return classificationCache[key]?.copy(sourceLabel = "Instan • Cache AI")
    }

    suspend fun classifyTransaction(note: String, amount: Long?): Result<AutoCategorySuggestion> {
        return try {
            val cleanNote = note.trim()
            require(cleanNote.isNotEmpty()) { "Masukkan catatan transaksi terlebih dahulu agar AI dapat mendeteksi." }

            val cacheKey = cleanNote.lowercase()
            classificationCache[cacheKey]?.let { cached ->
                return Result.success(cached.copy(sourceLabel = "Instan • Cache AI"))
            }

            val prompt = if (amount != null && amount > 0L) {
                "$cleanNote (Rp$amount)"
            } else {
                cleanNote
            }

            val response = withTimeout(30_000L) {
                categorizationModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("Gemini AI mengembalikan respons kosong.")
            val json = JSONObject(jsonText)
            val txType = TransactionType.fromRaw(json.optString("type", "EXPENSE"))
            val validList = if (txType == TransactionType.INCOME) {
                FinanceCategories.incomeCategories
            } else {
                FinanceCategories.expenseCategories
            }
            val rawCategory = json.optString("category", "Lainnya")
            val matchedCategory = validList.firstOrNull { it.equals(rawCategory, ignoreCase = true) } ?: "Lainnya"
            val rawPayment = if (json.isNull("paymentMethod")) null else json.optString("paymentMethod")
            val matchedPayment = FinanceCategories.paymentMethods.firstOrNull {
                it.equals(rawPayment, ignoreCase = true)
            }

            val suggestion = AutoCategorySuggestion(
                type = txType,
                category = matchedCategory,
                paymentMethod = matchedPayment,
                sourceLabel = "Deteksi Gemini AI"
            )
            if (classificationCache.size >= 150) {
                classificationCache.clear()
            }
            classificationCache[cacheKey] = suggestion

            Result.success(suggestion)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Transaction classification timed out", e)
            Result.failure(Exception("Deteksi AI melebihi batas waktu. Silakan coba lagi atau pilih kategori manual."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Transaction classification failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Gagal mendeteksi kategori dengan Gemini AI."))
        }
    }

    suspend fun evaluateMonthlyFinances(financialContext: String): Result<AiEvaluationResult> {
        return try {
            val prompt = buildString {
                appendLine("Anda adalah konsultan keuangan pribadi berbahasa Indonesia yang objektif dan suportif.")
                appendLine("Analisis data keuangan aktual berikut dan berikan evaluasi terstruktur:")
                appendLine()
                appendLine(financialContext)
                appendLine()
                appendLine("Gunakan angka Rupiah nyata dari data di atas. Jika pengeluaran bulan ini lebih kecil dari bulan lalu, apresiasi penghematan tersebut.")
            }

            val response = withTimeout(60_000L) {
                evaluationModel.generateContent(prompt)
            }
            val jsonText = response.text
                ?: throw IllegalStateException("Gemini AI mengembalikan evaluasi kosong.")
            val json = JSONObject(jsonText)
            val score = json.optInt("healthScore", 70).coerceIn(0, 100)
            val headline = json.optString("headline", "Ringkasan Evaluasi Keuangan")
            val summary = json.optString("summary", "")
            val leakagesArr = json.optJSONArray("leakageHighlights")
            val leakages = if (leakagesArr != null) {
                (0 until leakagesArr.length()).mapNotNull { idx ->
                    leakagesArr.optString(idx).takeIf { it.isNotBlank() }
                }
            } else emptyList()
            val tipsArr = json.optJSONArray("savingTips")
            val tips = if (tipsArr != null) {
                (0 until tipsArr.length()).mapNotNull { idx ->
                    tipsArr.optString(idx).takeIf { it.isNotBlank() }
                }
            } else emptyList()

            Result.success(
                AiEvaluationResult(
                    healthScore = score,
                    headline = headline,
                    summary = summary,
                    leakageHighlights = leakages,
                    savingTips = tips
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Monthly evaluation timed out", e)
            Result.failure(Exception("Evaluasi AI kehabisan waktu (60 detik). Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Monthly evaluation failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Gagal melakukan evaluasi keuangan dengan Gemini AI."))
        }
    }

    fun streamFinanceChat(
        financialContext: String,
        history: List<ChatMessage>,
        userQuestion: String
    ): Flow<String> = flow {
        val systemText = buildString {
            appendLine("Anda adalah Asisten Keuangan CatatKas berbahasa Indonesia yang ramah, ringkas, dan akurat.")
            appendLine("Jawab pertanyaan pengguna HANYA berdasarkan data keuangan aktual berikut. Jika suatu data tidak ada, sampaikan secara jujur.")
            appendLine("Format angka Rupiah dengan rapi (contoh: Rp 250.000).")
            appendLine()
            appendLine("=== DATA KEUANGAN PENGGUNA ===")
            appendLine(financialContext)
        }

        val chatModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content { text(systemText) }
        )

        val contentHistory: List<Content> = history
            .filter { !it.isStreaming && it.text.isNotBlank() }
            .takeLast(12)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val requestContents = contentHistory + content(role = "user") {
            text(userQuestion)
        }

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            chatModel.generateContentStream(requestContents).collect { chunk ->
                val chunkText = chunk.text.orEmpty()
                if (chunkText.isNotEmpty()) {
                    accumulated.append(chunkText)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("Gemini AI tidak mengembalikan jawaban.")
        }
    }
}
