package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import timber.log.Timber

/**
 * Which launcher icon is showing.
 *
 * Android has no API for changing an app's icon. What it does have is `activity-alias`: several
 * aliases of the same activity, each with its own icon, exactly one enabled. The launcher shows
 * whichever is enabled, so "changing the icon" is really switching which alias exists.
 *
 * Two consequences worth knowing:
 *
 * - **The icon disappears and comes back.** Most launchers redraw within a second or two, but some
 *   drop it to the end of the drawer or briefly show a placeholder. That is the launcher's
 *   behaviour, not something this code can smooth over.
 * - **The order matters.** Enable the new alias before disabling the old one. Doing it the other
 *   way round leaves a moment with no enabled launcher entry at all, and some launchers take that
 *   as the app being uninstalled.
 */
enum class LauncherIcon(val alias: String) {
    /** Light device on a dark background. The default. */
    DARK("com.swordfish.lemuroid.app.LauncherDark"),

    /** Dark device on a light background. */
    LIGHT("com.swordfish.lemuroid.app.LauncherLight"),
    ;

    companion object {
        val DEFAULT = DARK

        fun current(context: Context): LauncherIcon {
            val packageManager = context.packageManager
            return entries.firstOrNull { icon ->
                val state = packageManager.getComponentEnabledSetting(icon.component(context))
                state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: DEFAULT
        }

        /**
         * Reads the manifest rather than a preference deliberately: the enabled alias *is* the
         * state, and a preference could disagree with it after a reinstall or a restore. One
         * source of truth, and it is the one the launcher actually reads.
         */
        fun apply(
            context: Context,
            icon: LauncherIcon,
        ) {
            val packageManager = context.packageManager
            if (current(context) == icon) return

            runCatching {
                packageManager.setComponentEnabledSetting(
                    icon.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )

                entries.filter { it != icon }.forEach {
                    packageManager.setComponentEnabledSetting(
                        it.component(context),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }.onFailure {
                Timber.e(it, "Could not switch the launcher icon to %s", icon)
            }
        }
    }

    private fun component(context: Context) = ComponentName(context.packageName, alias)
}
