package com.swordfish.lemuroid.app.shared.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import timber.log.Timber

/**
 * Opens the system screen that grants All Files access.
 *
 * There is no runtime dialog for `MANAGE_EXTERNAL_STORAGE` — the user has to toggle it in
 * Settings — so all this can do is land them on the right page. Some OEM builds do not ship the
 * per-app screen, hence the fallback to the global list.
 */
object StorageAccessLauncher {
    fun requestAllFilesAccess(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return
        }

        val perAppIntent =
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        val allAppsIntent =
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        for (intent in listOf(perAppIntent, allAppsIntent)) {
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                Timber.w(e, "No activity for %s", intent.action)
            }
        }
    }
}
