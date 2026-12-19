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
    val done: Boolean = false,
    val area: String = "general"
)

data class NativeRecord(val id: Long, val title: String, val detail: String = "", val date: String = "", val done: Boolean = false)
data class NativeMedia(val id: Long, val name: String, val uri: String, val mimeType: String = "")

data class NativeFlight(
    val id: Long,
    val date: String,
    val durationMinutes: Int,
    val distanceKm: Double,
    val notes: String = "",
    val board: String = "",
    val pilot: String = "",
    val location: String = "",
    val status: String = "Выполнено"
)

/** Local, offline-first storage for native Compose records. */
class NativeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("molniya_native_v1", Context.MODE_PRIVATE)

    fun tasks(): List<NativeTask> = readArray("tasks").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeTask(o.optLong("id"), o.optString("title"), o.optString("notes"),
                o.optString("priority", "Обычный"), o.optString("dueDate"), o.optBoolean("done"), o.optString("area", "general"))
        }
    }

    fun saveTasks(items: List<NativeTask>) {
        val array = JSONArray()
        items.forEach { t -> array.put(JSONObject().put("id", t.id).put("title", t.title)
            .put("notes", t.notes).put("priority", t.priority).put("dueDate", t.dueDate).put("done", t.done).put("area", t.area)) }
        prefs.edit().putString("tasks", array.toString()).apply()
    }

    fun flights(): List<NativeFlight> = readArray("flights").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeFlight(o.optLong("id"), o.optString("date"), o.optInt("durationMinutes"),
                o.optDouble("distanceKm"), o.optString("notes"), o.optString("board"), o.optString("pilot"), o.optString("location"), o.optString("status", "Выполнено"))
        }
    }

    fun saveFlights(items: List<NativeFlight>) {
        val array = JSONArray()
        items.forEach { f -> array.put(JSONObject().put("id", f.id).put("date", f.date)
            .put("durationMinutes", f.durationMinutes).put("distanceKm", f.distanceKm).put("notes", f.notes).put("board", f.board).put("pilot", f.pilot).put("location", f.location).put("status", f.status)) }
        prefs.edit().putString("flights", array.toString()).apply()
    }

    fun records(section: String): List<NativeRecord> = readArray("records_$section").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeRecord(o.optLong("id"), o.optString("title"), o.optString("detail"), o.optString("date"), o.optBoolean("done"))
        }
    }

    fun saveRecords(section: String, items: List<NativeRecord>) {
        val array = JSONArray()
        items.forEach { r -> array.put(JSONObject().put("id", r.id).put("title", r.title).put("detail", r.detail).put("date", r.date).put("done", r.done)) }
        prefs.edit().putString("records_$section", array.toString()).apply()
    }

    fun media(): List<NativeMedia> = readArray("media").let { array ->
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            NativeMedia(o.optLong("id"), o.optString("name"), o.optString("uri"), o.optString("mimeType"))
        }
    }

    fun saveMedia(items: List<NativeMedia>) {
        val array = JSONArray()
        items.forEach { m -> array.put(JSONObject().put("id", m.id).put("name", m.name).put("uri", m.uri).put("mimeType", m.mimeType)) }
        prefs.edit().putString("media", array.toString()).apply()
    }

    /** Atomically replaces native task/flight/record data after a complete restore parse. Media metadata is left untouched. */
    fun replaceAll(
        tasks: List<NativeTask>,
        flights: List<NativeFlight>,
        records: Map<String, List<NativeRecord>>
    ): Boolean {
        val taskArray = JSONArray()
        tasks.forEach { t -> taskArray.put(JSONObject().put("id", t.id).put("title", t.title)
            .put("notes", t.notes).put("priority", t.priority).put("dueDate", t.dueDate)
            .put("done", t.done).put("area", t.area)) }
        val flightArray = JSONArray()
        flights.forEach { f -> flightArray.put(JSONObject().put("id", f.id).put("date", f.date)
            .put("durationMinutes", f.durationMinutes).put("distanceKm", f.distanceKm)
            .put("notes", f.notes).put("board", f.board).put("pilot", f.pilot)
            .put("location", f.location).put("status", f.status)) }
        val editor = prefs.edit()
            .putString("tasks", taskArray.toString())
            .putString("flights", flightArray.toString())
        records.forEach { (section, items) ->
            val array = JSONArray()
            items.forEach { r -> array.put(JSONObject().put("id", r.id).put("title", r.title)
                .put("detail", r.detail).put("date", r.date).put("done", r.done)) }
            editor.putString("records_$section", array.toString())
        }
        return editor.commit()
    }

    private fun readArray(key: String): JSONArray = try { JSONArray(prefs.getString(key, "[]")) } catch (_: Exception) { JSONArray() }
}
