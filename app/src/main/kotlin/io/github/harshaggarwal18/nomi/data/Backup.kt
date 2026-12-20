package io.github.harshaggarwal18.nomi.data

import io.github.harshaggarwal18.nomi.core.Repeats
import io.github.harshaggarwal18.nomi.core.RepeatEvery
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** When the backup file was last written, and why it could not be, if it could not. */
data class BackupStatus(val lastAt: Long? = null, val problem: String? = null)

/** How much a restore added. Things already in Nomi are skipped, so restoring twice adds nothing. */
data class RestoreResult(val thoughts: Int, val money: Int)

/** The backup is locked with a password this phone doesn't know yet. [sealed] is the backup, to try a password on. */
class BackupLocked(val sealed: String) : Exception("This backup is locked with a password")

/**
 * Keeps everything in a plain JSON file, "Nomi backup.json", either in a folder the person picks
 * (Documents, a Downloads subfolder) or as one file they create in Google Drive through the
 * system's Save screen. Drive's app uploads it to their Google account, so it reaches a new phone
 * too. Files there outlive the app, so after uninstalling and installing again, "Restore from a
 * backup file" brings it all back.
 *
 * Nomi itself has no internet permission and never signs in to Google: the Drive app does the
 * uploading, through Android's Storage Access Framework.
 *
 * Android's own backup is on too (see res/xml), but it runs about once a day, only while
 * charging on Wi-Fi, needs Google backup switched on, and only restores into an app signed
 * with the same key. The file is the backup the person can see and hold.
 *
 * From 0.8.0 the file is locked with the backup password (see [BackupCrypto]); without one set,
 * Nomi doesn't write backups at all. Older, plain backups can still be restored.
 */
