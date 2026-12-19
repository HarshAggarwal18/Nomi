package io.github.harshaggarwal18.nomi.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.Motion
import io.github.harshaggarwal18.nomi.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Lively, Calm or Still, made still by battery saver (if followed) or by "remove animations". */
fun Context.currentMotion(): Motion {
    val settings = graph.settings.current
    val saver = settings.followBatterySaver && getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    val noAnimations = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    return if (saver || noAnimations) Motion.STILL else settings.motion
}

/**
 * Plays one of Nomi's moments once, then calls [onEnd]. When motion does not allow it, on
 * Android 8, or for an avatar without that animation, shows its still picture for a moment instead.
 * A new [key] plays it again.
 */
@Composable
fun NomiMoment(moment: Moment, size: Dp, modifier: Modifier = Modifier, key: Any = Unit, @DrawableRes rest: Int? = null, onEnd: () -> Unit = {}) {
    val context = LocalContext.current
    val res = NomiArt.animation(moment)
    val still = rest ?: NomiArt.still(moment)
    val latestEnd by rememberUpdatedState(onEnd)
    val animate = remember(moment, res, key) {
        res != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && context.currentMotion().allows(moment)
    }
    var drawable by remember(moment, res, key) { mutableStateOf<Drawable?>(null) }
    var done by remember(moment, res, key) { mutableStateOf(false) }

    LaunchedEffect(moment, res, key) {
        if (!animate || res == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            delay(STILL_MS)
            done = true
            latestEnd()
            return@LaunchedEffect
        }
        // Decoding reads the file, so it happens off the main thread.
        val decoded = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, res)) }.getOrNull()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && decoded is AnimatedImageDrawable) {
            decoded.repeatCount = 0
            drawable = decoded
        } else {
            delay(STILL_MS)
            done = true
            latestEnd()
        }
    }

    val playing = drawable
    if (playing == null || done) {
        NomiPicture(still, size, modifier)
        return
    }
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        modifier = modifier.size(size),
        update = { view ->
            if (view.drawable !== playing) {
                view.setImageDrawable(playing)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && playing is AnimatedImageDrawable) {
                    playing.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                        override fun onAnimationEnd(d: Drawable?) {
                            done = true
                            latestEnd()
                        }
                    })
                    playing.start()
                }
            }
        },
    )
    DisposableEffect(playing) {
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && playing is AnimatedImageDrawable) {
                playing.clearAnimationCallbacks()
                playing.stop()
            }
        }
    }
}

private const val STILL_MS = 1_300L
