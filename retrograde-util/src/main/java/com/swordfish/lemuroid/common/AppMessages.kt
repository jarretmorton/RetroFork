package com.swordfish.lemuroid.common

import android.app.Activity
import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Short messages, shown by the app's own screens instead of by Android.
 *
 * A toast is drawn by the system near the bottom of the display, which is exactly where a clip-on
 * pad sits, so with one attached nobody ever saw them. A screen that can show a message itself
 * registers here; anything else still gets a toast.
 */
object AppMessages {
    private val screens = CopyOnWriteArraySet<Activity>()
    private val pending = Channel<String>(Channel.BUFFERED)

    /** Each message goes to one collector, so only the screen in front should be collecting. */
    val messages: Flow<String> = pending.receiveAsFlow()

    fun register(screen: Activity) {
        screens.add(screen)
    }

    fun unregister(screen: Activity) {
        screens.remove(screen)
    }

    /** Shows [text] on [screen] itself. */
    fun show(
        screen: Activity,
        text: String,
        toastLength: Int = Toast.LENGTH_SHORT,
    ) {
        if (screen !in screens || !pending.trySend(text).isSuccess) {
            Toast.makeText(screen, text, toastLength).show()
        }
    }

    /** For an activity that is closing: shows [text] on the screen it came from. */
    fun showOnReturn(
        context: Context,
        text: String,
    ) {
        if (screens.isEmpty() || !pending.trySend(text).isSuccess) {
            Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
        }
    }
}
