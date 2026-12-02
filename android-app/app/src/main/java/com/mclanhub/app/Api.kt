package com.mclanhub.app

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Api {

    /** Gọi GET /api/worlds. Phải chạy ngoài luồng chính. */
    fun fetchWorlds(): List<World> {
        val url = URL(Config.SERVER_URL.trimEnd('/') + "/api/worlds")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000

        try {
            if (conn.responseCode != 200) {
                throw IOException("HTTP ${conn.responseCode}")
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(text).getJSONArray("worlds")

            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                World(
                    name = o.getString("name"),
                    address = o.getString("address"),
                    port = o.getInt("port")
                )
            }
        } finally {
            conn.disconnect()
        }
    }
}
