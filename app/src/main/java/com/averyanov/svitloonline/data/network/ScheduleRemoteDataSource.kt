package com.averyanov.svitloonline.data.network

import com.averyanov.svitloonline.BuildConfig
import com.averyanov.svitloonline.data.model.SchedulePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class ScheduleRemoteDataSource {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val scheduleUrl =
        "https://raw.githubusercontent.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/main/data/schedule.json"

    suspend fun fetchSchedule(): Result<SchedulePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(scheduleUrl)
                .header("Cache-Control", "no-cache")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: не вдалося завантажити schedule.json")
                }
                val body = response.body?.string() ?: error("Порожня відповідь сервера")
                val payload = json.decodeFromString<SchedulePayload>(body)
                if (payload.sourceStatus.equals("error", ignoreCase = true)) {
                    error(payload.lastError.ifBlank { "Джерело на GitHub повідомило про помилку" })
                }
                payload
            }
        }
    }
}
