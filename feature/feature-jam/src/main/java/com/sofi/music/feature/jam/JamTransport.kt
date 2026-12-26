package com.sofi.music.feature.jam

import org.java_websocket.WebSocket
import org.java_websocket.client.WebSocketClient
import org.java_websocket.framing.CloseFrame
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.handshake.ServerHandshake
import org.java_websocket.server.WebSocketServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI

const val JAM_MAX_FRAME_CHARS = 128 * 1024

/** Lightweight LAN WebSocket server (Java-WebSocket) bound to one LAN address. */
class JamHostServer(
    bindAddress: InetAddress,
    port: Int,
    private val onText: (WebSocket, String) -> Unit,
    private val onClosed: (WebSocket) -> Unit,
    private val onServerError: (Throwable) -> Unit = {},
) {
    private val server = object : WebSocketServer(InetSocketAddress(bindAddress, port)) {
        override fun onOpen(conn: WebSocket, handshake: ClientHandshake) = Unit

        override fun onClose(conn: WebSocket, code: Int, reason: String?, remote: Boolean) {
            onClosed(conn)
        }

        override fun onMessage(conn: WebSocket, message: String) {
            if (message.length > JAM_MAX_FRAME_CHARS) {
                runCatching { conn.close(CloseFrame.TOOBIG, "frame too big") }
                onClosed(conn)
            } else {
                onText(conn, message)
            }
        }

        override fun onError(conn: WebSocket?, ex: Exception?) {
            if (conn == null) ex?.let(onServerError)
        }

        override fun onStart() = Unit
    }

    fun start() {
        server.isReuseAddr = true
        server.connectionLostTimeout = 30
        server.start()
    }

    fun stop() {
        runCatching { server.stop(800) }
    }

    fun send(ws: WebSocket, text: String): Boolean =
        runCatching { ws.send(text) }.isSuccess && ws.isOpen

    fun close(ws: WebSocket, code: Int = CloseFrame.NORMAL, reason: String = "") {
        runCatching { ws.close(code, reason) }
    }
}

/** Guest-side WebSocket client. Events may arrive on a background thread. */
class JamGuestClient(
    uri: URI,
    private val onConnected: (JamGuestClient) -> Unit,
    private val onText: (JamGuestClient, String) -> Unit,
    private val onDisconnected: (JamGuestClient, String) -> Unit,
    private val onFailed: (JamGuestClient, Throwable) -> Unit,
) {
    private val client = object : WebSocketClient(uri) {
        override fun onOpen(handshakedata: ServerHandshake) {
            onConnected(this@JamGuestClient)
        }

        override fun onMessage(message: String) {
            if (message.length > JAM_MAX_FRAME_CHARS) {
                runCatching { close(CloseFrame.TOOBIG, "frame too big") }
                onDisconnected(this@JamGuestClient, "Mensaje demasiado grande")
            } else {
                onText(this@JamGuestClient, message)
            }
        }

        override fun onClose(code: Int, reason: String?, remote: Boolean) {
            onDisconnected(this@JamGuestClient, reason?.takeIf { it.isNotBlank() } ?: "Conexión cerrada")
        }

        override fun onError(ex: Exception?) {
            onFailed(this@JamGuestClient, ex ?: IllegalStateException("WebSocket error"))
        }
    }

    fun connect() {
        client.connectionLostTimeout = 20
        client.connect()
    }

    fun send(text: String): Boolean =
        runCatching { client.send(text) }.isSuccess && client.isOpen

    fun isOpen(): Boolean = client.isOpen

    fun close() {
        runCatching { client.close() }
    }
}
