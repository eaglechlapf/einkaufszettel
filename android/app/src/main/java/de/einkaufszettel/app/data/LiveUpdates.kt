package de.einkaufszettel.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Keeps a WebSocket open while the app is in the foreground and emits
 * "something changed" events. Reconnects with backoff.
 */
class LiveUpdates(private val api: ApiClient, private val scope: CoroutineScope) {
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<LiveEvent> = _events

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var wanted = false
    private var backoffMs = 1000L
    private var hadConnection = false

    fun start() {
        if (wanted) return
        wanted = true
        connect()
    }

    fun stop() {
        wanted = false
        reconnectJob?.cancel()
        socket?.close(1000, null)
        socket = null
    }

    private fun connect() {
        if (!wanted || api.token == null || api.baseUrl.isBlank()) return
        val request = try {
            // token travels in the subprotocol header, never in the URL
            Request.Builder().url(api.webSocketUrl())
                .header("Sec-WebSocket-Protocol", "einkaufszettel, ${api.token}")
                .build()
        } catch (e: IllegalArgumentException) {
            return
        }
        socket = api.http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                backoffMs = 1000L
                // after a reconnect we may have missed events: ask everyone to refresh
                if (hadConnection) _events.tryEmit(LiveEvent("resync"))
                hadConnection = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { AppJson.decodeFromString(LiveEvent.serializer(), text) }
                    .getOrNull()?.let { _events.tryEmit(it) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                // the server ended the connection (e.g. this session was signed out elsewhere):
                // answer the close handshake right away instead of waiting for its timeout
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = scheduleReconnect(webSocket, code)

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                scheduleReconnect(webSocket, response?.code ?: 0)
        })
    }

    private fun scheduleReconnect(ws: WebSocket, code: Int) {
        if (ws != socket) return
        socket = null
        if (!wanted) return
        if (code == 401 || code == 4001) {
            _events.tryEmit(LiveEvent("unauthorized"))
            return
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            connect()
        }
    }
}
