package com.example.data.repository

import android.util.Log
import com.example.data.model.AiDiscoveryItem
import com.google.firebase.Firebase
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

private const val TAG = "AiDiscoveryRepo"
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

data class AiDiscoveryResponse(
    val summary: String,
    val recommendations: List<AiDiscoveryItem>
)

class AiDiscoveryRepository {

    private val discoverySchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Brief 1-2 sentence concierge reply explaining the picks."),
            "recommendations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Official English or Japanese anime title"),
                        "mediaType" to Schema.string(description = "TV Series, Movie, OVA, or Special"),
                        "year" to Schema.integer(description = "Release year"),
                        "genres" to Schema.array(items = Schema.string(), description = "2 to 4 genre tags"),
                        "whyMatch" to Schema.string(description = "Concise 1-2 sentence reason this fits the user"),
                        "streamingInfo" to Schema.string(description = "Where to legally watch or latest status"),
                        "ratingEstimate" to Schema.string(description = "Score like 8.9/10")
                    )
                ),
                description = "4 to 6 real, accurate anime series or movies"
            )
        )
    )

    private val systemText = """
        You are DABBA TV AI, an expert anime discovery concierge inside the DABBA TV app created by Vamsi.
        Your job is to find real, verified anime series and movies across the entire anime world based on the user's request, mood, watch history, and watchlist.
        Always recommend accurate, existing titles with real release years, accurate genres, brief spoiler-free reasons, and legal streaming availability notes (e.g., Crunchyroll, Netflix, Disney+, Hulu, HiDive, theatrical/official sites).
        Never invent piracy sites or copyrighted unauthorized download mirrors.
        Keep summaries sleek, concise, and tailored to the user's taste.
    """.trimIndent()

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = discoverySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemText) }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemText) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun discoverAnime(
        userQuery: String,
        historyTitles: List<String>,
        watchlistTitles: List<String>,
        favoriteGenres: List<String>,
        onStreamingPreview: (Int) -> Unit = {}
    ): Result<AiDiscoveryResponse> {
        return try {
            val prompt = buildString {
                appendLine("User request: ${userQuery.trim()}")
                if (favoriteGenres.isNotEmpty()) {
                    appendLine("Preferred genres: ${favoriteGenres.joinToString(", ")}")
                }
                if (historyTitles.isNotEmpty()) {
                    appendLine("Recently watched history: ${historyTitles.take(10).joinToString(", ")}")
                }
                if (watchlistTitles.isNotEmpty()) {
                    appendLine("Already in watchlist (prefer fresh picks unless specifically asked): ${watchlistTitles.take(12).joinToString(", ")}")
                }
                appendLine("Return 5 standout real anime series or movies with accurate streaming platform notes.")
            }

            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text
                    if (!piece.isNullOrEmpty()) {
                        buffer.append(piece)
                        onStreamingPreview(buffer.length)
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response. Please try again."))
            }

            val parsed = parseDiscoveryJson(rawJson)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI discovery timed out", e)
            Result.failure(Exception("DABBA TV AI timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI discovery failed", e)
            val raw = e.localizedMessage.orEmpty()
            val friendly = when {
                raw.contains("App Check", ignoreCase = true) ||
                    raw.contains("403") ||
                    raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                    "Cloud Gemini AI requires Firebase App Check verification on this APK build. Use 'Search Live Catalog' below to discover anime right away."
                raw.contains("API key", ignoreCase = true) ||
                    raw.contains("PROJECT", ignoreCase = true) ||
                    raw.contains("placeholder", ignoreCase = true) ||
                    raw.contains("401") ||
                    raw.contains("400") ->
                    "Cloud Gemini AI is not linked to a live Firebase config in this APK. Add GOOGLE_SERVICES_JSON in GitHub Secrets and rebuild, or tap 'Search Live Catalog'."
                else -> raw.ifBlank { "DABBA TV AI could not reach the server. Please try again." }
            }
            Result.failure(Exception(friendly, e))
        }
    }

    private fun parseDiscoveryJson(rawJson: String): AiDiscoveryResponse {
        val json = JSONObject(rawJson)
        val summary = json.optString("summary", "Here are tailored anime picks for you.")
        val arr = json.optJSONArray("recommendations")
        val items = mutableListOf<AiDiscoveryItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val genresArr = obj.optJSONArray("genres")
                val genres = if (genresArr != null) {
                    (0 until genresArr.length()).mapNotNull { idx ->
                        genresArr.optString(idx).takeIf { it.isNotBlank() }
                    }
                } else emptyList()
                items += AiDiscoveryItem(
                    title = obj.optString("title", "Unknown Title"),
                    mediaType = obj.optString("mediaType", "TV Series"),
                    year = obj.optInt("year", 2024),
                    genres = genres,
                    whyMatch = obj.optString("whyMatch", "Matches your viewing taste."),
                    streamingInfo = obj.optString("streamingInfo", "Check official platforms"),
                    ratingEstimate = obj.optString("ratingEstimate", "8.5/10")
                )
            }
        }
        return AiDiscoveryResponse(summary = summary, recommendations = items)
    }
}
