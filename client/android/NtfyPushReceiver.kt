package com.core1657.fcmntfy

import android.util.Base64
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemoteMessage(
    val from: String?,
    val to: String?,
    val data: Map<String, String>,
    val notification: Notification?
) {
    data class Notification(val title: String?, val body: String?)
}

class NtfyPushClient(
    private val ntfyBaseUrl: String = "https://ntfy.sh",
    private val ntfyToken: String = ""
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun generateFakeFcmToken(): String {
        return "mock_device_token_" + System.currentTimeMillis()
    }

    private fun mapToNtfyTopic(fcmToken: String): String {
        val clean = fcmToken.replace(Regex("^/topics/"), "")
        return Base64.encodeToString(
            clean.toByteArray(),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun subscribe(token: String, onMessage: (RemoteMessage) -> Unit) {
        val topic = mapToNtfyTopic(token)

        scope.launch {
            var retryDelay = 2000L

            while (isActive) {
                try {
                    connectSse(topic, onMessage)
                    retryDelay = 2000L
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("SSE error: ${e.message}")
                }

                delay(retryDelay)
                retryDelay = (retryDelay * 2).coerceAtMost(60000L)
            }
        }
    }

    private suspend fun connectSse(
        topic: String,
        onMessage: (RemoteMessage) -> Unit
    ) = suspendCancellableCoroutine<Unit> { cont ->
        val reqBuilder = Request.Builder()
            .url("$ntfyBaseUrl/$topic/sse")

        if (ntfyToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $ntfyToken")
        }

        val factory = EventSources.createFactory(client)

        val eventSource = factory.create(
            reqBuilder.build(),
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String
                ) {
                    try {
                        val json = JSONObject(data)
                        val messageStr = json.optString("message", "")

                        var title = ""
                        var body = messageStr
                        val dataMap = mutableMapOf<String, String>()

                        try {
                            val payload = JSONObject(messageStr)
                            title = payload.optString("title", "")
                            body = payload.optString("body", "")
                            val fcmData = payload.optJSONObject("data")
                            fcmData?.keys()?.forEach { key ->
                                dataMap[key] = fcmData.optString(key)
                            }
                        } catch (_: Exception) {
                            title = json.optString("title", "")
                        }

                        onMessage(
                            RemoteMessage(
                                from = "ntfy_bridge",
                                to = topic,
                                data = dataMap,
                                notification = RemoteMessage.Notification(title, body)
                            )
                        )
                    } catch (e: Exception) {
                        println("Parse error: ${e.message}")
                    }
                }

                override fun onFailure(
                    eventSource: EventSource,
                    t: Throwable?,
                    response: Response?
                ) {
                    if (cont.isActive) {
                        cont.resumeWithException(t ?: Exception("SSE failed"))
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        )

        cont.invokeOnCancellation {
            eventSource.cancel()
        }
    }
}
