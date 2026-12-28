package com.swordfish.lemuroid.app.shared.savesync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Syncs after a game was left without quitting it, by the Home button or another app.
 *
 * The save is written then, but the game stays open and nothing else would hear of it. The game
 * runs in a process of its own, which has no work manager, so it sends this to the main one.
 */
class GameSavedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) = SaveSyncWork.enqueueAfterGameWork(context.applicationContext)

    companion object {
        fun notify(context: Context) = context.sendBroadcast(Intent(context, GameSavedReceiver::class.java))
    }
}
