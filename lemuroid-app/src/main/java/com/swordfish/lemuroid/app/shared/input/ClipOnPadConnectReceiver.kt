package com.swordfish.lemuroid.app.shared.input

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.InputDevice
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainActivity
import com.swordfish.lemuroid.lib.input.remap.ClipOnPads
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * Offers to open RetroFork when the clip-on pad connects.
 *
 * **A notification rather than opening the app itself.** Since Android 10 an app cannot start an
 * activity from the background, and a broadcast receiver is the background. The documented way
 * around it is the "Display over other apps" grant, which is a heavy thing to ask for — and asked
 * for once, it applies forever, to everything. A notification costs one tap and no special access,
 * and on the lock screen it is one tap from there too.
 *
 * Listens for `ACL_CONNECTED` rather than for an input device appearing, because the point is to
 * work when the app is *not* running: an `InputManager` listener needs something alive to hold it,
 * and nothing is. A manifest-declared receiver is what the system will start a process for.
 */
class ClipOnPadConnectReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) {
            return
        }

        val applicationContext = context.applicationContext

        if (!isEnabled(applicationContext)) {
            return
        }

        if (!isClipOnPad(intent)) {
            return
        }

        // Nothing to offer someone already looking at the app. Note this only sees *this* process:
        // a game runs in `:game`, so connecting a pad mid-game would still post. Rare enough to
        // accept — a pad is normally clipped on before a game is started, not during one.
        if (isForeground()) {
            return
        }

        notifyConnected(applicationContext)
    }

    private fun isEnabled(context: Context): Boolean =
        SharedPreferencesHelper
            .getSharedPreferences(context)
            .getBoolean(context.getString(R.string.pref_key_launch_on_controller_connect), false)

    /**
     * Two ways to recognise the pad, because at this instant either one can be the only one
     * available: the Bluetooth name arrives with the broadcast but needs the `BLUETOOTH_CONNECT`
     * grant to read, while the vendor and product need the HID device to have finished registering,
     * which it may not have. Whichever answers first is enough.
     */
    private fun isClipOnPad(intent: Intent): Boolean {
        val advertisedName =
            runCatching {
                @Suppress("DEPRECATION")
                intent
                    .getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    ?.name
            }.getOrNull()

        if (ClipOnPads.isClipOnBluetoothName(advertisedName)) {
            return true
        }

        return runCatching {
            InputDevice.getDeviceIds()
                .map { InputDevice.getDevice(it) }
                .filterNotNull()
                .any { ClipOnPads.isClipOn(it.vendorId, it.productId) }
        }.getOrDefault(false)
    }

    private fun isForeground(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }

    private fun notifyConnected(context: Context) {
        createChannel(context)

        val intent =
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }

        val contentIntent =
            PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        // Three things make the banner taller, none of them a custom layout: an action row, an
        // app-icon block down the right, and an expanded body for when it is pulled open. The
        // system caps a collapsed notification's height, so this is as large as one gets without
        // a full-screen intent — which takes over the screen only while the phone is locked, and
        // needs its own special-access grant to do even that.
        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_lemuroid_tiny)
                .setLargeIcon(appIconBitmap(context))
                .setContentTitle(context.getString(R.string.controller_connected_notification_title))
                .setContentText(context.getString(R.string.controller_connected_notification_message))
                .setStyle(
                    NotificationCompat
                        .BigTextStyle()
                        .bigText(context.getString(R.string.controller_connected_notification_expanded)),
                )
                .addAction(
                    NotificationCompat.Action(
                        null,
                        context.getString(R.string.controller_connected_notification_open),
                        contentIntent,
                    ),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                // The only thing that makes this bigger than a row in the shade, and it does so
                // exactly when it is most wanted: a locked phone, picked up with the pad already
                // clipped on, opens straight into the library. Unlocked, the system demotes it back
                // to the banner — so this is never worse than not setting it, only sometimes
                // better. Needs the special access named in the manifest to do anything at all.
                .setFullScreenIntent(contentIntent, true)
                .build()

        // Throws rather than returns if POST_NOTIFICATIONS was refused, and there is nothing to do
        // about that here — the offer is simply not made.
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    /**
     * The launcher icon, rasterised.
     *
     * `decodeResource` cannot be used: from API 26 the icon resolves to the adaptive XML in
     * `mipmap-anydpi-v26` rather than to any of the PNGs beside it, and `BitmapFactory` returns
     * null for a drawable it has to inflate. Drawing it into a bitmap works for both kinds, so
     * there is no version branch to get wrong.
     */
    private fun appIconBitmap(context: Context): Bitmap? =
        runCatching {
            val drawable = checkNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_retrofork_dark))
            val size =
                context.resources.getDimensionPixelSize(
                    android.R.dimen.notification_large_icon_width,
                )

            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
            bitmap
        }.getOrNull()

    /**
     * Its own channel, at high importance.
     *
     * The app's default channel is `IMPORTANCE_MIN` — right for a background sync, useless here,
     * where the whole value is that it appears in front of whatever is on screen the moment the pad
     * clips on. A separate channel also lets this one be silenced on its own.
     */
    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_controller_name),
                NotificationManager.IMPORTANCE_HIGH,
            )

        ContextCompat
            .getSystemService(context, NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "CONTROLLER_CONNECTED_CHANNEL_ID"
        private const val NOTIFICATION_ID = 5
    }
}
