package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface SseStreamEvent {
    data object Connected : SseStreamEvent
    data class Message(val event: String, val data: String) : SseStreamEvent
    data class Disconnected(val reason: String) : SseStreamEvent
}

class SseClient {
    private val streamingClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // infinite read timeout for SSE
        .retryOnConnectionFailure(true)
        .build()

    fun observeEvents(baseUrl: String): Flow<SseStreamEvent> = flow {
        val cleanBase = baseUrl.trimEnd('/')
        val url = "$cleanBase/api/events"
        var backoffMs = 2_000L

        while (currentCoroutineContext().isActive) {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .build()

            val call = streamingClient.newCall(request)
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        emit(SseStreamEvent.Disconnected("HTTP ${response.code}"))
                    } else {
                        backoffMs = 2_000L
                        emit(SseStreamEvent.Connected)
                        val source = response.body?.source()
                        if (source != null) {
                            var currentEvent = "message"
                            val dataBuilder = StringBuilder()

                            while (currentCoroutineContext().isActive && !source.exhausted()) {
                                val line = source.readUtf8Line() ?: break
                                when {
                                    line.startsWith(":") -> {
                                        // heartbeat comment, ignore
                                    }
                                    line.startsWith("event:") -> {
                                        currentEvent = line.removePrefix("event:").trim()
                                    }
                                    line.startsWith("data:") -> {
                                        if (dataBuilder.isNotEmpty()) dataBuilder.append('\n')
                                        dataBuilder.append(line.removePrefix("data:").trim())
                                    }
                                    line.isEmpty() -> {
                                        if (dataBuilder.isNotEmpty()) {
                                            emit(SseStreamEvent.Message(currentEvent, dataBuilder.toString()))
                                            dataBuilder.clear()
                                            currentEvent = "message"
                                        }
                                    }
                                }
                            }
                        }
                        emit(SseStreamEvent.Disconnected("Stream closed"))
                    }
                }
            } catch (e: IOException) {
                emit(SseStreamEvent.Disconnected(e.message ?: "Connection failed"))
            } catch (e: Exception) {
                if (!currentCoroutineContext().isActive) throw e
                emit(SseStreamEvent.Disconnected(e.message ?: "Stream error"))
            } finally {
                call.cancel()
            }

            if (currentCoroutineContext().isActive) {
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(12_000L)
            }
        }
    }.flowOn(Dispatchers.IO)
}
