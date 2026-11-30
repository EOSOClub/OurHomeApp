package com.eosoclub.ourhome.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.eosoclub.ourhome.OurHomeApp
import com.eosoclub.ourhome.MainActivity
import com.eosoclub.ourhome.R
import com.eosoclub.ourhome.data.HouseholdRequest
import com.eosoclub.ourhome.data.Permission
import com.eosoclub.ourhome.data.UnauthorizedException
import com.eosoclub.ourhome.data.can
import com.eosoclub.ourhome.data.awaitingAcceptanceBy
import com.eosoclub.ourhome.data.canApproveMedia
import com.eosoclub.ourhome.data.defaultRequestModules
import com.eosoclub.ourhome.data.defaultAccess
import com.eosoclub.ourhome.data.Features
import com.eosoclub.ourhome.data.summary
import com.eosoclub.ourhome.location.Geofences
import com.eosoclub.ourhome.location.LiveChecks
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * "Requests are waiting for you" reminders, plus the shared check that also
 * drives [DeadlineReminders], [BugReportAlerts], [AppUpdateAlerts] and
 * [HouseholdReminderAlerts].
 *
 * A WorkManager job polls the server every [INTERVAL_HOURS] while the user is
 * signed in, and clears the notification once nothing awaits the user's
 * acceptance. Android may defer runs in battery saver / Doze, so timing is
 * approximate.
 *
 * With instant alerts set up ([Push]), the server also wakes the phone when
 * something changes and [checkNow] runs the same check at once.
 *
 * Either way a request alerts once: a run alerts only when a request is
 * waiting that the last notification didn't list. With nothing new it keeps a
 * notification that's still showing current, silently, and never brings back
 * one the user swiped away. (Until 2026-11-30 the hourly run re-posted and
 * alerted again every hour while anything was waiting; the owner asked for
 * that to stop.)
 */
object RequestReminders {
    const val INTERVAL_HOURS = 1L
    private const val WORK_NAME = "request-reminders"
    private const val NOW_WORK_NAME = "request-reminders-now"
    private const val KEY_FROM_PUSH = "from_push"
    private const val CHANNEL_ID = "requests"
    private const val NOTIFICATION_ID = 1001
    /** MainActivity PendingIntent codes: 0 Stay connected / push test, 1 bugs, 2 deadlines,
     *  3 app update, 5 household reminders, 6 store, 7 live check, 9 home chores, 2000+ quick scans. */
    private const val PENDING_CODE = 8
    private const val PREFS = "request_reminders"
    private const val KEY_SHOWN = "shown_ids"
    private const val TAG = "RequestReminders"

    /** Intent extra asking MainActivity to open the Requests tab. */
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_REQUESTS = "requests"

    /**
     * Intent extra next to [EXTRA_OPEN_TAB]: an id new for every notification
     * built ([nextTapId]), so MainActivity can tell a new tap from Android
     * handing back the intent of one it already followed (data/LaunchTab.kt).
     * Every PendingIntent carrying a tab uses FLAG_UPDATE_CURRENT, so a
     * rebuilt notification always carries its new id.
     */
    const val EXTRA_TAP_ID = "tap_id"
    private val lastTapId = AtomicLong(0)

    /** The build time in ms, made unique within this process (never repeats, never goes back). */
    fun nextTapId(): Long = lastTapId.updateAndGet { maxOf(it + 1, System.currentTimeMillis()) }

