package ai.gamecloner

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal class MultiplayerRoomClient(
    private val url: String,
    private val token: String,
    private var onEvent: (String) -> Unit,
    private val onDisconnected: (String) -> Unit
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile private var socket: WebSocket? = null
    @Volatile private var connected = false

    fun setEventListener(listener: (String) -> Unit) {
        onEvent = listener
    }

    fun connect() {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                connected = true
                onEvent("Odaya bağlandın")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    when (json.optString("type")) {
                        "presence" -> onEvent("Odada oyuncu: ${json.optInt("players")}")
                        "chat" -> onEvent("Mesaj: ${json.optString("text")}")
                        "state" -> onEvent("Oyuncu dünyası güncellendi")
                        "error" -> onEvent("Sunucu: ${json.optString("message")}")
                        else -> onEvent("Sunucudan yeni bilgi")
                    }
                }.onFailure { onEvent("Sunucu mesajı okunamadı") }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connected = false
                onDisconnected("Oda bağlantı hatası: ${t.message ?: "bağlantı kurulamadı"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                connected = false
                onDisconnected("Odadan ayrıldın")
            }
        })
    }

    fun sendChat(message: String): Boolean {
        if (!connected || message.isBlank() || message.length > 300) return false
        return socket?.send(
            JSONObject().put("type", "chat").put("text", message).toString()
        ) ?: false
    }

    fun close() {
        connected = false
        socket?.close(1000, "Player left room")
        socket = null
        http.dispatcher.executorService.shutdown()
    }
}
