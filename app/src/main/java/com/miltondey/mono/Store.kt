package com.miltondey.mono

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Store {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("mono", 0) }

    private fun enc(t: Track) = JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist).put("url", t.url)
    private fun dec(o: JSONObject) = Track(o.getString("id"), o.getString("title"), o.getString("artist"), o.getString("url"))

    fun loadList(key: String): MutableList<Track> {
        val a = JSONArray(sp.getString(key, "[]"))
        return MutableList(a.length()) { dec(a.getJSONObject(it)) }
    }

    fun saveList(key: String, l: List<Track>) {
        val a = JSONArray()
        l.forEach { a.put(enc(it)) }
        sp.edit().putString(key, a.toString()).apply()
    }

    fun playlistNames(): MutableList<String> {
        val a = JSONArray(sp.getString("pls", "[]"))
        return MutableList(a.length()) { a.getString(it) }
    }

    fun saveNames(n: List<String>) {
        val a = JSONArray()
        n.forEach { a.put(it) }
        sp.edit().putString("pls", a.toString()).apply()
    }
}
