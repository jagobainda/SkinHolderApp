package dev.jagoba.skinholder.dataservice.api

import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.GZIPOutputStream

internal data class LocalHttpRequest(val method: String, val path: String, val headers: Map<String, List<String>>) {
    fun header(name: String): String? = headers[name.lowercase()]?.firstOrNull()
}

internal class LocalHttpServer(private val handle: (LocalHttpRequest, OutputStream) -> Unit) : AutoCloseable {

    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val sockets = Collections.synchronizedSet(mutableSetOf<Socket>())
    val requests = CopyOnWriteArrayList<LocalHttpRequest>()

    private val acceptThread = Thread(
        {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                sockets.add(socket)
                Thread(
                    {
                        try {
                            socket.use { client ->
                                val reader =
                                    BufferedReader(InputStreamReader(client.getInputStream(), Charsets.US_ASCII))
                                val requestLine = reader.readLine() ?: return@use
                                val parts = requestLine.split(" ")
                                if (parts.size < 2) return@use
                                val headers = linkedMapOf<String, MutableList<String>>()
                                while (true) {
                                    val line = reader.readLine()
                                    if (line.isNullOrEmpty()) break
                                    val colon = line.indexOf(':')
                                    if (colon > 0) {
                                        val key = line.substring(0, colon).trim().lowercase()
                                        val value = line.substring(colon + 1).trim()
                                        headers.getOrPut(key) { mutableListOf() }.add(value)
                                    }
                                }
                                val request = LocalHttpRequest(parts[0], parts[1], headers)
                                requests.add(request)
                                handle(request, client.getOutputStream())
                            }
                        } catch (_: Exception) {
                        } finally {
                            sockets.remove(socket)
                        }
                    },
                    "local-http-worker",
                ).apply {
                    isDaemon = true
                    start()
                }
            }
        },
        "local-http-accept",
    ).apply {
        isDaemon = true
        start()
    }

    fun url(path: String = "/"): String = "http://127.0.0.1:${server.localPort}$path"

    override fun close() {
        closeQuietly(server)
        synchronized(sockets) {
            sockets.toList()
        }.forEach(::closeQuietly)
        acceptThread.join(1_000)
    }

    private fun closeQuietly(closeable: AutoCloseable) {
        try {
            closeable.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        fun writeResponse(
            output: OutputStream,
            status: String,
            body: ByteArray = ByteArray(0),
            headers: Map<String, String> = emptyMap(),
        ) {
            val head = buildString {
                append("HTTP/1.1 ").append(status).append("\r\n")
                append("Content-Length: ").append(body.size).append("\r\n")
                append("Connection: close\r\n")
                headers.forEach { (name, value) -> append(name).append(": ").append(value).append("\r\n") }
                append("\r\n")
            }
            output.write(head.toByteArray(Charsets.US_ASCII))
            output.write(body)
            output.flush()
        }

        fun writeGzipResponse(
            output: OutputStream,
            status: String,
            body: ByteArray,
            headers: Map<String, String> = emptyMap(),
        ) {
            val compressed = ByteArrayOutputStream().use { bytes ->
                GZIPOutputStream(bytes).use { it.write(body) }
                bytes.toByteArray()
            }
            val merged = linkedMapOf("Content-Encoding" to "gzip")
            merged.putAll(headers)
            writeResponse(output, status, compressed, merged)
        }
    }
}
