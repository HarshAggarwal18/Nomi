package io.github.harshaggarwal18.nomi

import android.app.Application
import android.content.Context
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.data.Backup
import io.github.harshaggarwal18.nomi.data.DraftStore
import io.github.harshaggarwal18.nomi.data.GoogleBackup
import io.github.harshaggarwal18.nomi.data.MoneyRepository
import io.github.harshaggarwal18.nomi.data.NomiDatabase
import io.github.harshaggarwal18.nomi.data.SettingsStore
import io.github.harshaggarwal18.nomi.data.Summaries
import io.github.harshaggarwal18.nomi.data.ThoughtRepository
import io.github.harshaggarwal18.nomi.reminders.Notifications
import io.github.harshaggarwal18.nomi.reminders.ReminderScheduler
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NomiApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        // The avatar, outfit and colours follow settings everywhere, from the first frame.
        graph.settings.watch { s ->
            // Your own picture first, so the outfit is ready to draw when the look changes.
            graph.dressCustom(s)
            NomiArt.use(s.avatar, s.outfit)
        }
        // A new size or position for your own outfit redraws it everywhere.
        graph.scope.launch { graph.outfits.all.collect { graph.dressCustom(graph.settings.current) } }
        Notifications.createChannels(this)
        io.github.harshaggarwal18.nomi.ui.Sounds.init(this)
        graph.scope.launch(Dispatchers.IO) { graph.repo.purgeOld() }
        graph.scope.launch(Dispatchers.IO) { runCatching { graph.money.catchUp() } }
        graph.backup.keepUpToDate(graph.scope)
        graph.google.keepUpToDate(graph.scope)
        graph.summaries.watch()
        graph.voiceNotes.processSoon()
        graph.scope.launch(Dispatchers.IO) { runCatching { graph.voiceNotes.cleanUp() } }
        graph.scope.launch(Dispatchers.IO) { graph.clearFinished() }
        // Link previews for thoughts as they change; ones no thought uses any more are removed.
        graph.scope.launch { graph.repo.live.collect { graph.previews.want(it) } }
        graph.scope.launch(Dispatchers.IO) {
            runCatching { graph.previews.cleanUp(graph.repo.live.first() + graph.repo.deleted.first()) }
        }
    }
}

/** Everything the app shares, built once. Small enough that no DI library is needed. */
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** Nomi's keys: the database's, the draft's and the backup password's. */
    val vault = io.github.harshaggarwal18.nomi.data.Vault(context)
    val db = NomiDatabase.create(context, vault = vault)
    val reminders = ReminderScheduler(context)
    val repo = ThoughtRepository(db.thoughts(), reminders)
    val money = MoneyRepository(db)
    val settings = SettingsStore(context)
    val backup = Backup(context, db, settings, repo, vault)
    val google = GoogleBackup(context, db, settings, backup)
    val drafts = DraftStore(context, vault).also { it.save(it.current, it.isPrivate) } // re-saves an old plain draft encrypted
    val events = AppEvents()
    val voiceNotes = io.github.harshaggarwal18.nomi.data.VoiceNotes(context, repo, vault)
    val previews = io.github.harshaggarwal18.nomi.data.LinkPreviews(context, db.previews(), vault, scope)
    val updates = io.github.harshaggarwal18.nomi.data.UpdateCheck()
    /** Outfits made from your own pictures. */
    val outfits = io.github.harshaggarwal18.nomi.data.CustomOutfits(context, vault)
    /** The picture of your own being worn; the floating bubble redraws when it changes. */
    val customLook = MutableStateFlow<NomiArt.CustomLook?>(null)

    /** Picture and colours for what is worn: your own picture, and the app themed from it if that's on. */
    fun dressCustom(s: io.github.harshaggarwal18.nomi.data.NomiSettings) {
        val look = runCatching { outfits.look(s.avatar, s.outfit) }.getOrNull()
        NomiArt.useCustom(look)
        customLook.value = look
        val themed = if (look != null && s.themeFromPicture) runCatching { outfits.theme(look.id) }.getOrNull() else null
        Palette.use(s.avatar, themed?.let { pictureColors(it) })
    }

    // The same colours keep the same palette object, so screens don't redraw for nothing.
    private var lastTheme: Pair<io.github.harshaggarwal18.nomi.core.PictureTheme.Colors, io.github.harshaggarwal18.nomi.ui.PaletteColors>? = null
    private fun pictureColors(c: io.github.harshaggarwal18.nomi.core.PictureTheme.Colors): io.github.harshaggarwal18.nomi.ui.PaletteColors {
        lastTheme?.let { (from, made) -> if (from == c) return made }
        return Palette.fromPicture(c).also { lastTheme = c to it }
    }
    val summaries = Summaries(context, repo, settings, scope, cloud = {
        voiceNotes.gemini()?.let { g -> io.github.harshaggarwal18.nomi.data.SummaryMaker { text -> kotlinx.coroutines.withContext(Dispatchers.IO) { g.summarize(text) } } }
    })

    /** Finished tasks that are old enough go to Recently deleted, as set in settings. */
    suspend fun clearFinished(): List<Long> = runCatching {
        repo.clearFinished(settings.current.clearDone.after, java.time.LocalDateTime.now())
    }.getOrDefault(emptyList())
}

val Context.graph: AppGraph get() = (applicationContext as NomiApp).graph

/** Things that happened, so the bubble can react with the right face. */
sealed interface NomiEvent {
    data class Saved(val id: Long, val flavour: Flavour?, val text: String, val isPrivate: Boolean = false) : NomiEvent
    data object AllDone : NomiEvent
    data class ReminderDue(val id: Long) : NomiEvent
    data object HideBubble : NomiEvent
}

class AppEvents {
    private val _events = MutableSharedFlow<NomiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<NomiEvent> = _events.asSharedFlow()

    private val _panelOpen = MutableStateFlow(false)
    /** True while the list or quick add is on screen. */
    val panelOpen: StateFlow<Boolean> = _panelOpen.asStateFlow()

    private val _closePanel = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** The bubble was tapped while the panel was open: the panel closes itself. */
    val closePanel: SharedFlow<Unit> = _closePanel.asSharedFlow()

    private val _voiceActive = MutableStateFlow(false)
    /** True while Nomi is listening because its bubble is being held. The bubble stays visible then. */
    val voiceActive: StateFlow<Boolean> = _voiceActive.asStateFlow()

    private val _holding = MutableStateFlow(false)
    /**
     * True while a finger is on the bubble after a hold. Letting go stops listening, if it has
     * started; a very short hold instead listens until you stop talking.
     */
    val holding: StateFlow<Boolean> = _holding.asStateFlow()

    fun setVoiceActive(active: Boolean) {
        _voiceActive.value = active
    }

    fun setHolding(down: Boolean) {
        _holding.value = down
    }

    fun emit(event: NomiEvent) {
        _events.tryEmit(event)
    }

    fun setPanelOpen(open: Boolean) {
        _panelOpen.value = open
    }

    fun requestClosePanel() {
        _closePanel.tryEmit(Unit)
    }
}
