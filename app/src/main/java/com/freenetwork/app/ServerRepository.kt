package com.freenetwork.app

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Server(val host: String, val ip: String, val country: String, val ping: Int, val speed: Double, val config: String)

object ServerRepository {
    suspend fun fetch(): List<Server> = withContext(Dispatchers.IO) {
        val c = URL(BuildConfig.SERVERS_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        try {
            val arr = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("servers")
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Server(o.getString("hostname"), o.getString("ip"), o.getString("country"),
                    o.getInt("ping_ms"), o.getDouble("speed_mbps"), o.getString("ovpn_base64"))
            }
        } finally { c.disconnect() }
    }
}