class Backup(
    private val context: Context,
    private val db: NomiDatabase,
    private val settings: SettingsStore,
    private val repo: ThoughtRepository,
    private val vault: Vault? = null,
) {
    private val prefs = context.getSharedPreferences("nomi_backup", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(
        BackupStatus(prefs.getLong("lastAt", 0).takeIf { it > 0 }, prefs.getString("problem", null))
    )
    val status: StateFlow<BackupStatus> = _status.asStateFlow()
    private val writing = Mutex()

    /** While a folder is chosen, rewrites the file a few seconds after anything changes. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun keepUpToDate(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            settings.state.map { (it.backupFile ?: it.backupFolder) to it.backupPrivate }.distinctUntilChanged()
                .flatMapLatest { (where, _) ->
                    if (where == null) {
                        emptyFlow()
                    } else {
                        combine(db.thoughts().observeLive(), db.thoughts().observeDeleted(), db.money().observe(), db.repeats().observe()) { a, b, c, d ->
                            listOf(a, b, c, d)
                        }
                    }
                }
                .debounce(3_000)
                .collect { runCatching { writeNow() } }
        }
    }

    /** Everything as JSON. [savedAt] is left out when only checking whether anything changed. */
    suspend fun json(includePrivate: Boolean, savedAt: Long? = System.currentTimeMillis()): String = withContext(Dispatchers.IO) {
        val thoughts = JSONArray()
        db.thoughts().all().filter { includePrivate || !it.isPrivate }.forEach { t ->
            thoughts.put(
                JSONObject().apply {
                    put("text", t.text)
                    put("kind", t.kind)
                    putOpt("flavour", t.flavour)
                    putOpt("remindAt", t.remindAt)
                    put("createdAt", t.createdAt)
                    put("updatedAt", t.updatedAt)
                    putOpt("doneAt", t.doneAt)
                    putOpt("deletedAt", t.deletedAt)
                    put("isPrivate", t.isPrivate)
                    t.summary?.let { put("summary", it) }
                    t.details?.let { put("details", it) }
                    if (t.hidePreviews) put("hidePreviews", true)
                }
            )
        }
        val money = JSONArray()
        db.money().all().forEach { m ->
            money.put(
                JSONObject().apply {
                    put("person", m.person)
                    put("amountMinor", m.amountMinor)
                    put("way", m.way)
                    put("date", java.time.LocalDate.ofEpochDay(m.date).toString())
                    put("note", m.note)
                    put("createdAt", m.createdAt)
                    put("updatedAt", m.updatedAt)
                    if (m.auto) put("auto", true)
                }
            )
        }
        val repeats = JSONArray()
        db.repeats().all().forEach { r ->
            repeats.put(
                JSONObject().apply {
                    put("person", r.person)
                    put("amountMinor", r.amountMinor)
                    put("way", r.way)
                    put("every", r.every)
                    put("start", java.time.LocalDate.ofEpochDay(r.start).toString())
                    put("added", r.added)
                    putOpt("times", r.times)
                    put("note", r.note)
                    put("stopped", r.stopped)
                    put("createdAt", r.createdAt)
                    put("updatedAt", r.updatedAt)
                }
            )
        }
        JSONObject().apply {
            put("app", "Nomi")
            put("format", FORMAT)
            putOpt("savedAt", savedAt)
            put("thoughts", thoughts)
            put("money", money)
            put("moneyRepeats", repeats)
        }.toString(1)
    }

    /**
     * The backup as it is written anywhere: locked with the backup password. Null when no
     * password is set yet, so nothing readable is ever written.
     */
    suspend fun sealed(includePrivate: Boolean): String? {
        val v = vault ?: return json(includePrivate)
        val key = v.backupKey() ?: return null
        return io.github.harshaggarwal18.nomi.core.BackupCrypto.seal(json(includePrivate), key)
    }

    /** Changes with the password, so a new password rewrites the backups straight away. */
    fun keyMark(): Int = vault?.backupKey()?.saltText?.hashCode() ?: 0

    /** Writes the backup file now. False, with [BackupStatus.problem] set, when it could not. */
    suspend fun writeNow(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        writing.withLock {
            val s = settings.current
            val file = s.backupFile
            val where = file ?: s.backupFolder ?: return@withLock false
            val fingerprint = (json(s.backupPrivate, savedAt = null).hashCode() * 31 + where.hashCode()) * 31 + keyMark()
            if (!force && fingerprint == prefs.getInt("fingerprint", 0) && _status.value.problem == null && _status.value.lastAt != null) {
                return@withLock true
            }
            val locked = sealed(s.backupPrivate)
            val ok = locked != null && runCatching {
                val target = if (file != null) file.toUri() else fileIn(where.toUri())
                write(target, locked.toByteArray())
            }.isSuccess
            val now = System.currentTimeMillis()
            val problem = when {
                locked == null -> NEEDS_PASSWORD
                file != null -> "Can't reach the backup file. Choose it again."
                else -> "Can't reach the backup folder. Choose it again."
            }
            _status.value = if (ok) BackupStatus(now, null) else _status.value.copy(problem = problem)
            prefs.edit {
                if (ok) {
                    putLong("lastAt", now)
                    putInt("fingerprint", fingerprint)
                    remove("problem")
                } else {
                    putString("problem", _status.value.problem)
                }
            }
            ok
        }
    }

    /** Saves a one-off copy to a file the person just created with the system's "Save" screen. */
    suspend fun saveCopy(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val locked = sealed(settings.current.backupPrivate) ?: return@withContext false
        runCatching { write(uri, locked.toByteArray()) }.isSuccess
    }

    /** Where a single backup file lives, for the settings screen: "Google Drive", or the file's name. */
    fun fileName(file: String): String {
        val uri = file.toUri()
        if (uri.authority.orEmpty().startsWith(DRIVE_AUTHORITY)) return "Google Drive"
        return runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "your backup file"
    }

    /** The chosen folder's name, such as "Documents", for the settings screen. */
    fun folderName(folder: String): String? = runCatching {
        val tree = folder.toUri()
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** Adds everything in a backup file that Nomi does not already have. Throws when the file is not a Nomi backup. */
    suspend fun restore(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { readAtMost(it, MAX_FILE_BYTES) }
            ?: error("Could not open the file")
        restore(text)
    }

    /** The same, from a backup's text, such as the copy in Google Drive. */
    suspend fun restore(text: String): RestoreResult = withContext(Dispatchers.IO) {
        require(text.length <= MAX_FILE_BYTES) { "Backup too big" }
        val plain = if (io.github.harshaggarwal18.nomi.core.BackupCrypto.isSealed(text)) {
            // A locked backup: open it with a key this phone has for it, or ask for the password.
            val (salt, _) = io.github.harshaggarwal18.nomi.core.BackupCrypto.saltOf(text)
            val key = vault?.backupKeyFor(salt) ?: throw BackupLocked(text)
            try {
                io.github.harshaggarwal18.nomi.core.BackupCrypto.open(text, key)
            } catch (e: io.github.harshaggarwal18.nomi.core.BackupCrypto.WrongPassword) {
                throw BackupLocked(text)
            }
        } else {
            text
        }
        val root = JSONObject(plain)
        require(root.optString("app") == "Nomi") { "Not a Nomi backup" }
        val thoughts = root.optJSONArray("thoughts") ?: JSONArray()
        val money = root.optJSONArray("money") ?: JSONArray()
        var addedThoughts = 0
        var addedMoney = 0
        db.withTransaction {
            val haveThoughts = db.thoughts().all().map { it.text to it.createdAt }.toHashSet()
            for (i in 0 until thoughts.length()) {
                val o = thoughts.optJSONObject(i) ?: continue
                val text1 = o.optString("text").trim()
                val created = o.optLong("createdAt", 0)
                if (text1.isEmpty() || created <= 0 || !haveThoughts.add(text1 to created)) continue
                db.thoughts().insert(
                    ThoughtEntity(
                        text = text1,
                        kind = if (o.optString("kind") == "NOTE") "NOTE" else "TASK",
                        flavour = o.optString("flavour").takeIf { it.isNotEmpty() },
                        remindAt = o.longOrNull("remindAt"),
                        createdAt = created,
                        updatedAt = o.optLong("updatedAt", created),
                        doneAt = o.longOrNull("doneAt"),
                        deletedAt = o.longOrNull("deletedAt"),
                        isPrivate = o.optBoolean("isPrivate", false),
                        summary = o.optString("summary").trim().takeIf { it.isNotEmpty() },
                        details = o.optString("details").trim().takeIf { it.isNotEmpty() },
                        hidePreviews = o.optBoolean("hidePreviews", false),
                    )
                )
                addedThoughts++
            }
            val haveMoney = db.money().all().map { listOf(it.person, it.amountMinor, it.way, it.date, it.createdAt) }.toHashSet()
            for (i in 0 until money.length()) {
                val o = money.optJSONObject(i) ?: continue
                val person = o.optString("person").trim()
                val amount = o.optLong("amountMinor", 0)
                val way = if (o.optString("way") == "GOT") "GOT" else "GAVE"
                val date = runCatching { java.time.LocalDate.parse(o.optString("date")).toEpochDay() }.getOrNull() ?: continue
                val created = o.optLong("createdAt", 0)
                if (person.isEmpty() || amount <= 0 || !haveMoney.add(listOf(person, amount, way, date, created))) continue
                db.money().insert(
                    MoneyEntity(
                        person = person,
                        amountMinor = amount,
                        way = way,
                        date = date,
                        note = o.optString("note"),
                        createdAt = created,
                        updatedAt = o.optLong("updatedAt", created),
                        auto = o.optBoolean("auto", false),
                    )
                )
                addedMoney++
            }
            // Repeats: one already here keeps going from whichever copy got further.
            val repeats = root.optJSONArray("moneyRepeats") ?: JSONArray()
            val haveRepeats = db.repeats().all().associateBy { it.toRepeat().let(Repeats::key) }
            for (i in 0 until repeats.length()) {
                val o = repeats.optJSONObject(i) ?: continue
                val person = o.optString("person").trim()
                val amount = o.optLong("amountMinor", 0)
                val start = runCatching { java.time.LocalDate.parse(o.optString("start")).toEpochDay() }.getOrNull() ?: continue
                val every = RepeatEvery.entries.firstOrNull { it.name == o.optString("every") } ?: continue
                if (person.isEmpty() || amount <= 0) continue
                val created = o.optLong("createdAt", 0)
                val row = MoneyRepeatEntity(
                    person = person,
                    amountMinor = amount,
                    way = if (o.optString("way") == "GOT") "GOT" else "GAVE",
                    every = every.name,
                    start = start,
                    added = o.optInt("added", 0).coerceAtLeast(0),
                    times = if (o.has("times") && !o.isNull("times")) o.optInt("times").coerceIn(1, Repeats.MOST_TIMES) else null,
                    note = o.optString("note"),
                    stopped = o.optBoolean("stopped", false),
                    createdAt = created,
                    updatedAt = o.optLong("updatedAt", created),
                )
                val here = haveRepeats[row.toRepeat().let(Repeats::key)]
                if (here == null) {
                    db.repeats().insert(row)
                } else {
                    db.repeats().update(here.copy(added = maxOf(here.added, row.added), stopped = here.stopped || row.stopped))
                }
            }
        }
        repo.rescheduleAll()
        RestoreResult(addedThoughts, addedMoney)
    }

    /** Finds "Nomi backup.json" in the folder, or creates it. */
    private fun fileIn(tree: Uri): Uri {
        val resolver = context.contentResolver
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        resolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == FILE_NAME) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
        return DocumentsContract.createDocument(resolver, parent, "application/json", FILE_NAME)
            ?: error("Could not create the backup file")
    }

    /** Replaces the file's contents. Some storage apps refuse "truncate", so fall back to plain write. */
    private fun write(uri: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val stream = listOf("wt", "rwt", "w").firstNotNullOfOrNull { mode ->
            runCatching { resolver.openOutputStream(uri, mode) }.getOrNull()
        } ?: error("Could not write the backup file")
        stream.use { it.write(bytes) }
    }

    private fun readAtMost(input: InputStream, max: Int): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= max) { "The file is too big to be a Nomi backup" }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun JSONObject.longOrNull(key: String): Long? = if (has(key) && !isNull(key)) optLong(key) else null

    companion object {
        const val FILE_NAME = "Nomi backup.json"
        /** Google Drive's storage provider; its files are uploaded to the person's Google account. */
        private const val DRIVE_AUTHORITY = "com.google.android.apps.docs"
        const val FORMAT = 1
        const val NEEDS_PASSWORD = "Set a backup password so your backup is locked. Nomi won't back up until you do."
        private const val MAX_FILE_BYTES = 20 * 1024 * 1024
    }
}
