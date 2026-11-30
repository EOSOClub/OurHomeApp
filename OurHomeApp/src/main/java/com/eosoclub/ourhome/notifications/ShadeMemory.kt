package com.eosoclub.ourhome.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit

/**
 * Whether one of our alerts is gone from the notification shade because the
 * user put it away (swiped it, cleared all, or tapped it), or because Android
 * dropped it: a reboot, an app update and a force stop all empty the shade
 * without telling the app.
 *
 * [RequestReminders] and [HouseholdReminderAlerts] alert once per new thing
 * and never bring back an alert the user put away. Without this they couldn't
 * tell the two apart, so an alert Android dropped stayed gone for as long as
 * the same things were waiting. With it, the next check puts a dropped alert
 * back without a sound.
 */
object ShadeMemory {
    private const val PREFS = "shade_memory"

    /** Intent extra on an alert's tap and dismiss intents: its notification id. */
    const val EXTRA_ALERT_ID = "alert_id"

    private const val POSTED = "posted"
    private const val PUT_AWAY = "put_away"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(id: Int) = "alert_$id"

    /** The alert was just posted (or put back). */
    fun posted(context: Context, id: Int) = prefs(context).edit { putString(key(id), POSTED) }

    /** The user swiped it away or tapped it. */
    fun putAway(context: Context, id: Int) {
        // Only one we posted: a stray or replayed intent changes nothing.
        if (prefs(context).contains(key(id))) prefs(context).edit { putString(key(id), PUT_AWAY) }
    }

    /** Nothing to show any more, or signed out. */
    fun forget(context: Context, id: Int) = prefs(context).edit { remove(key(id)) }

    /**
     * True when we posted the alert and the user never put it away, so if it
     * isn't in the shade now, Android dropped it.
     */
    fun wasDropped(context: Context, id: Int, showing: Boolean): Boolean =
        dropped(prefs(context).getString(key(id), null), showing)

    internal fun dropped(state: String?, showing: Boolean): Boolean = !showing && state == POSTED

    /** For setDeleteIntent: tells us when the user swipes the alert away or clears all. */
    fun dismissIntent(context: Context, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, ShadeDismissReceiver::class.java).putExtra(EXTRA_ALERT_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** MainActivity was opened by [intent]: if that was a tap on one of these alerts, it's put away. */
    fun tapped(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ALERT_ID, 0)
        if (id != 0) putAway(context, id)
    }
}

/** Android's word that the user swiped an alert away (its delete intent). Not exported. */
class ShadeDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(ShadeMemory.EXTRA_ALERT_ID, 0)
        if (id != 0) ShadeMemory.putAway(context, id)
    }
}
