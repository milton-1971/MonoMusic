package com.miltondey.mono

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Get a free client ID at https://developer.jamendo.com and paste it here (optional).
const val JAMENDO_CLIENT_ID = "YOUR_JAMENDO_CLIENT_ID"

data class Track(val id: String, val title: String, val artist: String, val url: String)

object Api {
    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "MonoMusic/1.0")
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun search(q: String): List<Track> {
        val out = mutableListOf<Track>()
        try {
            val d = JSONObject(get("https://api.audius.co/v1/tracks/search?query=${enc(q)}&app_name=MonoMusic")).getJSONArray("data")
            for (i in 0 until minOf(d.length(), 15)) {
                val o = d.getJSONObject(i)
                val id = o.getString("id")
                out += Track("a$id", o.getString("title"), o.getJSONObject("user").getString("name"),
                    "https://api.audius.co/v1/tracks/$id/stream?app_name=MonoMusic")
            }
        } catch (_: Exception) {}
        if (JAMENDO_CLIENT_ID != "YOUR_JAMENDO_CLIENT_ID") {
            try {
                val r = JSONObject(get("https://api.jamendo.com/v3.0/tracks/?client_id=$JAMENDO_CLIENT_ID&format=json&limit=15&search=${enc(q)}"))
                    .getJSONArray("results")
                for (i in 0 until r.length()) {
                    val o = r.getJSONObject(i)
                    out += Track("j" + o.getString("id"), o.getString("name"), o.getString("artist_name"), o.getString("audio"))
                }
            } catch (_: Exception) {}
        }
        return out
    }

    private fun good(s: String) = s.isNotBlank() && s != "null"

    fun lyrics(title: String, artist: String): String? {
        try {
            val s = JSONObject(get("https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}")).optString("plainLyrics")
            if (good(s)) return s
        } catch (_: Exception) {}
        try {
            val a = JSONArray(get("https://lrclib.net/api/search?q=${enc("$artist $title")}"))
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i).optString("plainLyrics")
                if (good(s)) return s
            }
        } catch (_: Exception) {}
        return null
    }
}
