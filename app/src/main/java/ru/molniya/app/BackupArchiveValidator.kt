package ru.molniya.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Read-only validator for legacy Molniya backup archives.
 * It deliberately does not write to app storage or mutate WebView data.
 */
object BackupArchiveValidator {
    const val MAX_ARCHIVE_BYTES = 256L * 1024L * 1024L
    private const val FORMAT = "molniya-backup"
    private const val VERSION = 1

    data class Report(
        val valid: Boolean,
        val message: String,
        val localStorageEntries: Int = 0,
        val databases: Int = 0,
        val objectStores: Int = 0,
        val records: Int = 0,
        val mediaFiles: Int = 0,
        val mediaBytes: Long = 0L
    )

    fun readBounded(input: InputStream): ByteArray {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_ARCHIVE_BYTES) { "Архив превышает лимит 256 МБ." }
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
    }

    fun validate(bytes: ByteArray): Report {
        if (bytes.isEmpty()) return Report(false, "Файл пуст.")
        if (bytes.size.toLong() > MAX_ARCHIVE_BYTES) return Report(false, "Архив превышает лимит 256 МБ.")
        return try {
            val root = JSONObject(String(bytes, StandardCharsets.UTF_8))
            require(root.optString("format") == FORMAT) { "Неизвестный формат резервной копии." }
            require(root.optInt("version", -1) == VERSION) { "Версия архива не поддерживается." }
            require(root.optString("createdAt").isNotBlank()) { "В архиве отсутствует дата создания." }
            val local = root.optJSONObject("localStorage")
                ?: throw IllegalArgumentException("Раздел localStorage отсутствует или повреждён.")
            val databases = root.optJSONArray("indexedDB")
                ?: throw IllegalArgumentException("Список IndexedDB отсутствует или повреждён.")

            var stores = 0
            var records = 0
            var mediaFiles = 0
            var mediaBytes = 0L
            val databaseNames = HashSet<String>()
            for (dbIndex in 0 until databases.length()) {
                val db = databases.optJSONObject(dbIndex)
                    ?: throw IllegalArgumentException("Повреждена запись базы IndexedDB #${dbIndex + 1}.")
                val dbName = db.optString("name")
                require(dbName.isNotBlank()) { "У базы IndexedDB нет имени." }
                require(databaseNames.add(dbName)) { "База IndexedDB «$dbName» повторяется." }
                val storeArray = db.optJSONArray("stores")
                    ?: throw IllegalArgumentException("У базы «$dbName» отсутствует список хранилищ.")
                val storeNames = HashSet<String>()
                for (storeIndex in 0 until storeArray.length()) {
                    val store = storeArray.optJSONObject(storeIndex)
                        ?: throw IllegalArgumentException("Повреждено хранилище базы «$dbName».")
                    val storeName = store.optString("name")
                    require(storeName.isNotBlank()) { "У хранилища базы «$dbName» нет имени." }
                    require(storeNames.add(storeName)) { "Хранилище «$storeName» повторяется в базе «$dbName»." }
                    val entries = store.optJSONArray("entries")
                        ?: throw IllegalArgumentException("У хранилища «$storeName» нет списка записей.")
                    stores++
                    records += entries.length()
                    for (entryIndex in 0 until entries.length()) {
                        val entry = entries.optJSONObject(entryIndex)
                            ?: throw IllegalArgumentException("Повреждена запись #${entryIndex + 1} в «$storeName».")
                        require(entry.has("key") && entry.has("value")) {
                            "В записи «$storeName» отсутствует ключ или значение."
                        }
                        val media = inspectMedia(entry.opt("value"))
                        mediaFiles += media.first
                        mediaBytes += media.second
                        require(mediaBytes <= MAX_ARCHIVE_BYTES) { "Суммарный размер медиа превышает 256 МБ." }
                    }
                }
            }
            Report(
                valid = true,
                message = "Архив прошёл структурную проверку. Данные ещё не импортированы и не изменены.",
                localStorageEntries = local.length(),
                databases = databases.length(),
                objectStores = stores,
                records = records,
                mediaFiles = mediaFiles,
                mediaBytes = mediaBytes
            )
        } catch (e: Exception) {
            Report(false, e.message ?: "Не удалось прочитать структуру архива.")
        }
    }

    private fun inspectMedia(value: Any?): Pair<Int, Long> {
        if (value is JSONObject) {
            if (value.optString("__molniyaType") == "Blob") {
                val encoded = value.optString("data")
                val decoded = try { Base64.decode(encoded, Base64.DEFAULT) }
                catch (_: IllegalArgumentException) { throw IllegalArgumentException("Повреждены данные медиафайла Base64.") }
                return 1 to decoded.size.toLong()
            }
            var count = 0
            var bytes = 0L
            val keys = value.keys()
            while (keys.hasNext()) {
                val result = inspectMedia(value.opt(keys.next()))
                count += result.first
                bytes += result.second
            }
            return count to bytes
        }
        if (value is JSONArray) {
            var count = 0
            var bytes = 0L
            for (i in 0 until value.length()) {
                val result = inspectMedia(value.opt(i))
                count += result.first
                bytes += result.second
            }
            return count to bytes
        }
        return 0 to 0L
    }
}
