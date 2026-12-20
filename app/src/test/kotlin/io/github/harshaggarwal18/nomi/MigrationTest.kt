package io.github.harshaggarwal18.nomi

import android.database.sqlite.SQLiteDatabase
import io.github.harshaggarwal18.nomi.data.NomiDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Someone updating from Nomi 0.1 keeps every thought: a database made exactly as version 1
 * made it opens in the current version, and Room checks the upgraded tables match.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {

    @Test
    fun version1DatabaseOpensWithEverythingKept() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        // Build the version 1 tables from the schema that version 1 exported.
        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/1.json").readText())
            .getJSONObject("database")
        val entity = schema.getJSONArray("entities").getJSONObject(0)
        val table = entity.getString("tableName")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.getJSONArray("indices")
            for (i in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO $table (id, text, kind, flavour, remindAt, createdAt, updatedAt, doneAt, deletedAt) " +
                    "VALUES (7, 'Call Mom about the tickets', 'TASK', 'CALL', NULL, 1000, 1000, NULL, NULL)"
            )
            db.version = 1
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val row = room.thoughts().get(7)
        room.close()

        assertEquals("Call Mom about the tickets", row?.text)
        assertEquals("CALL", row?.flavour)
        assertFalse("old thoughts are not private", row!!.isPrivate)
    }

    /** Someone updating from 0.2: private thoughts stay private, and the new Money table is there. */
    @Test
    fun version2DatabaseOpensWithMoneyAdded() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/2.json").readText())
            .getJSONObject("database")
        val entity = schema.getJSONArray("entities").getJSONObject(0)
        val table = entity.getString("tableName")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.getJSONArray("indices")
            for (i in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO $table (id, text, kind, flavour, remindAt, createdAt, updatedAt, doneAt, deletedAt, isPrivate) " +
                    "VALUES (3, 'Gift for Riya', 'TASK', 'SHOPPING', NULL, 1000, 1000, NULL, NULL, 1)"
            )
            db.version = 2
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val row = room.thoughts().get(3)
        val money = room.money().all()
        room.close()

        assertEquals("Gift for Riya", row?.text)
        assertTrue("still private", row!!.isPrivate)
        assertTrue("the money table starts empty", money.isEmpty())
    }

    /** Someone updating from 0.3 or 0.4: money stays, nothing is marked as repeated, and repeats start empty. */
    @Test
    fun version3DatabaseOpensWithRepeatsAdded() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/3.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (e in 0 until entities.length()) {
                val entity = entities.getJSONObject(e)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO money (id, person, amountMinor, way, date, note, createdAt, updatedAt) " +
                    "VALUES (7, 'Riya', 100000, 'GOT', 20000, 'Borrowed', 1000, 1000)"
            )
            db.version = 3
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val money = room.money().all()
        val repeats = room.repeats().all()
        room.close()

        assertEquals(listOf("Riya"), money.map { it.person })
        assertTrue("not a repeat", !money.single().auto)
        assertTrue("the repeats table starts empty", repeats.isEmpty())
    }

    @Test
    fun version4DatabaseOpensWithSummariesAdded() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/4.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (e in 0 until entities.length()) {
                val entity = entities.getJSONObject(e)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO thoughts (id, text, kind, flavour, remindAt, createdAt, updatedAt, doneAt, deletedAt, isPrivate) " +
                    "VALUES (3, 'Call Riya', 'TASK', NULL, NULL, 1000, 1000, NULL, NULL, 0)"
            )
            db.version = 4
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val rows = room.thoughts().all()
        room.close()

        assertEquals(listOf("Call Riya"), rows.map { it.text })
        assertEquals("old thoughts start without a summary", null, rows.single().summary)
    }

@Test
    fun version5DatabaseOpensWithVoiceNotesAdded() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/5.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (e in 0 until entities.length()) {
                val entity = entities.getJSONObject(e)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO thoughts (id, text, kind, flavour, remindAt, createdAt, updatedAt, doneAt, deletedAt, isPrivate) " +
                    "VALUES (3, 'Call Riya', 'TASK', NULL, NULL, 1000, 1000, NULL, NULL, 0)"
            )
            db.version = 5
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val rows = room.thoughts().all()
        room.close()

        assertEquals(listOf("Call Riya"), rows.map { it.text })
        assertEquals("old thoughts have no recording", null, rows.single().recording)
        assertEquals(false, rows.single().waitingForWords)
    }

    @Test
    fun version6DatabaseOpensWithDetailsAndLinkPreviewsAdded() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath(TEST_DB)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = JSONObject(File("schemas/io.github.harshaggarwal18.nomi.data.NomiDatabase/6.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (e in 0 until entities.length()) {
                val entity = entities.getJSONObject(e)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO thoughts (id, text, kind, flavour, remindAt, createdAt, updatedAt, doneAt, deletedAt, isPrivate, summary, recording, waitingForWords) " +
                    "VALUES (4, 'Watch youtu.be/Tk1Kq2abcd', 'TASK', NULL, NULL, 1000, 1000, NULL, NULL, 0, NULL, NULL, 0)"
            )
            db.version = 6
        }

        val room = NomiDatabase.create(context, TEST_DB)
        val rows = room.thoughts().all()
        val previews = room.previews().all()
        room.close()

        assertEquals(listOf("Watch youtu.be/Tk1Kq2abcd"), rows.map { it.text })
        assertEquals("old thoughts have no details", null, rows.single().details)
        assertEquals(false, rows.single().hidePreviews)
        assertEquals(emptyList<Any>(), previews)
    }

    private companion object {
        /**
         * Not "nomi.db": the app opens that one itself when the test starts (it clears out old
         * deleted thoughts), and the two racing over one file made this test fail now and then.
         */
        const val TEST_DB = "migration-test.db"
    }
}
