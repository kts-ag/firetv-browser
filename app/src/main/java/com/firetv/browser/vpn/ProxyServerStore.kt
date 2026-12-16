package com.firetv.browser.vpn

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ProxyProtocol {
    SOCKS5,
    HTTP
}

data class ProxyServerProfile(
    val id: String,
    val countryLabel: String,
    val host: String,
    val port: Int,
    val protocol: ProxyProtocol,
    val username: String,
    val password: String
)

class ProxyServerStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("firetv_vpn_proxy_prefs", Context.MODE_PRIVATE)

    fun getServers(): List<ProxyServerProfile> {
        val raw = prefs.getString(KEY_SERVERS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ProxyServerProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val host = obj.optString("host").trim()
                if (host.isEmpty()) continue
                val protoStr = obj.optString("protocol", "SOCKS5")
                val protocol = runCatching { ProxyProtocol.valueOf(protoStr) }
                    .getOrDefault(ProxyProtocol.SOCKS5)
                list.add(
                    ProxyServerProfile(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        countryLabel = obj.optString("countryLabel").ifBlank { host },
                        host = host,
                        port = obj.optInt("port", 1080).coerceIn(1, 65535),
                        protocol = protocol,
                        username = obj.optString("username"),
                        password = obj.optString("password")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addServer(
        countryLabel: String,
        host: String,
        port: Int,
        protocol: ProxyProtocol,
        username: String,
        password: String
    ): ProxyServerProfile {
        val profile = ProxyServerProfile(
            id = UUID.randomUUID().toString(),
            countryLabel = countryLabel.trim().ifBlank { host.trim() },
            host = host.trim(),
            port = port.coerceIn(1, 65535),
            protocol = protocol,
            username = username.trim(),
            password = password
        )
        val current = getServers().toMutableList()
        current.add(profile)
        saveServers(current)
        return profile
    }

    fun removeServer(id: String) {
        val current = getServers().filterNot { it.id == id }
        saveServers(current)
        if (getActiveServerId() == id) {
            setActiveServerId(null)
        }
    }

    fun getActiveServerId(): String? = prefs.getString(KEY_ACTIVE_SERVER_ID, null)

    fun setActiveServerId(id: String?) {
        if (id.isNullOrBlank()) {
            prefs.edit().remove(KEY_ACTIVE_SERVER_ID).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_SERVER_ID, id).apply()
        }
    }

    fun getActiveServer(): ProxyServerProfile? {
        val id = getActiveServerId() ?: return null
        return getServers().firstOrNull { it.id == id }
    }

    fun getDefaultUsername(): String = prefs.getString(KEY_DEFAULT_USER, "") ?: ""

    fun getDefaultPassword(): String = prefs.getString(KEY_DEFAULT_PASS, "") ?: ""

    fun saveDefaultCredentials(username: String, password: String) {
        prefs.edit()
            .putString(KEY_DEFAULT_USER, username.trim())
            .putString(KEY_DEFAULT_PASS, password)
            .apply()
    }

    /**
     * Bulk-parses lines in format:
     *   국가라벨 | 호스트 | 포트
     * or
     *   국가라벨, 호스트, 포트
     */
    fun importBulkServers(
        rawText: String,
        protocol: ProxyProtocol,
        defaultUsername: String,
        defaultPassword: String
    ): Int {
        var added = 0
        rawText.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val parts = if (trimmed.contains("|")) {
                trimmed.split("|")
            } else {
                trimmed.split(",")
            }.map { it.trim() }

            when {
                parts.size >= 3 -> {
                    val label = parts[0]
                    val host = parts[1]
                    val port = parts[2].toIntOrNull() ?: if (protocol == ProxyProtocol.SOCKS5) 1080 else 443
                    if (host.isNotEmpty()) {
                        addServer(label, host, port, protocol, defaultUsername, defaultPassword)
                        added++
                    }
                }
                parts.size == 2 -> {
                    val label = parts[0]
                    val hostPort = parts[1].split(":")
                    val host = hostPort[0].trim()
                    val port = hostPort.getOrNull(1)?.toIntOrNull()
                        ?: if (protocol == ProxyProtocol.SOCKS5) 1080 else 443
                    if (host.isNotEmpty()) {
                        addServer(label, host, port, protocol, defaultUsername, defaultPassword)
                        added++
                    }
                }
            }
        }
        return added
    }

    private fun saveServers(list: List<ProxyServerProfile>) {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("countryLabel", item.countryLabel)
            obj.put("host", item.host)
            obj.put("port", item.port)
            obj.put("protocol", item.protocol.name)
            obj.put("username", item.username)
            obj.put("password", item.password)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SERVERS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val KEY_SERVERS_JSON = "servers_json"
        private const val KEY_ACTIVE_SERVER_ID = "active_server_id"
        private const val KEY_DEFAULT_USER = "default_windscribe_user"
        private const val KEY_DEFAULT_PASS = "default_windscribe_pass"
    }
}
