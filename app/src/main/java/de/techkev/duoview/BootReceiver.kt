package de.techkev.duoview

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.techkev.duoview.config.Config

/**
 * Startet DuoView nach dem Hochfahren. Fire OS ignoriert oder vergisst die Launcher-Wahl manchmal,
 * das hier ist das Sicherheitsnetz. Auf Android 9 dürfen Receiver noch Activities starten.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in BOOT_ACTIONS) return
        if (!Config.of(context).startOnBoot) return
        try {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (t: Throwable) {
            Log.w("DuoView", "Start nach Boot fehlgeschlagen", t)
        }
    }

    private companion object {
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
        )
    }
}
