package io.github.harshaggarwal18.nomi.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.graph

/** Nomi's little sounds, made by tools/make_sounds.py. */
enum class Sfx(@RawRes val res: Int) {
    OPEN(R.raw.sfx_open),
    CLOSE(R.raw.sfx_close),
    /** A thought saved. */
    NOM(R.raw.sfx_nom),
    DONE(R.raw.sfx_done),
    UNDONE(R.raw.sfx_undone),
    DELETE(R.raw.sfx_delete),
    UNDO(R.raw.sfx_undo),
    COIN(R.raw.sfx_coin),
    SEND(R.raw.sfx_send),
    PUT_OFF(R.raw.sfx_putoff),
    LISTEN(R.raw.sfx_listen),
    SHAKE(R.raw.sfx_shake),
    DOCK(R.raw.sfx_dock),
    UNLOCK(R.raw.sfx_unlock),
    /** The last open task ticked off. */
    ALL_CLEAR(R.raw.sfx_allclear),
}

/**
 * Plays a sound for an action, if Settings › Sounds is on and the phone isn't on silent or
 * vibrate. They play as "sonification" (like keyboard clicks), so they follow the phone's own
 * volume and never interrupt music for long.
 */
object Sounds {
    private var pool: SoundPool? = null
    private val ids = mutableMapOf<Sfx, Int>()
    private val ready = mutableSetOf<Int>()
    private var context: Context? = null

    /** Loads every sound once, when the app starts. */
    fun init(context: Context) {
        if (pool != null) return
        this.context = context.applicationContext
        val p = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(ready) { ready += id } }
        Sfx.entries.forEach { ids[it] = p.load(context, it.res, 1) }
        pool = p
    }

    fun play(sfx: Sfx) {
        val c = context ?: return
        if (!c.graph.settings.current.sounds) return
        val audio = c.getSystemService(AudioManager::class.java)
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val id = ids[sfx] ?: return
        if (synchronized(ready) { id !in ready }) return
        pool?.play(id, 0.7f, 0.7f, 1, 0, 1f)
    }
}
