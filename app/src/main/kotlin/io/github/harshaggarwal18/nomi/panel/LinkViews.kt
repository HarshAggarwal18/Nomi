package io.github.harshaggarwal18.nomi.panel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Links
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.LinkPreviewEntity
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi

/** The words to show for a thought whose links show as previews: the links themselves are left out. */
fun shownText(t: Thought, previews: Map<String, LinkPreviewEntity>): String {
    if (t.hidePreviews || t.isPrivate) return t.text
    var words = t.text
    Links.find(t.text).forEach { url ->
        // The link as it was typed may lack https:// or end differently; take out what's there.
        val bare = url.removePrefix("https://")
        words = words.replace(url, " ").replace("http://$bare", " ").replace(bare, " ")
    }
    words = words.replace(Regex("[ \\t]{2,}"), " ").trim()
    if (words.isNotEmpty()) return words
    // Only a link: its page title says what it is.
    val first = t.links.firstOrNull() ?: return t.text
    return previews[first]?.title ?: Links.site(first)
}

/** The links a row shows as previews (none for private thoughts or ones with previews removed). */
fun previewLinks(t: Thought): List<String> = if (t.isPrivate || t.hidePreviews) emptyList() else t.links

fun openLink(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(context, "No app here can open this link.", Toast.LENGTH_SHORT).show() }
}

fun copyLink(context: Context, url: String) {
    val clip = context.getSystemService(ClipboardManager::class.java)
    clip?.setPrimaryClip(ClipData.newPlainText("Link", url))
    // Android 13+ shows its own "Copied" bubble.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
}

@Composable
fun CopyButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clickable(role = Role.Button, onClickLabel = "Copy link", onClick = onClick)
            .semantics { contentDescription = "Copy link" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Copy, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(16.dp)) }
}

/** The page's picture, decrypted from the phone's storage. Empty until it's ready. */
@Composable
private fun PreviewPicture(name: String?, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val previews = LocalContext.current.graph.previews
    val bitmap by produceState(name?.let { previews.pictureNow(it) }, name) {
        if (name != null && value == null) value = previews.picture(name)
    }
    Box(modifier.size(width, height).background(Nomi.Line), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width, height))
        } else {
            Icon(Icons.Link, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun rememberPreview(url: String): LinkPreviewEntity? {
    val all by LocalContext.current.graph.previews.all.collectAsState()
    return all[url]
}

/**
 * Simple view: one slim line for a link, with a small picture, the page's title and its site.
 * Tap opens it; hold copies it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LinkStrip(url: String, modifier: Modifier = Modifier, height: Dp = 40.dp, trailing: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    val p = rememberPreview(url)
    val title = p?.title ?: Links.site(url)
    val site = p?.site ?: Links.site(url)
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(Nomi.Mist)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open link",
                onLongClickLabel = "Copy link",
                onLongClick = { copyLink(context, url) },
                onClick = { openLink(context, url) },
            )
            .semantics(mergeDescendants = true) { contentDescription = "Link: $title, $site" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (p?.image != null) {
            PreviewPicture(p.image, height * 1.6f, height)
        } else {
            Box(Modifier.size(height).background(Nomi.Line), contentAlignment = Alignment.Center) {
                Icon(Icons.Link, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(16.dp))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Nomi.Cocoa, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (title != site) Text(site, style = MaterialTheme.typography.labelSmall, color = Nomi.Muted, maxLines = 1)
        }
        trailing?.invoke()
    }
}

/** Detailed view: a bigger card, the page's picture beside a two-line title. Tap opens; hold copies. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LinkCard(url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val p = rememberPreview(url)
    val title = p?.title ?: Links.site(url)
    val site = p?.site ?: Links.site(url)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Nomi.White)
            .border(1.5.dp, Nomi.Line, RoundedCornerShape(14.dp))
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open link",
                onLongClickLabel = "Copy link",
                onLongClick = { copyLink(context, url) },
                onClick = { openLink(context, url) },
            )
            .semantics(mergeDescendants = true) { contentDescription = "Link: $title, $site" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (p?.image != null) {
            PreviewPicture(p.image, 112.dp, 63.dp)
        } else {
            Box(Modifier.size(width = 63.dp, height = 63.dp).background(Nomi.Mist), contentAlignment = Alignment.Center) {
                Icon(Icons.Link, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Nomi.Cocoa, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(site, style = MaterialTheme.typography.labelSmall, color = Nomi.Muted, maxLines = 1)
        }
    }
}

/** A row's links, as strips (Simple) or cards (Detailed). Up to 3, then "+N more links". [copy] adds a Copy button to each. */
@Composable
fun RowLinks(t: Thought, big: Boolean, modifier: Modifier = Modifier, copy: Boolean = false) {
    val context = LocalContext.current
    val links = previewLinks(t)
    if (links.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        links.take(if (copy) links.size else 3).forEach { url ->
            when {
                copy -> LinkStrip(url) { CopyButton { copyLink(context, url) } }
                big -> LinkCard(url)
                else -> LinkStrip(url)
            }
        }
        if (!copy && links.size > 3) Text("+${links.size - 3} more links", style = MaterialTheme.typography.labelSmall, color = Nomi.Muted)
    }
}
