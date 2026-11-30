package com.eosoclub.ourhome.data

/**
 * The bell notifications the web's reminder sweep generates (its
 * `MANAGED_TYPES`): overdue tasks, low or soon-depleted stock, and bills
 * coming due - plus "task_ready" (a task became this user's to do: assigned,
 * their turn in a rotation, or a new cycle). The server decides who sees which (the people tied to the
 * task/bill/item plus that page's managers) and tracks read state per person,
 * so the app alerts on exactly what the user's bell returns.
 */
// "phone_alert": a supervised child's phone went quiet, or location or Usage
// access was turned off while needed (web phoneStatusService); its title says it all.
// "new_app": a supervised child's phone has a new app (web reportNewApps); so does its title.
// "limit_reached": a supervised child's phone used up a daily limit (web reportLimitsReached).
// "extra_time": a supervised child spent points on more screen time (web buyExtraTime).
// "parent_pin": the parent PIN opened a protected screen or unlocked Our Home on a supervised
// child's phone, or was entered wrong too often there (web reportPinEvents).
// "request_update": someone answered this user's request (web requestNoticeService); its
// title leads with the outcome ("Approved: LEGO set").
// "request_note": someone added a note to a request this user made or handles (web
// requestNoticeService); "Note: Fix the faucet", the newest note per request.
// "event_reminder": a calendar event this user is on (or made) comes up at the reminder
// time picked for it (web buildEventReminders); one per date, gone once it's over.
// "subscription_trial": a subscription's free trial ends within 3 days, so there's time
// to cancel it (web buildTrialReminders); gone once that day is over.
// "task_review": a child this adult looks after sent a task for a check, or their step points
// wait for one ("Riley sent “Dishes” for a check", "Riley’s steps on “Dishes” need a check");
// gone once it's decided or taken back (web taskReviewService).
// "task_reviewed": the answer to this child's check, outcome first ("Approved: Dishes (+5 pts)",
// "Sent back: Dishes"); replaced by each newer answer. No photo and no buttons in either.
val HOUSEHOLD_REMINDER_TYPES =
    setOf(
        "overdue",
        "low_inventory",
        "reminder",
        "bill_due",
        "task_ready",
        "phone_alert",
        "new_app",
        "limit_reached",
        "extra_time",
        "parent_pin",
        "request_update",
        "request_note",
        "event_reminder",
        "subscription_trial",
        "task_review",
        "task_reviewed",
    )

/**
 * What the phone should do with the current unread reminders.
 * [showing] is everything still unread (fresh ones first), [alert] is the part
 * not alerted before, and [remember] is the id set to store for next time.
 */
data class ReminderAlertPlan(
    val showing: List<Notification>,
    val alert: List<Notification>,
    val remember: Set<String>,
)

/**
 * Alerts once per notification id. The server deletes a reminder when its
 * condition clears and creates a new row (new id) if it comes back, so a
 * recurrence alerts again while a lingering one stays quiet. One that comes
 * back within a day of alerting is marked [Notification.quiet] by the server:
 * it's listed but neither alerted nor remembered, so if it's still there a
 * day on and the server drops the mark, it alerts then.
 *
 * [alerted] is null on the first run after install/upgrade: everything already
 * unread is remembered without alerting, so the feature doesn't open with a
 * burst of old reminders. [complete] is false when the server's page was
 * truncated; then ids missing from it may still exist, so they're kept.
 */
fun planReminderAlert(
    unread: List<Notification>,
    alerted: Set<String>?,
    complete: Boolean = true,
): ReminderAlertPlan {
    val reminders = unread.filter { it.type in HOUSEHOLD_REMINDER_TYPES && !it.read }
    val ids = reminders.filter { !it.quiet }.map { it.id }.toSet()
    if (alerted == null) return ReminderAlertPlan(reminders, emptyList(), ids)
    val fresh = reminders.filter { it.id !in alerted && !it.quiet }
    val remember = if (complete) ids else alerted + ids
    return ReminderAlertPlan(fresh + reminders.filter { it !in fresh }, fresh, remember)
}

/** Short prefix for a reminder line, e.g. "Overdue: Mow the lawn". */
fun Notification.reminderLine(): String {
    val label = when (type) {
        "overdue" -> "Overdue"
        "low_inventory" -> "Low"
        "reminder" -> "Running out"
        "bill_due" -> "Bill"
        "task_ready" -> "Your turn"
        "event_reminder" -> "Coming up"
        "subscription_trial" -> "Trial ending"
        // "task_review" / "task_reviewed" titles already say what happened, like "request_update"
        // and "request_note".
        else -> null
    }
    return if (label == null) title else "$label: $title"
}
