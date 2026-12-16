package com.firetv.browser.vpn

import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Local loopback HTTP proxy that tunnels WebView traffic through a configured
 * Windscribe SOCKS5 or HTTP proxy (supporting RFC 1929 SOCKS5 auth and remote DNS).
 */
class LocalProxyRelay {

    @Volatile
    private var upstream: ProxyServerProfile? = null

    @Volatile
    private var running = false

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var executor: ExecutorService? = null

    val localPort: Int
        get() = serverSocket?.localPort ?: -1

    @Synchronized
    fun start(profile: ProxyServerProfile): Int {
        upstream = profile
        if (running && serverSocket != null && !serverSocket!!.isClosed) {
            return serverSocket!!.localPort
        }

        val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        executor = Executors.newCachedThreadPool()
        running = true

        acceptThread = Thread({
            while (running && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    executor?.execute { handleClient(client) }
                } catch (_: IOException) {
                    if (!running) break
                }
            }
        }, "FireTV-LocalProxyRelay").apply {
            isDaemon = true
            start()
        }

        return ss.localPort
    }

    @Synchronized
    fun stop() {
        running = false
        upstream = null
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
        executor?.shutdownNow()
        executor = null
    }

    private fun handleClient(client: Socket) {
        client.use { clientSock ->
            clientSock.soTimeout = 30_000
            val activeProfile = upstream ?: return
            val clientIn = BufferedInputStream(clientSock.getInputStream())
            val clientOut = clientSock.getOutputStream()

            val headerBytes = readHttpHeaderBlock(clientIn) ?: return
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestLine = lines[0]
            val parts = requestLine.split(" ")
            if (parts.size < 3) return

            val method = parts[0].uppercase()
            val target = parts[1]
            val version = parts[2]

            if (method == "CONNECT") {
                val (host, port) = parseHostPort(target, 443) ?: run {
                    sendHttpError(clientOut, "400 Bad Request")
                    return
                }
                try {
                    val remoteSock = openUpstreamTunnel(activeProfile, host, port)
                    remoteSock.use { upSock ->
                        clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
                        clientOut.flush()
                        pipeBidirectional(clientSock, clientIn, upSock)
                    }
                } catch (e: Exception) {
                    sendHttpError(clientOut, "502 Bad Gateway")
                }
            } else {
                // Plain HTTP proxy request: e.g. GET http://example.com/path HTTP/1.1
                val uri = runCatching { URI(target) }.getOrNull()
                val hostHeader = lines.drop(1).firstOrNull {
                    it.startsWith("Host:", ignoreCase = true)
                }?.substringAfter(":")?.trim()

                val rawHostPort = when {
                    uri?.host != null -> {
                        val p = if (uri.port > 0) uri.port else 80
                        "${uri.host}:$p"
                    }
                    !hostHeader.isNullOrBlank() -> hostHeader
                    else -> null
                } ?: run {
                    sendHttpError(clientOut, "400 Bad Request")
                    return
                }

                val (host, port) = parseHostPort(rawHostPort, 80) ?: run {
                    sendHttpError(clientOut, "400 Bad Request")
                    return
                }

                try {
                    if (activeProfile.protocol == ProxyProtocol.HTTP) {
                        // Forward directly to upstream HTTP proxy with Proxy-Authorization
                        val upSock = Socket()
                        upSock.connect(InetSocketAddress(activeProfile.host, activeProfile.port), 12_000)
                        upSock.use { sock ->
                            val rewritten = injectProxyAuthHeader(lines, activeProfile)
                            val out = sock.getOutputStream()
                            out.write(rewritten.toByteArray(StandardCharsets.ISO_8859_1))
                            out.flush()
                            pipeBidirectional(clientSock, clientIn, sock)
                        }
                    } else {
                        val upSock = openSocks5Tunnel(activeProfile, host, port)
                        upSock.use { sock ->
                            val path = buildRelativePath(uri, target)
                            val newHeaders = mutableListOf("$method $path $version")
                            for (i in 1 until lines.size) {
                                val h = lines[i]
                                if (h.isEmpty()) continue
                                if (h.startsWith("Proxy-Connection:", ignoreCase = true) ||
                                    h.startsWith("Proxy-Authorization:", ignoreCase = true)
                                ) {
                                    continue
                                }
                                newHeaders.add(h)
                            }
                            val payload = newHeaders.joinToString("\r\n") + "\r\n\r\n"
                            val out = sock.getOutputStream()
                            out.write(payload.toByteArray(StandardCharsets.ISO_8859_1))
                            out.flush()
                            pipeBidirectional(clientSock, clientIn, sock)
                        }
                    }
                } catch (_: Exception) {
                    sendHttpError(clientOut, "502 Bad Gateway")
                }
            }
        }
    }

    private fun openUpstreamTunnel(
        profile: ProxyServerProfile,
        targetHost: String,
        targetPort: Int
    ): Socket {
        return when (profile.protocol) {
            ProxyProtocol.SOCKS5 -> openSocks5Tunnel(profile, targetHost, targetPort)
            ProxyProtocol.HTTP -> openHttpConnectTunnel(profile, targetHost, targetPort)
        }
    }

    private fun openHttpConnectTunnel(
        profile: ProxyServerProfile,
        targetHost: String,
        targetPort: Int
    ): Socket {
        val sock = Socket()
        sock.connect(InetSocketAddress(profile.host, profile.port), 12_000)
        sock.soTimeout = 30_000
        val out = sock.getOutputStream()
        val sb = StringBuilder()
        sb.append("CONNECT ").append(targetHost).append(":").append(targetPort).append(" HTTP/1.1\r\n")
        sb.append("Host: ").append(targetHost).append(":").append(targetPort).append("\r\n")
        if (profile.username.isNotEmpty()) {
            val token = encodeBasicAuth(profile.username, profile.password)
            sb.append("Proxy-Authorization: Basic ").append(token).append("\r\n")
        }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
        out.flush()

        val respHeaders = readHttpHeaderBlock(sock.getInputStream()) ?: run {
            sock.close()
            throw IOException("Empty HTTP proxy response")
        }
        val statusLine = String(respHeaders, StandardCharsets.ISO_8859_1).lineSequence().firstOrNull() ?: ""
        if (!statusLine.contains(" 200 ")) {
            sock.close()
            throw IOException("HTTP proxy rejected CONNECT: $statusLine")
        }
        return sock
    }

    private fun openSocks5Tunnel(
        profile: ProxyServerProfile,
        targetHost: String,
        targetPort: Int
    ): Socket {
        val sock = Socket()
        sock.connect(InetSocketAddress(profile.host, profile.port), 12_000)
        sock.soTimeout = 30_000

        try {
            val inp = sock.getInputStream()
            val out = sock.getOutputStream()

            // 1. Greeting: offer NO_AUTH (0x00) and USERNAME_PASSWORD (0x02)
            val hasCreds = profile.username.isNotEmpty()
            if (hasCreds) {
                out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
            } else {
                out.write(byteArrayOf(0x05, 0x01, 0x00))
            }
            out.flush()

            val greetingResp = readExact(inp, 2)
            if (greetingResp[0] != 0x05.toByte()) {
                throw IOException("Invalid SOCKS version from server")
            }
            val chosenMethod = greetingResp[1].toInt() and 0xFF
            if (chosenMethod == 0xFF) {
                throw IOException("SOCKS5 server rejected authentication methods")
            }

            // 2. RFC 1929 Username/Password Auth
            if (chosenMethod == 0x02) {
                val uBytes = profile.username.toByteArray(StandardCharsets.UTF_8)
                val pBytes = profile.password.toByteArray(StandardCharsets.UTF_8)
                if (uBytes.size > 255 || pBytes.size > 255) {
                    throw IOException("Username/password too long for SOCKS5")
                }
                val authPacket = ByteArray(3 + uBytes.size + pBytes.size)
                authPacket[0] = 0x01
                authPacket[1] = uBytes.size.toByte()
                System.arraycopy(uBytes, 0, authPacket, 2, uBytes.size)
                authPacket[2 + uBytes.size] = pBytes.size.toByte()
                System.arraycopy(pBytes, 0, authPacket, 3 + uBytes.size, pBytes.size)
                out.write(authPacket)
                out.flush()

                val authResp = readExact(inp, 2)
                if (authResp[1] != 0x00.toByte()) {
                    throw IOException("SOCKS5 authentication failed (check Windscribe proxy username/password)")
                }
            }

            // 3. CONNECT with Domain Name (ATYP = 0x03) for remote DNS resolution
            val hostBytes = targetHost.toByteArray(StandardCharsets.UTF_8)
            if (hostBytes.size > 255) {
                throw IOException("Target hostname too long")
            }
            val req = ByteArray(7 + hostBytes.size)
            req[0] = 0x05 // VER
            req[1] = 0x01 // CMD = CONNECT
            req[2] = 0x00 // RSV
            req[3] = 0x03 // ATYP = DOMAINNAME
            req[4] = hostBytes.size.toByte()
            System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
            req[5 + hostBytes.size] = ((targetPort shr 8) and 0xFF).toByte()
            req[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
            out.write(req)
            out.flush()

            val connectHead = readExact(inp, 4)
            if (connectHead[1] != 0x00.toByte()) {
                val errCode = connectHead[1].toInt() and 0xFF
                throw IOException("SOCKS5 CONNECT failed with code $errCode")
            }

            // Consume bound address
            when (connectHead[3].toInt() and 0xFF) {
                0x01 -> readExact(inp, 4 + 2)
                0x04 -> readExact(inp, 16 + 2)
                0x03 -> {
                    val len = readExact(inp, 1)[0].toInt() and 0xFF
                    readExact(inp, len + 2)
                }
                else -> throw IOException("Unknown SOCKS5 address type")
            }

            return sock
        } catch (e: Exception) {
            sock.close()
            throw e
        }
    }

    private fun injectProxyAuthHeader(lines: List<String>, profile: ProxyServerProfile): String {
        val filtered = lines.filterNot {
            it.isEmpty() || it.startsWith("Proxy-Authorization:", ignoreCase = true)
        }.toMutableList()
        if (profile.username.isNotEmpty()) {
            filtered.add("Proxy-Authorization: Basic ${encodeBasicAuth(profile.username, profile.password)}")
        }
        return filtered.joinToString("\r\n") + "\r\n\r\n"
    }

    private fun encodeBasicAuth(user: String, pass: String): String {
        val raw = "$user:$pass".toByteArray(StandardCharsets.UTF_8)
        return try {
            Base64.encodeToString(raw, Base64.NO_WRAP)
        } catch (_: Throwable) {
            // JVM fallback for unit tests outside Android runtime
            java.util.Base64.getEncoder().encodeToString(raw)
        }
    }

    private fun pipeBidirectional(
        clientSock: Socket,
        clientPreBufferedIn: InputStream,
        upSock: Socket
    ) {
        clientSock.soTimeout = 0
        upSock.soTimeout = 0

        val t1 = Thread {
            copyStream(clientPreBufferedIn, upSock.getOutputStream())
            runCatching { upSock.shutdownOutput() }
        }
        t1.isDaemon = true
        t1.start()

        copyStream(upSock.getInputStream(), clientSock.getOutputStream())
        runCatching { clientSock.shutdownOutput() }
        runCatching { t1.join(1000) }
    }

    private fun copyStream(inp: InputStream, out: OutputStream) {
        val buf = ByteArray(16384)
        try {
            while (true) {
                val read = inp.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
                out.flush()
            }
        } catch (_: IOException) {
            // connection closed
        }
    }

    private fun readHttpHeaderBlock(inp: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 32768) {
            val b = inp.read()
            if (b == -1) return if (out.size() == 0) null else out.toByteArray()
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return null
    }

    private fun readExact(inp: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val r = inp.read(buf, offset, count - offset)
            if (r == -1) throw IOException("Unexpected EOF")
            offset += r
        }
        return buf
    }

    private fun parseHostPort(hostPort: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = hostPort.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("[")) {
            val endBracket = trimmed.indexOf(']')
            if (endBracket == -1) return null
            val host = trimmed.substring(1, endBracket)
            val port = trimmed.substring(endBracket + 1).removePrefix(":").toIntOrNull() ?: defaultPort
            return Pair(host, port)
        }
        val colonIdx = trimmed.lastIndexOf(':')
        return if (colonIdx > 0) {
            val host = trimmed.substring(0, colonIdx)
            val port = trimmed.substring(colonIdx + 1).toIntOrNull() ?: defaultPort
            Pair(host, port)
        } else {
            Pair(trimmed, defaultPort)
        }
    }

    private fun buildRelativePath(uri: URI?, fallbackTarget: String): String {
        if (uri == null) return fallbackTarget
        val path = uri.rawPath.orEmpty().ifEmpty { "/" }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        return "$path$query"
    }

    private fun sendHttpError(out: OutputStream, status: String) {
        runCatching {
            out.write("HTTP/1.1 $status\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()
        }
    }

    companion object {
        /**
         * Verifies connectivity + SOCKS5/HTTP auth to a Windscribe server profile
         * by tunneling a test connection to example.com:80 (or TCP handshake).
         */
        fun testServerConnectivity(profile: ProxyServerProfile): Result<String> {
            return try {
                val relay = LocalProxyRelay()
                val testSock = if (profile.protocol == ProxyProtocol.SOCKS5) {
                    relay.openSocks5Tunnel(profile, "example.com", 80)
                } else {
                    relay.openHttpConnectTunnel(profile, "example.com", 80)
                }
                testSock.close()
                Result.success("${profile.countryLabel} (${profile.host}:${profile.port}) 연결 및 인증 성공!")
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