    /**
     * Intent extra: the bell notifications a tapped phone notification listed,
     * which MainActivity marks read (on every device, like opening them from
     * the bell). Only honoured with ScanHandoff's stamp.
     */
    const val EXTRA_MARK_READ = "mark_read"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<Worker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Runs the check right away, for a push. Expedited so a dozing phone runs
     * it within seconds; queued behind a check already running (APPEND) so
     * back-to-back pushes never cancel one mid-way or get dropped.
     */
    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<Worker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(KEY_FROM_PUSH to true))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(NOW_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /**
     * Notifications were just allowed. The first check runs at sign-in, often
     * while Android is still asking, so it couldn't post. A check that can't
     * post counts nothing as shown ([update]), so this one posts what's
     * waiting now, instead of an hour later.
     */
    fun notificationsAllowed(context: Context) {
        val request = OneTimeWorkRequestBuilder<Worker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(NOW_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        WorkManager.getInstance(context).cancelUniqueWork(NOW_WORK_NAME)
        clear(context)
        // Signed out: nothing from that account may linger in the shade, and
        // the next account starts with a fresh "already alerted" memory.
        HouseholdReminderAlerts.clear(context)
        BugReportAlerts.clear(context)
        DeadlineReminders.clear(context)
        AppUpdateAlerts.clear(context)
        QuickScanNotifier.clear(context)
        Geofences.clear(context)
        LiveChecks.stop(context)
        UsageReport.cancel(context)
        // The member's own switch stays; "required" comes back with the next check-in.
        StayConnected.signedOut(context)
    }

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Requests", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Reminders while a request is waiting for you to accept"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** [silent]: an update of a notification already showing, with no sound or pop-up. */
    fun show(context: Context, waiting: List<HouseholdRequest>, silent: Boolean = false) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val title = if (waiting.size == 1) "A request is waiting for you" else "${waiting.size} requests are waiting for you"
        val lines = waiting.map { it.summary() }
        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_TAB, TAB_REQUESTS)
            .putExtra(EXTRA_TAP_ID, nextTapId())
            .putExtra(ShadeMemory.EXTRA_ALERT_ID, NOTIFICATION_ID)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Its own request code: 0 is shared by Stay connected and the push test,
        // whose tab-less intents would otherwise replace this one's extras
        // (FLAG_UPDATE_CURRENT updates every PendingIntent with the same code).
        val pending = PendingIntent.getActivity(
            context, PENDING_CODE, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val style = NotificationCompat.InboxStyle().also { s -> lines.take(5).forEach(s::addLine) }
        if (lines.size > 5) style.setSummaryText("+${lines.size - 5} more")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_request)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(style)
            .setNumber(waiting.size)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pending)
            .setDeleteIntent(ShadeMemory.dismissIntent(context, NOTIFICATION_ID))
            .setAutoCancel(true)
            .setSilent(silent)
            // Lock screen shows only the count, not who asked for what.
            .lockScreenSafe(context, CHANNEL_ID, title)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            ShadeMemory.posted(context, NOTIFICATION_ID)
        } catch (e: SecurityException) {
            Log.w(TAG, "notification permission revoked", e)
        }
    }

    /**
     * Posts or clears the reminder for what's waiting now. It alerts only
     * when a request is waiting that the last one didn't list
     * ([requestsToAlert]); otherwise a notification still showing is brought
     * up to date silently, one Android dropped (a reboot, an app update) is
     * put back silently, and one the user swiped away or tapped stays away.
     */
    private fun update(context: Context, waiting: List<HouseholdRequest>) {
        if (waiting.isEmpty()) {
            clear(context)
            return
        }
        // Not allowed to post (yet): nothing counts as shown, so the check
        // right after Allow is tapped posts it ([notificationsAllowed]).
        if (!canNotify(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val shown = prefs.getStringSet(KEY_SHOWN, emptySet())!!
        val ids = waiting.map { it.id }.toSet()
        val showing = isShowing(context)
        when {
            requestsToAlert(ids, shown) -> show(context, waiting)
            showing -> show(context, waiting, silent = true)
            ShadeMemory.wasDropped(context, NOTIFICATION_ID, showing) -> {
                Log.i(TAG, "the reminder was dropped by Android, not put away; putting it back silently")
                show(context, waiting, silent = true)
            }
            else -> Log.i(TAG, "nothing new since the last reminder; staying quiet")
        }
        // What's waiting now, also on a quiet run: a request that left the
        // list and waits for them again later is news again.
        prefs.edit { putStringSet(KEY_SHOWN, ids) }
    }

    /** Whether [waiting] holds a request the last notification ([shown]) didn't list. */
    internal fun requestsToAlert(waiting: Set<String>, shown: Set<String>): Boolean = !shown.containsAll(waiting)

    private fun isShowing(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == NOTIFICATION_ID }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_SHOWN) }
        ShadeMemory.forget(context, NOTIFICATION_ID)
    }

    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val api = (applicationContext as OurHomeApp).session.api
            return try {
                val user = api.getSession()
                if (user == null) {
                    Log.i(TAG, "not signed in; nothing to check")
                    clear(applicationContext)
                    HouseholdReminderAlerts.clear(applicationContext)
                    return Result.success()
                }
                val fromPush = inputData.getBoolean(KEY_FROM_PUSH, false)
                // Media approvers come from the head's grid; an older server
                // without /api/permissions/me gets the role's built-ins.
                val me = runCatching { api.myAccess() }.getOrNull()
                val access = me?.access ?: defaultAccess(user.role)
                // Requests turned off by the server admin: its API refuses, so
                // don't ask (that would fail the checks below too); the empty
                // list clears any request alerts still showing.
                val requestsOn = Features.from(me?.features).requests
                val requests = if (requestsOn) api.requests() else emptyList()
                // Who handles which kind comes from the head's request types; a
                // server from before them handled media by the Approve switch.
                val modules = if (requestsOn) {
                    runCatching { api.requestModules() }
                        .getOrElse { defaultRequestModules(access.requests.create, canApproveMedia(access, user.role)) }
                } else {
                    emptyList()
                }
                val waiting = awaitingAcceptanceBy(requests, user.id, modules)
                Log.i(TAG, "${waiting.size} request(s) awaiting acceptance (${if (fromPush) "push" else "hourly"})")
                update(applicationContext, waiting)
                DeadlineReminders.check(applicationContext, requests, user.id)
                // Same poll, so bug reports share the cadence; a failure here
                // must not undo the request check above.
                if (can(user.role, Permission.BugsManage)) {
                    runCatching { BugReportAlerts.check(applicationContext, api) }
                        .onFailure { Log.w(TAG, "bug report check failed", it) }
                }
                runCatching { AppUpdateAlerts.check(applicationContext, api) }
                    .onFailure { Log.w(TAG, "app update check failed", it) }
                runCatching { HouseholdReminderAlerts.check(applicationContext, api) }
                    .onFailure { Log.w(TAG, "household reminder check failed", it) }
                // Map places changed on the website (a "map_places" push lands
                // here too), sharing turned off there, or a permission revoked.
                // Re-registers only when something changed.
                runCatching { Geofences.sync(applicationContext, api, known = me?.let { Features.from(it.features) }) }
                    .onFailure { Log.w(TAG, "geofence sync failed", it) }
                // Tells the server this phone is still here (parental controls).
                runCatching { PhoneCheckIn.send(applicationContext, api) }
                    .onFailure { Log.w(TAG, "check-in failed", it) }
                // App usage, only while it's shared (parental controls); also
                // starts or stops its own 15-minute report.
                runCatching { UsageReport.send(applicationContext, api) }
                    .onFailure { Log.w(TAG, "app usage report failed", it) }
                // Instant alerts: the token again once a day (so the server
                // knows this phone is live), and Stay connected back on after
                // Android's Stop or a crash.
                Push.registerIfStale(applicationContext)
                StayConnected.ensureRunning(applicationContext)
                Result.success()
            } catch (e: UnauthorizedException) {
                clear(applicationContext)
                HouseholdReminderAlerts.clear(applicationContext)
                Result.success()
            } catch (e: Exception) {
                Log.w(TAG, "check failed; will retry", e)
                Result.retry()
            }
        }
    }
}
