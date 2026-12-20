package com.averyanov.svitloonline.data.network

import com.averyanov.svitloonline.data.model.EmergencyMode
import com.averyanov.svitloonline.data.model.SchedulePayload
import com.averyanov.svitloonline.data.model.TimeInterval
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

@Serializable
data class GeminiScheduleResponse(
    val queue: String = "1.1",
    val emergencyActive: Boolean = false,
    val emergencyType: String = "NONE",
    val emergencyMessage: String = "",
    val intervals: List<TimeInterval> = emptyList()
)

/**
 * Резервне отримання графіка через безкоштовний Google Gemini API (free-tier моделі).
 * Ключ зберігається виключно локально в EncryptedSharedPreferences.
 */
class GeminiFallbackDataSource {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
    }

    // Моделі безкоштовного тарифу Google AI Studio
    private val freeTierModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash"
    )

    suspend fun fetchForAddress(
        apiKey: String,
        city: String,
        street: String,
        house: String,
        fallbackQueue: String
    ): Result<Pair<String, SchedulePayload>> = withContext(Dispatchers.IO) {
        var lastException: Throwable? = null
        for (model in freeTierModels) {
            val attempt = runCatching {
                callModel(model, apiKey, city, street, house, fallbackQueue)
            }
            if (attempt.isSuccess) {
                return@withContext attempt
            }
            lastException = attempt.exceptionOrNull()
        }
        Result.failure(lastException ?: IllegalStateException("Gemini API не відповів"))
    }

    private fun callModel(
        model: String,
        apiKey: String,
        city: String,
        street: String,
        house: String,
        fallbackQueue: String
    ): Pair<String, SchedulePayload> {
        val today = LocalDate.now().toString()
        val prompt = """
            Знайди актуальний графік погодинних відключень світла (Полтаваобленерго) на $today
            для адреси: м. $city, $street, буд. $house (резервна черга: $fallbackQueue).
            Поверни ТІЛЬКИ валідний JSON без markdown-обгорток у такому форматі:
            {
              "queue": "1.1",
              "emergencyActive": false,
              "emergencyType": "NONE",
              "emergencyMessage": "",
              "intervals": [
                {"start": "00:00", "end": "04:00", "state": "on"},
                {"start": "04:00", "end": "08:00", "state": "off"}
              ]
            }
            Інтервали повинні покривати добу від 00:00 до 24:00, state: "on", "off" або "possible".
        """.trimIndent()

        val root = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }

        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(root.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("Gemini ($model) HTTP ${response.code}: $bodyStr")
            }

            val respJson = JSONObject(bodyStr)
            val text = respJson
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            val cleanedJson = extractJsonObject(text)
            val parsed = json.decodeFromString<GeminiScheduleResponse>(cleanedJson)
            val resolvedQueue = parsed.queue.ifBlank { fallbackQueue }

            val payload = SchedulePayload(
                region = "poltava",
                regionName = "Полтаваобленерго (Gemini)",
                date = today,
                updatedAt = OffsetDateTime.now().toString(),
                sourceStatus = "ok",
                emergencyMode = EmergencyMode(
                    active = parsed.emergencyActive,
                    type = parsed.emergencyType,
                    message = parsed.emergencyMessage
                ),
                queues = mapOf(resolvedQueue to parsed.intervals)
            )
            return resolvedQueue to payload
        }
    }

    private fun extractJsonObject(raw: String): String {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1)
        }
        return raw.trim()
    }
}
