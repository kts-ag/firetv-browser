package com.firetv.browser.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets

class LocalProxyRelayTest {

    @Test
    fun socks5AuthAndConnectTunnel_forwardsBytesEndToEnd() {
        // 1. Mock target echo server
        val targetServer = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val targetPort = targetServer.localPort
        val targetThread = Thread {
            targetServer.use { ss ->
                ss.accept().use { s ->
                    val inp = s.getInputStream()
                    val out = s.getOutputStream()
                    val buf = ByteArray(1024)
                    val len = inp.read(buf)
                    if (len > 0) {
                        out.write(buf, 0, len)
                        out.flush()
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        // 2. Mock Windscribe SOCKS5 server requiring RFC 1929 username/password auth
        val socksServer = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val socksPort = socksServer.localPort
        val socksThread = Thread {
            socksServer.use { ss ->
                ss.accept().use { client ->
                    val inp = client.getInputStream()
                    val out = client.getOutputStream()

                    // Greeting
                    val ver = inp.read()
                    val nMethods = inp.read()
                    val methods = ByteArray(nMethods)
                    inp.read(methods)
                    assertEquals(5, ver)
                    // Require USERNAME/PASSWORD (0x02)
                    out.write(byteArrayOf(0x05, 0x02))
                    out.flush()

                    // Auth subnegotiation
                    val authVer = inp.read()
                    val uLen = inp.read()
                    val uBytes = ByteArray(uLen)
                    inp.read(uBytes)
                    val pLen = inp.read()
                    val pBytes = ByteArray(pLen)
                    inp.read(pBytes)
                    assertEquals(1, authVer)
                    assertEquals("winduser", String(uBytes, StandardCharsets.UTF_8))
                    assertEquals("windpass", String(pBytes, StandardCharsets.UTF_8))
                    out.write(byteArrayOf(0x01, 0x00))
                    out.flush()

                    // CONNECT request (ATYP=0x03 domain)
                    val cVer = inp.read()
                    val cmd = inp.read()
                    inp.read() // rsv
                    val atyp = inp.read()
                    assertEquals(5, cVer)
                    assertEquals(1, cmd)
                    assertEquals(3, atyp)
                    val hostLen = inp.read()
                    val hostBytes = ByteArray(hostLen)
                    inp.read(hostBytes)
                    val portHi = inp.read()
                    val portLo = inp.read()
                    val destPort = (portHi shl 8) or portLo
                    assertEquals("127.0.0.1", String(hostBytes, StandardCharsets.UTF_8))
                    assertEquals(targetPort, destPort)

                    val upstream = Socket("127.0.0.1", destPort)
                    out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0))
                    out.flush()

                    val t = Thread {
                        client.getInputStream().copyTo(upstream.getOutputStream())
                        runCatching { upstream.shutdownOutput() }
                    }.apply { isDaemon = true; start() }
                    upstream.getInputStream().copyTo(out)
                    runCatching { t.join(1000) }
                    upstream.close()
                }
            }
        }.apply { isDaemon = true; start() }

        // 3. Start LocalProxyRelay pointing to mock Windscribe SOCKS5
        val relay = LocalProxyRelay()
        val relayPort = relay.start(
            ProxyServerProfile(
                id = "test",
                countryLabel = "테스트",
                host = "127.0.0.1",
                port = socksPort,
                protocol = ProxyProtocol.SOCKS5,
                username = "winduser",
                password = "windpass"
            )
        )

        try {
            Socket("127.0.0.1", relayPort).use { client ->
                val out = client.getOutputStream()
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1))
                out.write("CONNECT 127.0.0.1:$targetPort HTTP/1.1\r\nHost: 127.0.0.1:$targetPort\r\n\r\n".toByteArray())
                out.flush()

                val status = reader.readLine()
                assertTrue(status.contains("200"))
                reader.readLine() // blank line

                out.write("HELLO_WINDSCRIBE\n".toByteArray())
                out.flush()
                val echoed = reader.readLine()
                assertEquals("HELLO_WINDSCRIBE", echoed)
            }
        } finally {
            relay.stop()
            targetThread.join(1000)
            socksThread.join(1000)
        }
    }
}
