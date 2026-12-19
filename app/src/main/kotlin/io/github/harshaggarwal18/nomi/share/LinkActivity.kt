package io.github.harshaggarwal18.nomi.share

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.harshaggarwal18.nomi.core.ShareCodec
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.main.MainActivity
import io.github.harshaggarwal18.nomi.panel.PanelActivity

/**
 * The only door other apps can open. It reads what they sent, and passes on just that:
 *
 * - A Nomi link (tapped, or shared in as text): the "thoughts for you" sheet.
 * - Any other text shared to Nomi: the thinking note, with the text in it and the sending
 *   app's name on a chip.
 *
 * The panel itself is not exported, so no other app can open it in another mode (such as
 * listening) on its own.
 */
class LinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { route(intent) }
        finish()
    }

    private fun route(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                val payload = intent.dataString?.let(ShareCodec::find)
                startActivity(
                    if (payload != null) PanelActivity.incomingIntent(this, payload)
                    else Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") != true) return
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().trim()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
                ShareCodec.find(text)?.let { payload ->
                    startActivity(PanelActivity.incomingIntent(this, payload))
                    return
                }
                val words = listOf(subject, text)
                    .filter { it.isNotEmpty() }
                    .let { if (it.size == 2 && it[1].contains(it[0])) listOf(it[1]) else it }
                    .joinToString("\n")
                    .take(MAX_SHARED)
                if (words.isEmpty()) return
                // Never overwrite an unfinished thought: add below it.
                val drafts = graph.drafts
                val draft = drafts.current.trimEnd()
                drafts.save(if (draft.isEmpty()) words else draft + "\n" + words, isPrivate = draft.isNotEmpty() && drafts.isPrivate)
                startActivity(PanelActivity.typeIntent(this, senderName()))
            }
        }
    }

    /** The sending app's name, such as "Chrome", when Android tells us who it is. */
    private fun senderName(): String? = runCatching {
        val pkg = referrer?.takeIf { it.scheme == "android-app" }?.host ?: return null
        if (pkg == packageName) return null
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() }?.take(24)

    private companion object {
        const val MAX_SHARED = 2_000
    }
}
