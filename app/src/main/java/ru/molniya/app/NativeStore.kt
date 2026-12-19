package ru.molniya.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class NativeTask(
    val id: Long,
    val title: String,
    val notes: String = "",
    val priority: String = "Обычный",
    val dueDate: String = "",
    val done: Boolean = false
)

data class NativeFlight(
    val id: Long,
    val date: String,
    val durationMinutes: Int,
    val distanceKm: Double,
    val notes: String = ""
)

/** Local, offline-first storage for native Compose records. */
class NativeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("molniya_native_v1", Context.MODE_PRIVATE)

    fun tasks(): List<NativeTask> = readArray("tasks").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeTask(o.optLong("id"), o.optString("title"), o.optString("notes"),
                o.optString("priority", "Обычный"), o.optString("dueDate"), o.optBoolean("done"))
        }
    }

    fun saveTasks(items: List<NativeTask>) {
        val array = JSONArray()
        items.forEach { t -> array.put(JSONObject().put("id", t.id).put("title", t.title)
            .put("notes", t.notes).put("priority", t.priority).put("dueDate", t.dueDate).put("done", t.done)) }
        prefs.edit().putString("tasks", array.toString()).apply()
    }

    fun flights(): List<NativeFlight> = readArray("flights").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeFlight(o.optLong("id"), o.optString("date"), o.optInt("durationMinutes"),
                o.optDouble("distanceKm"), o.optString("notes"))
        }
    }

    fun saveFlights(items: List<NativeFlight>) {
        val array = JSONArray()
        items.forEach { f -> array.put(JSONObject().put("id", f.id).put("date", f.date)
            .put("durationMinutes", f.durationMinutes).put("distanceKm", f.distanceKm).put("notes", f.notes)) }
        prefs.edit().putString("flights", array.toString()).apply()
    }

    private fun readArray(key: String): JSONArray = try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }
}
