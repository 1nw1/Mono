package com.mono.cinema.player.torrent

import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class ByteRange(val start: Long, val end: Long) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
}

/**
 * Pure-JVM loopback HTTP server bound strictly to 127.0.0.1 that serves an active
 * torrent file with full HTTP Byte-Range (206 Partial Content) support for ExoPlayer seeking.
 */
class LocalTorrentHttpServer(
    private val file: File,
    private val fileSize: Long,
    private val mimeType: String,
    private val pieceLength: Int,
    private val fileOffsetInTorrent: Long,
    private val isPieceReady: (pieceIndex: Int) -> Boolean,
    private val onPrioritizeRange: (startPiece: Int, endPiece: Int) -> Unit,
    private val waitTimeoutMs: Long = 60_000L
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null

    val port: Int
        get() = serverSocket?.localPort ?: -1

    val streamUrl: String
        get() {
            val ext = file.extension.lowercase().takeIf { it.isNotBlank() } ?: "mkv"
            return "http://127.0.0.1:$port/stream.$ext"
        }

    fun start(): String {
        if (running.compareAndSet(false, true)) {
            val socket = ServerSocket(0, 32, InetAddress.getLoopbackAddress())
            serverSocket = socket
            val pool = Executors.newCachedThreadPool { r ->
                Thread(r, "mono-torrent-http").apply { isDaemon = true }
            }
            executor = pool
            pool.execute { acceptLoop(socket, pool) }
        }
        return streamUrl
    }

    fun stop() {
        if (running.compareAndSet(true, false)) {
            runCatching { serverSocket?.close() }
            serverSocket = null
            runCatching { executor?.shutdownNow() }
            executor = null
        }
    }

    private fun acceptLoop(socket: ServerSocket, pool: ExecutorService) {
        while (running.get() && !socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running.get()) break
                continue
            }
            client.tcpNoDelay = true
            client.soTimeout = 30_000
            pool.execute { handleClient(client) }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                if (method != "GET" && method != "HEAD") {
                    sendSimpleStatus(s, "405 Method Not Allowed")
                    return
                }

                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }

                val total = fileSize.coerceAtLeast(0L)
                if (total == 0L) {
                    sendSimpleStatus(s, "404 Not Found")
                    return
                }

                val parsedRange = parseRangeHeader(rangeHeader, total)
                if (rangeHeader != null && parsedRange == null) {
                    val out = BufferedOutputStream(s.getOutputStream())
                    val header = buildString {
                        append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                        append("Content-Range: bytes */$total\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(header.toByteArray(StandardCharsets.US_ASCII))
                    out.flush()
                    return
                }

                val isPartial = parsedRange != null
                val range = parsedRange ?: ByteRange(0L, total - 1L)

                val out = BufferedOutputStream(s.getOutputStream(), 64 * 1024)
                val headers = buildString {
                    append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: ${range.length}\r\n")
                    if (isPartial) {
                        append("Content-Range: bytes ${range.start}-${range.end}/$total\r\n")
                    }
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                if (method == "HEAD") return

                streamBytes(range, out)
            } catch (_: SocketException) {
                // Expected when ExoPlayer cancels an old range request during seeking
            } catch (_: IOException) {
                // Client disconnected or stream closed
            }
        }
    }

    private fun streamBytes(range: ByteRange, out: BufferedOutputStream) {
        val safePieceLen = pieceLength.coerceAtLeast(16 * 1024).toLong()
        val lastTorrentByte = fileOffsetInTorrent + fileSize - 1L
        val maxPieceIdx = (lastTorrentByte / safePieceLen).toInt().coerceAtLeast(0)

        var currentPos = range.start
        val buffer = ByteArray(64 * 1024)
        var raf: RandomAccessFile? = null

        try {
            while (running.get() && currentPos <= range.end) {
                val absPos = fileOffsetInTorrent + currentPos
                val pieceIdx = (absPos / safePieceLen).toInt().coerceIn(0, maxPieceIdx)
                val lookaheadEnd = (pieceIdx + LOOKAHEAD_PIECES).coerceAtMost(maxPieceIdx)

                onPrioritizeRange(pieceIdx, lookaheadEnd)

                if (!awaitPiece(pieceIdx)) {
                    throw IOException("Timed out waiting for torrent piece $pieceIdx")
                }

                if (raf == null) {
                    if (!file.exists()) {
                        if (!awaitFileExists()) throw IOException("Torrent backing file missing")
                    }
                    raf = RandomAccessFile(file, "r")
                }

                // Compute bytes safely available inside current verified piece
                val nextPieceBoundaryInTorrent = (pieceIdx + 1L) * safePieceLen
                val nextBoundaryInFile = (nextPieceBoundaryInTorrent - fileOffsetInTorrent).coerceAtMost(fileSize)
                val readableEnd = minOf(range.end, nextBoundaryInFile - 1L)
                val bytesToRead = (readableEnd - currentPos + 1L).coerceAtMost(buffer.size.toLong()).toInt()
                if (bytesToRead <= 0) break

                raf.seek(currentPos)
                val read = raf.read(buffer, 0, bytesToRead)
                if (read <= 0) {
                    Thread.sleep(50L)
                    continue
                }
                out.write(buffer, 0, read)
                out.flush()
                currentPos += read
            }
        } finally {
            runCatching { raf?.close() }
        }
    }

    private fun awaitPiece(pieceIndex: Int): Boolean {
        val deadline = System.currentTimeMillis() + waitTimeoutMs
        while (running.get() && System.currentTimeMillis() < deadline) {
            if (isPieceReady(pieceIndex)) return true
            try {
                Thread.sleep(80L)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return false
    }

    private fun awaitFileExists(): Boolean {
        val deadline = System.currentTimeMillis() + 10_000L
        while (running.get() && System.currentTimeMillis() < deadline) {
            if (file.exists() && file.length() > 0L) return true
            try {
                Thread.sleep(100L)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return file.exists()
    }

    private fun sendSimpleStatus(socket: Socket, status: String) {
        val out = BufferedOutputStream(socket.getOutputStream())
        val resp = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    companion object {
        private const val LOOKAHEAD_PIECES = 16

        fun parseRangeHeader(header: String?, totalLength: Long): ByteRange? {
            if (header.isNullOrBlank() || totalLength <= 0L) return null
            if (!header.startsWith("bytes=", ignoreCase = true)) return null
            val spec = header.substringAfter('=').substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null

            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()

            return if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return null
                if (suffix <= 0L) return null
                val start = (totalLength - suffix).coerceAtLeast(0L)
                ByteRange(start, totalLength - 1L)
            } else {
                val start = startStr.toLongOrNull() ?: return null
                if (start < 0L || start >= totalLength) return null
                val end = if (endStr.isEmpty()) {
                    totalLength - 1L
                } else {
                    (endStr.toLongOrNull() ?: return null).coerceAtMost(totalLength - 1L)
                }
                if (end < start) return null
                ByteRange(start, end)
            }
        }

        fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts", "m2ts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            else -> "application/octet-stream"
        }
    }
}
