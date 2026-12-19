package io.github.harshaggarwal18.nomi.main

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.harshaggarwal18.nomi.data.AppIcon

/**
 * Swaps the home-screen icon by turning one launcher alias on and the others off (see the
 * manifest). Done only while Nomi's own screen is not showing: on some phones, switching the
 * alias you opened the app from closes the app.
 */
object LauncherIcons {
    private const val PREFIX = "io.github.harshaggarwal18.nomi.main."

    /** Each icon's alias, and whether the manifest turns it on. */
    private val aliases = listOf(
        Triple(AppIcon.CLASSIC, PREFIX + "MainActivity", true),
        Triple(AppIcon.NOMI, PREFIX + "LauncherNomi", false),
        Triple(AppIcon.PONI, PREFIX + "LauncherPoni", false),
    )

    fun apply(context: Context, icon: AppIcon) {
        val want = if (icon == AppIcon.MATCH) AppIcon.CLASSIC else icon
        val pm = context.packageManager
        // The new icon first, so the app is never left without one.
        val ordered = aliases.sortedByDescending { it.first == want }
        for ((which, name, onByDefault) in ordered) {
            val component = ComponentName(context.packageName, name)
            val on = which == want
            val state = runCatching { pm.getComponentEnabledSetting(component) }.getOrNull() ?: continue
            val isOn = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && onByDefault)
            if (isOn == on) continue
            runCatching {
                pm.setComponentEnabledSetting(
                    component,
                    if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
