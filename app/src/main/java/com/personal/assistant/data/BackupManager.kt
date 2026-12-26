package com.personal.assistant.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected backup file (.mabackup).
 * Format: "MAB1" | salt(16) | iv(12) | AES-256-GCM ciphertext of the JSON.
 * The key comes from your password via PBKDF2-HMAC-SHA256 (210,000 rounds).
 */
object BackupManager {
    private val MAGIC = "MAB1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 210_000

    class BadPasswordException : Exception("Wrong password or damaged file")

    suspend fun export(db: AppDatabase, password: CharArray): ByteArray {
        val root = JSONObject().put("app", "MyAssistant").put("version", 1)

        val tasks = JSONArray()
        db.taskDao().getAll().forEach {
            tasks.put(
                JSONObject()
                    .put("title", it.title.text).put("details", it.details.text)
                    .put("dueAt", it.dueAt ?: JSONObject.NULL).put("priority", it.priority)
                    .put("isDone", it.isDone).put("createdAt", it.createdAt)
                    .put("completedAt", it.completedAt ?: JSONObject.NULL)
            )
        }
        root.put("tasks", tasks)

        val habits = JSONArray()
        db.habitDao().getAllHabits().forEach {
            habits.put(
                JSONObject().put("id", it.id).put("name", it.name.text)
                    .put("daysMask", it.daysMask).put("createdAt", it.createdAt)
                    .put("isArchived", it.isArchived)
            )
        }
        root.put("habits", habits)

        val logs = JSONArray()
        db.habitDao().getAllLogs().forEach {
            logs.put(JSONObject().put("habitId", it.habitId).put("epochDay", it.epochDay))
        }
        root.put("habitLogs", logs)

        val notes = JSONArray()
        db.noteDao().getAll().forEach {
            notes.put(
                JSONObject().put("title", it.title.text).put("body", it.body.text)
                    .put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
                    .put("isPinned", it.isPinned).put("isLocked", it.isLocked)
            )
        }
        root.put("notes", notes)

        val reminders = JSONArray()
        db.reminderDao().getAll().forEach {
            reminders.put(
                JSONObject().put("title", it.title.text).put("triggerAt", it.triggerAt)
                    .put("isEnabled", it.isEnabled).put("repeat", it.repeat)
            )
        }
        root.put("reminders", reminders)

        val plain = root.toString().toByteArray(Charsets.UTF_8)
        return try { encrypt(plain, password) } finally { plain.fill(0) }
    }

    /** Adds the backup's items to what is already on the phone. Returns reminders that need scheduling. */
    suspend fun importData(db: AppDatabase, data: ByteArray, password: CharArray): ImportResult {
        val plain = decrypt(data, password)
        val root = try { JSONObject(String(plain, Charsets.UTF_8)) } finally { plain.fill(0) }
        require(root.optString("app") == "MyAssistant" && root.optInt("version") == 1)
        // A failed import must not leave partial rows or orphaned notification schedules.
        return db.withTransaction { insertRecords(db, root) }
    }

    private suspend fun insertRecords(db: AppDatabase, root: JSONObject): ImportResult {
        var count = 0

        root.optJSONArray("tasks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.taskDao().upsert(
                    TaskEntity(
                        title = Secret(o.getString("title")), details = Secret(o.optString("details", "")),
                        dueAt = if (o.isNull("dueAt")) null else o.getLong("dueAt"),
                        priority = o.optInt("priority", 1), isDone = o.optBoolean("isDone", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        completedAt = if (o.isNull("completedAt")) null else o.getLong("completedAt")
                    )
                )
                count++
            }
        }

        val idMap = HashMap<Long, Long>()
        root.optJSONArray("habits")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val newId = db.habitDao().upsert(
                    HabitEntity(
                        name = Secret(o.getString("name")), daysMask = o.optInt("daysMask", 127),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        isArchived = o.optBoolean("isArchived", false)
                    )
                )
                idMap[o.getLong("id")] = newId
                count++
            }
        }
        root.optJSONArray("habitLogs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val newHabit = idMap[o.getLong("habitId")] ?: continue
                db.habitDao().insertLog(HabitLogEntity(habitId = newHabit, epochDay = o.getLong("epochDay")))
            }
        }

        root.optJSONArray("notes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.noteDao().upsert(
                    NoteEntity(
                        title = Secret(o.getString("title")), body = Secret(o.optString("body", "")),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        isPinned = o.optBoolean("isPinned", false),
                        isLocked = o.optBoolean("isLocked", false)
                    )
                )
                count++
            }
        }

        val newReminders = mutableListOf<ReminderEntity>()
        root.optJSONArray("reminders")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val r = ReminderEntity(
                    title = Secret(o.getString("title")), triggerAt = o.getLong("triggerAt"),
                    isEnabled = o.optBoolean("isEnabled", true), repeat = o.optInt("repeat", 0)
                )
                val id = db.reminderDao().upsert(r)
                newReminders += r.copy(id = id)
                count++
            }
        }
        return ImportResult(count, newReminders)
    }

    class ImportResult(val count: Int, val reminders: List<ReminderEntity>)

    // ---- password encryption ----

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    private fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (data.size < MAGIC.size + 28 || !data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw IllegalArgumentException("This is not a My Assistant backup file")
        }
        val salt = data.copyOfRange(4, 20)
        val iv = data.copyOfRange(20, 32)
        val body = data.copyOfRange(32, data.size)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            return cipher.doFinal(body)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw BadPasswordException()
        }
    }
}
