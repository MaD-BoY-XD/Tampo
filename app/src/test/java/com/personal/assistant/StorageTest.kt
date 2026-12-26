package com.personal.assistant

import android.app.Application
import com.personal.assistant.data.*
import java.io.InputStream
import java.io.OutputStream
import java.security.*
import java.security.cert.Certificate
import java.util.Collections
import java.util.Date
import javax.crypto.KeyGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Host-only stand-in for the Android key lookup. The app still runs its own field
 * encryption, decryption and encrypted backup path. No synthetic key is shipped. */
class TestKeyStore : KeyStoreSpi() {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun engineGetKey(alias: String?, password: CharArray?) = key
    override fun engineLoad(input: InputStream?, password: CharArray?) = Unit
    override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null
    override fun engineGetCertificate(alias: String?): Certificate? = null
    override fun engineGetCreationDate(alias: String?) = Date()
    override fun engineSetKeyEntry(alias: String?, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = error("read-only")
    override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<out Certificate>?) = error("read-only")
    override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) = error("read-only")
    override fun engineDeleteEntry(alias: String?) = error("read-only")
    override fun engineAliases() = Collections.emptyEnumeration<String>()
    override fun engineContainsAlias(alias: String?) = true
    override fun engineSize() = 1
    override fun engineIsKeyEntry(alias: String?) = true
    override fun engineIsCertificateEntry(alias: String?) = false
    override fun engineGetCertificateAlias(cert: Certificate?): String? = null
    override fun engineStore(stream: OutputStream?, password: CharArray?) = error("read-only")
}

class LocalKeyRule : ExternalResource() {
    @Suppress("DEPRECATION")
    private val provider = object : Provider("TampoFixture", 1.0, "Unit tests only") {
        init { put("KeyStore.AndroidKeyStore", TestKeyStore::class.java.name) }
    }
    override fun before() {
        check(Security.insertProviderAt(provider, 1) > 0)
    }
    override fun after() {
        Crypto.clearPlaintextCache()
        Security.removeProvider(provider.name)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageTest {
    // Robolectric replaces its SQLite connection pool between test applications.
    @org.junit.Before fun isolateDatabase() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    @get:Rule val hostKeys = LocalKeyRule()

    @Test fun privateTextAndPlannerRoundTrip() = runBlocking {
        withContext(Dispatchers.IO) {
            val app: Application = RuntimeEnvironment.getApplication()
            val db = AppDatabase.get(app)
            val note = NoteEntity(title = Secret("Journal entry"), body = Secret("Private sample"), isPinned = true)
            val id = db.noteDao().upsert(note)
            db.taskDao().upsert(TaskEntity(title = Secret("Revise"), details = Secret("Chapter 4"), priority = 2))
            val habit = db.habitDao().upsert(HabitEntity(name = Secret("Read Quran")))
            db.habitDao().insertLog(HabitLogEntity(habitId = habit, epochDay = 20456L))
            db.reminderDao().upsert(ReminderEntity(title = Secret("Call home"), triggerAt = System.currentTimeMillis()+60000, repeat = 1))
            Crypto.clearPlaintextCache()
            val saved = db.noteDao().getAll().single()
            assertEquals(id, saved.id)
            assertNotEquals("Private sample", saved.body.stored)
            assertEquals("Private sample", saved.body.text)
            db.noteDao().upsert(saved.copy(body = Secret("Edited sample")))
            val pwd = "One test only".toCharArray()
            val file = BackupManager.export(db, pwd)
            db.clearAllTables()
            Crypto.clearPlaintextCache()
            assertTrue(db.noteDao().getAll().isEmpty())
            val failed = runCatching { BackupManager.importData(db, file, "Wrong".toCharArray()) }.exceptionOrNull()
            assertTrue(failed is BackupManager.BadPasswordException)
            assertTrue(db.taskDao().getAll().isEmpty())
            val imported = BackupManager.importData(db, file, pwd)
            assertEquals(4, imported.count)
            Crypto.clearPlaintextCache()
            assertEquals("Edited sample", db.noteDao().getAll().single().body.text)
            assertTrue(db.noteDao().getAll().single().isPinned)
            assertEquals("Chapter 4", db.taskDao().getAll().single().details.text)
            val restored = db.habitDao().getAllHabits().single()
            assertEquals("Read Quran", restored.name.text)
            assertEquals(restored.id, db.habitDao().getAllLogs().single().habitId)
            assertEquals(1, imported.reminders.single().repeat)
            assertEquals("Call home", db.reminderDao().getAll().single().title.text)
        }
    }
}
