package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MemoryStore {
    private const val PREF = "jarvis_memory_v3"
    private const val KEY_MEMORIES = "memories"
    private const val KEY_TASKS = "tasks"
    private const val KEY_CHAT = "chat_history"

    private fun now(): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date())

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun remember(ctx: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val arr = loadArray(ctx, KEY_MEMORIES)
        val obj = JSONObject().put("text", clean).put("ts", now())
        val next = JSONArray().put(obj)
        for (i in 0 until minOf(arr.length(), 49)) next.put(arr.get(i))
        prefs(ctx).edit().putString(KEY_MEMORIES, next.toString()).apply()
    }

    fun listMemories(ctx: Context, limit: Int = 10): List<String> {
        val arr = loadArray(ctx, KEY_MEMORIES)
        val out = mutableListOf<String>()
        for (i in 0 until minOf(arr.length(), limit)) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optString("text", "")
            if (t.isNotEmpty()) out.add(t)
        }
        return out
    }

    fun search(ctx: Context, query: String): List<String> {
        val q = query.lowercase(Locale("tr", "TR")).trim()
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<String>()
        val mems = loadArray(ctx, KEY_MEMORIES)
        for (i in 0 until mems.length()) {
            val t = mems.optJSONObject(i)?.optString("text", "") ?: ""
            if (t.lowercase(Locale("tr", "TR")).contains(q)) hits.add("Hafıza: $t")
        }
        val chat = loadArray(ctx, KEY_CHAT)
        for (i in chat.length() - 1 downTo 0) {
            val o = chat.optJSONObject(i) ?: continue
            val t = o.optString("text", "")
            if (t.lowercase(Locale("tr", "TR")).contains(q)) {
                hits.add("Sohbet (${o.optString("ts", "")}): $t")
                if (hits.size >= 5) break
            }
        }
        return hits
    }

    fun addTask(ctx: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val arr = loadArray(ctx, KEY_TASKS)
        arr.put(JSONObject().put("text", clean).put("done", false).put("ts", now()))
        prefs(ctx).edit().putString(KEY_TASKS, arr.toString()).apply()
    }

    fun listPendingTasks(ctx: Context): List<String> {
        val arr = loadArray(ctx, KEY_TASKS)
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("done", false)) {
                out.add(o.optString("text", ""))
            }
        }
        return out.filter { it.isNotEmpty() }
    }

    fun completeLastTask(ctx: Context): String? {
        val arr = loadArray(ctx, KEY_TASKS)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("done", false)) {
                o.put("done", true)
                prefs(ctx).edit().putString(KEY_TASKS, arr.toString()).apply()
                return o.optString("text", "")
            }
        }
        return null
    }

    fun appendChat(ctx: Context, role: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val arr = loadArray(ctx, KEY_CHAT)
        arr.put(JSONObject().put("role", role).put("text", clean).put("ts", now()))
        val start = maxOf(0, arr.length() - 20)
        val trimmed = JSONArray()
        for (i in start until arr.length()) trimmed.put(arr.get(i))
        prefs(ctx).edit().putString(KEY_CHAT, trimmed.toString()).apply()
    }

    fun buildContextSummary(ctx: Context): String {
        val mems = listMemories(ctx, 8)
        val tasks = listPendingTasks(ctx).take(5)
        val sb = StringBuilder()
        if (mems.isNotEmpty()) sb.append("Kalıcı hafıza: ").append(mems.joinToString("; ")).append(". ")
        if (tasks.isNotEmpty()) sb.append("Bekleyen görevler: ").append(tasks.joinToString("; ")).append(". ")
        return sb.toString()
    }

    fun exportAllJson(ctx: Context): String {
        val root = JSONObject()
        root.put("memories", loadArray(ctx, KEY_MEMORIES))
        root.put("tasks", loadArray(ctx, KEY_TASKS))
        root.put("chat", loadArray(ctx, KEY_CHAT))
        return root.toString(2)
    }

    private fun loadArray(ctx: Context, key: String): JSONArray {
        return try {
            JSONArray(prefs(ctx).getString(key, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
    }
}
