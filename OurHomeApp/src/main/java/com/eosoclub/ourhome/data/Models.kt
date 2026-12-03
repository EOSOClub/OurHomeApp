package com.eosoclub.ourhome.data

import kotlinx.serialization.Serializable
import java.time.Instant

// Mirrors the web app's DTOs (src/server/services/*Service.ts `*ToDTO`).
// Only fields the app uses are declared; the JSON parser ignores the rest.

/** The `{ ok, data } | { ok: false, error }` envelope from src/server/api/http.ts. */
@Serializable
data class Envelope<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: ErrorBody? = null,
)

@Serializable
data class ErrorBody(
    val message: String? = null,
    /** Machine-readable extras, e.g. {"code": "household_disabled"}. */
    val details: kotlinx.serialization.json.JsonElement? = null,
)

/** The Android app the server offers (built by the web deploy); src/server/services/appDownloadService.ts. */
@Serializable
data class AppRelease(
    val versionName: String,
    val versionCode: Long,
    val appId: String,
    /** The server address built in; empty = the app asks at sign-in (and from older servers). */
    val server: String = "",
    val builtAt: String,
    val sizeBytes: Long,
    val sha256: String,
    val firebase: Boolean = false,
)

/**
 * GET /api/app/info; `release` is null when the server builds no app.
 * [building]: a new app is being built right now (false from older servers).
 */
@Serializable
data class AppInfo(val release: AppRelease? = null, val building: Boolean = false)

/** Better Auth endpoints answer errors as a bare `{ message, code }`. */
@Serializable
data class AuthError(val message: String? = null, val code: String? = null)

@Serializable
data class SessionResponse(val user: SessionUser)

@Serializable
data class SessionUser(
    val id: String,
    val name: String? = null,
    /** Lowercased sign-in form; [displayUsername] keeps the user's casing. */
    val username: String? = null,
    val displayUsername: String? = null,
    val role: String? = null,
    val householdId: String? = null,
    val mustChangePassword: Boolean? = null,
)

/**
 * A household member (GET /api/household/members). The about-me fields come
 * from a newer server (HouseholdProfile in profileService.ts); older ones
 * send only id + name.
 */
@Serializable
data class Member(
    val id: String,
    val name: String,
    val role: String? = null,
    val bio: String? = null,
    val avatarEmoji: String? = null,
    val profileColor: String? = null,
    /** "MM-DD", no year. */
    val birthday: String? = null,
)

/**
 * A member as the Members page sees them (GET /api/members, HouseholdMemberDTO):
 * sign-in details included, so only for those who may manage members. Head
 * first, then by rank and name. A member added without an email has a
 * "<username>@household.local" placeholder.
 */
@Serializable
data class MemberAccount(
    val id: String,
    val name: String,
    val email: String,
    val username: String? = null,
    val role: String,
    /** Still on the temporary password set when added or reset. */
    val mustChangePassword: Boolean = false,
    /**
     * The server admin: only they change their login, password and role, and
     * they can't be removed (the server refuses). False from an older server.
     */
    val runsServer: Boolean = false,
    val createdAt: String? = null,
)

/** POST /api/household/renames answer. */
@Serializable
data class HouseholdRef(val id: String, val name: String)

/** The user's own about-me fields (PublicProfile in the web's lib/profile.ts). */
@Serializable
data class PublicProfile(
    val bio: String? = null,
    val avatarEmoji: String? = null,
    val profileColor: String? = null,
    val birthday: String? = null,
)

/** The signed-in user's own account (ProfileOverview in profileService.ts). */
@Serializable
data class ProfileOverview(
    val id: String,
    val name: String,
    val email: String,
    val username: String? = null,
    val role: String,
    val householdName: String? = null,
    val memberSince: String,
    /** Null from a server without about-me fields (the card is hidden then). */
    val profile: PublicProfile? = null,
    val stats: ProfileStats = ProfileStats(),
)

@Serializable
data class ProfileStats(
    val tasksCompleted: Int = 0,
    val openAssignedTasks: Int = 0,
    val purchasesLogged: Int = 0,
)

@Serializable
data class CategoryRef(val id: String, val name: String, val color: String? = null)

@Serializable
data class UserRef(val id: String, val name: String? = null)

@Serializable
data class Recurrence(
    val kind: String,
    val interval: Int = 1,
    /** Comma-separated, 0 = Sunday; null = any day. */
    val byWeekday: String? = null,
    /** Comma-separated days of the month; null = any. */
    val byMonthday: String? = null,
    val until: String? = null,
    val nextRunAt: String? = null,
    /** Runs in cycles that roll over at local midnight (household time zone). */
    val rollover: Boolean = false,
    /** Weekly cycle start days, "1,5" (0 = Sunday). */
    val cycleWeekdays: String? = null,
    /** Monthly cycle start days, "1,20" (past a month's end → its last day). */
    val cycleMonthdays: String? = null,
)

@Serializable
data class Subtask(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
    /** Auto-uncheck cadence in days; null = resets only with the parent task. */
    val resetIntervalDays: Int? = null,
    /** Who checked it. */
    val doneBy: UserRef? = null,
    /** Whose points are queued on it until the task is completed. */
    val queuedFor: UserRef? = null,
    /** This step's share (see TaskPoints.kt). */
    val minutes: Int = 0,
    val points: Double = 0.0,
    val minutesCustom: Boolean = false,
    val pointsFollowTime: Boolean = true,
    /** Ticked again by a child someone looks after: its points wait for an adult's OK. */
    val waitingForOk: Boolean = false,
)

/** Recurrence as the web's task form sends it (timezone fixed to UTC, like the web). */
data class RecurrenceInput(
    val kind: String,
    val interval: Int,
    val byWeekday: List<Int>,
    val byMonthday: List<Int>,
    val until: Instant?,
    val rollover: Boolean = false,
    val cycleWeekdays: List<Int> = emptyList(),
    val cycleMonthdays: List<Int> = emptyList(),
)

/** Every field of the web's create/edit task form. */
data class TaskInput(
    val title: String,
    val notes: String?,
    val type: String,
    val priority: String,
    val dueDate: Instant?,
    /** No time picked: due all day, so a task really due at 12:00 keeps its time. Null without a due date. */
    val dueAllDay: Boolean? = null,
    /** The task-level (base) TTC and points; points null while they follow time. */
    val estimatedMinutes: Int?,
    val points: Double? = null,
    val pointsFollowTime: Boolean = true,
    /** Steps share the task's time instead of adding up (TaskPoints.kt). */
    val stepsShareTime: Boolean = false,
    val categoryId: String?,
    /**
     * Every place as "room:<id>" / "floor:<id>" ([] = the whole house); null
     * = leave the places as they are (rooms couldn't be loaded).
     */
    val places: List<String>? = null,
    val assigneeId: String?,
    /** People taking turns, in order; empty clears the rotation. */
    val rotationUserIds: List<String> = emptyList(),
    /** Null = not recurring (clears the rule on edit). */
    val recurrence: RecurrenceInput?,
    /**
     * "Ask for a photo": children someone looks after send it for a check with
     * a photo. Null = don't send (the editor hid the switch, so it stays as it is).
     */
    val photoProof: Boolean? = null,
)

/** One checklist step as the editor saves it (the whole list replaces the checklist). */
data class StepInput(
    val id: String?,
    val title: String,
    val resetIntervalDays: Int?,
    val values: StepValues,
)

/** One row of a task's history (GET /api/tasks/completions). */
@Serializable
data class TaskCompletion(
    val id: String,
    val note: String? = null,
    val completedAt: String,
    val user: UserRef? = null,
    /** "completed" | "missed" (a cycle ran out unfinished). */
    val outcome: String = "completed",
    val undoneAt: String? = null,
    val points: Double = 0.0,
    val canUndo: Boolean = false,
)

/**
 * Whether a task waits for an adult's OK (TaskDTO `review`, web taskService):
 * who sent it and when. [decideBy]: when its cycle ends and it counts as done;
 * null = it waits with no limit. All empty while nothing waits, and from a
 * server without checks.
 */
@Serializable
data class TaskReview(
    val waiting: Boolean = false,
    val submittedBy: UserRef? = null,
    val submittedAt: String? = null,
    val decideBy: String? = null,
    /**
     * For me (the reader): Complete on this task goes through a check, so the
     * send dialog opens at once. False from a server before it was added.
     */
    val checkForMe: Boolean = false,
    /** The waiting check's id, for its sender (Take back) and the adults who look after them; else null. */
    val submissionId: String? = null,
)

/** A check's task, as the To check list names it. */
@Serializable
data class CheckTask(val id: String, val title: String)

/** One step of the task, and whether it was ticked when the check was sent. */
@Serializable
data class CheckStep(val id: String, val title: String, val ticked: Boolean = false)

/**
 * Step points waiting for an OK (kind "steps"): one step ticked again, or the
 * steps someone ticked before another person finished the task ([completedBy]).
 * [awardKind]: "step" | "step_repeat".
 */
@Serializable
data class CheckEntry(
    val subtaskId: String,
    val title: String,
    val points: Double = 0.0,
    val checkedAt: String,
    val awardKind: String = "step",
    val completionId: String? = null,
    val completedBy: UserRef? = null,
)

/**
 * One item of GET /api/tasks/submissions (TaskSubmissionDTO): a task a child
 * sent for a check ("task"), or their step points waiting ("steps").
 * [status]: "waiting" | "auto_approved" (with [autoReason] "cycle_end": it
 * counted as done when its day ended, and stays here for 3 days). [actions]
 * for this viewer: "approve" and "send_back" for an adult who looks after the
 * child now, "withdraw" for the child on their own waiting task check.
 */
@Serializable
data class TaskSubmission(
    val id: String,
    val kind: String = "task",
    val status: String = "waiting",
    val autoReason: String? = null,
    val task: CheckTask,
    val child: UserRef,
    val submittedAt: String,
    val note: String? = null,
    /** Load the photo only when the item is opened. */
    val hasPhoto: Boolean = false,
    val points: Double = 0.0,
    val steps: List<CheckStep> = emptyList(),
    val stepsTicked: Int = 0,
    val decideBy: String? = null,
    val entries: List<CheckEntry> = emptyList(),
    val actions: List<String> = emptyList(),
) {
    val canDecide: Boolean get() = "approve" in actions
    val canWithdraw: Boolean get() = "withdraw" in actions
    /** Counted as done when its day ended (an adult may still take the points back). */
    val countedAtCycleEnd: Boolean get() = status == "auto_approved" && autoReason == "cycle_end"
}

/** GET /api/points/summary (pointsService.pointsSummary). */
@Serializable
data class PointsSummary(
    val period: String,
    val startDate: String,
    val days: Int,
    val elapsedDays: Int,
    val members: List<PointsMember> = emptyList(),
    val householdTotal: Double = 0.0,
    val averagePerPerson: Double = 0.0,
    val averagePerPersonPerDay: Double = 0.0,
)

@Serializable
data class PointsMember(
    val userId: String,
    val name: String,
    val points: Double = 0.0,
    val perDay: Double = 0.0,
    val awards: Int = 0,
    /** Checked steps waiting for their task to be completed. */
    val queued: Double = 0.0,
)

/** One ledger entry (GET /api/points/awards). */
@Serializable
data class PointAward(
    val id: String,
    val userId: String,
    val userName: String? = null,
    /** "task" | "step" | "step_repeat" */
    val kind: String,
    val points: Double,
    val taskTitle: String,
    val stepTitle: String? = null,
    val awardedAt: String,
    val voided: Boolean = false,
    val voidReason: String? = null,
)

@Serializable
data class Task(
    val id: String,
    /** Who created it; decides own vs others' for [PageAccess]. Null = nobody recorded. */
    val createdById: String? = null,
    val title: String,
    val notes: String? = null,
    val type: String,
    val priority: String,
    val status: String,
    val dueDate: String? = null,
    /**
     * Due all day (no time), as the server reads it: the task's own flag, else
     * the 12:00 marker. Null from a server from before it (then 12:00 means all day).
     */
    val dueAllDay: Boolean? = null,
    val completedAt: String? = null,
    /** Live TTC: the sum of the steps (or the base without steps). */
    val estimatedMinutes: Int? = null,
    /** Live points, same rule; paid when the task is completed. */
    val points: Double = 0.0,
    /** Task-level values the user set (they define the task's rate). */
    val baseMinutes: Int? = null,
    val basePoints: Double? = null,
    val pointsFollowTime: Boolean = true,
    /** Steps share the task's time instead of adding up; false from older servers. */
    val stepsShareTime: Boolean = false,
    /** Household rate, for the editor's live points. */
    val minutesPerPoint: Double = DEFAULT_MINUTES_PER_POINT,
    /** Current cycle window; completed inside it = done for this cycle. */
    val cycleStartedAt: String? = null,
    val cycleEndsAt: String? = null,
    /** Repeating without cycles: done for this occurrence, it can't be completed
     *  again before this time. Null or past = open; null from older servers. */
    val opensAt: String? = null,
    val category: CategoryRef? = null,
    /** Its first place (Places.kt); both null = the whole house. */
    override val room: PlaceRef? = null,
    /** The whole floor it covers, or its room's floor. */
    override val floor: PlaceRef? = null,
    /** Every place it's done in ([] = the whole house); null = a server from before several places. */
    override val places: List<TaskPlace>? = null,
    /** Hand-set order within its places; null = by due date, after the ordered ones. */
    override val position: Int? = null,
    val assignee: UserRef? = null,
    /** Rotating assignees in turn order (empty = no rotation; web lib/taskRotation.ts). */
    val rotation: List<UserRef> = emptyList(),
    /** Whose turn comes after [assignee]. */
    val nextAssignee: UserRef? = null,
    val recurrence: Recurrence? = null,
    val subtasks: List<Subtask> = emptyList(),
    /** Only on POST /api/tasks/complete: the completion, for Undo. */
    val completionId: String? = null,
    /** "Ask for a photo" (TaskInput.photoProof); false from a server without checks. */
    val photoProof: Boolean = false,
    /** Whether it waits for an adult's OK; status is "awaiting_review" meanwhile. */
    val review: TaskReview = TaskReview(),
    /** Only when POST /api/tasks/complete sent it for a check: the check, for Undo (take back). */
    val submissionId: String? = null,
    /** Only on POST /api/tasks/completions/undo: "back_to_check" | "undone". */
    val undo: String? = null,
) : Placed {
    /** Sent for a check and waiting for an adult's OK. */
    val waitingForOk: Boolean get() = review.waiting || status == "awaiting_review"

    /** Completed inside its cycle: waits for the next cycle start. */
    val doneThisCycle: Boolean get() = status == "completed" && cycleEndsAt != null

    /** When the next occurrence opens, while it's still ahead of [now]; null = it can be completed. */
    fun waitsUntil(now: Instant): Instant? {
        if (status != "pending" && status != "in_progress") return null
        val opens = opensAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        return opens.takeIf { it.isAfter(now) }
    }

    /** The editor's starting points state. */
    fun pointsState(): PointsState = PointsState(
        TaskBase(baseMinutes, basePoints?.centi(), pointsFollowTime, stepsShareTime),
        subtasks.sortedBy { it.position }.map {
            StepValues(it.minutes, it.points.centi(), it.minutesCustom, it.pointsFollowTime)
        },
    )
}

@Serializable
data class ShoppingItem(
    val id: String,
    /** Who created it; decides own vs others' for [PageAccess]. Null = nobody recorded. */
    val createdById: String? = null,
    val listId: String,
    val name: String,
    val quantity: Int = 1,
    val priority: String = "medium",
    val notes: String? = null,
    /** A product page, and the picture "Fetch details" found on it. */
    val url: String? = null,
    val imageUrl: String? = null,
    val estimatedPrice: Double? = null,
    val recurring: Boolean = false,
    val purchased: Boolean = false,
    val category: CategoryRef? = null,
)

/** What "Fetch details" read from a product page; any part may be missing. */
@Serializable
data class LinkPreview(val title: String? = null, val imageUrl: String? = null, val price: Double? = null)

/** Everything the add and edit forms send for a shopping item (the web's fields). */
data class ShoppingItemFields(
    val name: String,
    val quantity: Int,
    val priority: String,
    val categoryId: String?,
    val estimatedPrice: Double?,
    val notes: String?,
    val url: String?,
    val imageUrl: String?,
    val recurring: Boolean,
)

@Serializable
data class InventoryItem(
    val id: String,
    /** Who created it; decides own vs others' for [PageAccess]. Null = nobody recorded. */
    val createdById: String? = null,
    val name: String,
    val unit: String? = null,
    val quantity: Double = 0.0,
    val lowThreshold: Double = 0.0,
    val isLow: Boolean = false,
    val reorderIntervalDays: Int? = null,
    val lastRestockedAt: String? = null,
    val predictedDepletionAt: String? = null,
    val category: CategoryRef? = null,
    /** Where it's kept (Places.kt); both null = not set. */
    override val room: PlaceRef? = null,
    /** The whole floor it's kept on, or its room's floor. */
    override val floor: PlaceRef? = null,
) : Placed {
    /** Items have no hand-set order: within a room they keep the server's (low first, then name). */
    override val position: Int? get() = null
}

@Serializable
data class Bill(
    val id: String,
    /** Who created it; decides own vs others' for [PageAccess]. Null = nobody recorded. */
    val createdById: String? = null,
    val name: String,
    val amount: Double,
    val currency: String? = null,
    val dueDate: String? = null,
    val status: String,
    val category: String? = null,
    val autoPay: Boolean = false,
    val notes: String? = null,
    val recurrence: Recurrence? = null,
    val assignee: UserRef? = null,
    val paidTotal: Double = 0.0,
    val paymentCount: Int = 0,
) {
    val remaining: Double get() = (amount - paidTotal).coerceAtLeast(0.0)
}

@Serializable
data class Notification(
    val id: String,
    val type: String,
    val title: String,
    val body: String? = null,
    val subjectType: String? = null,
    val subjectId: String? = null,
    val read: Boolean = false,
    // It came back within a day of alerting (web alertRingService): listed, but
    // the phone doesn't alert for it again. False from a server before it.
    val quiet: Boolean = false,
    val createdAt: String,
)

@Serializable
data class NotificationList(
    val items: List<Notification> = emptyList(),
    val unreadCount: Int = 0,
    val hasMore: Boolean = false,
)

// Dashboard (src/server/services/dashboardService.ts) returns raw Prisma rows,
// so these are narrower than the list DTOs above. `overdue`/`upcoming` are
// household-wide; `me` and `doneToday` are null from a server before the
// 2026-10-09 redesign.
@Serializable
data class Dashboard(
    val counts: DashboardCounts,
    val overdue: List<DashboardTask> = emptyList(),
    val upcoming: List<DashboardTask> = emptyList(),
    val upcomingBills: List<DashboardBill> = emptyList(),
    val upcomingEvents: List<EventOccurrence> = emptyList(),
    val me: DashboardMe? = null,
    val doneToday: DoneToday? = null,
    /** The household's time zone (IANA name), which dates and times are shown and saved in. */
    val timezone: String? = null,
)

/** What is on the signed-in user. Requests come from the Requests tab's own fetch (RequestAttention). */
@Serializable
data class DashboardMe(
    /** Mine, overdue or due today. */
    val today: List<DashboardTask> = emptyList(),
    /** Mine, due later this week. */
    val later: List<DashboardTask> = emptyList(),
    /** Unassigned, overdue or due today. */
    val openToAnyone: List<DashboardTask> = emptyList(),
    val points: DashboardPoints? = null,
    /** Checks waiting in this adult's To check (children they look after now); 0 from an older server. */
    val tasksToCheck: Int = 0,
)

/** The tab counts from `GET /api/badges`. */
@Serializable
data class NavBadges(
    /** Requests someone else made or changed since this member last opened Requests (website or app). */
    val requestsNew: Int = 0,
    val tasksToCheck: Int = 0,
)

/** One release's "What's new" (the server's src/lib/changelog.ts). */
@Serializable
data class ChangelogEntry(
    val id: String,
    /** YYYY-MM-DD. */
    val date: String,
    val title: String,
    val changes: List<String> = emptyList(),
)

@Serializable
data class ChangelogList(val entries: List<ChangelogEntry> = emptyList())

@Serializable
data class DashboardPoints(
    val week: Double = 0.0,
    val queued: Double = 0.0,
    /** Place in the house this week; null until they have points. */
    val rank: Int? = null,
    val leaders: List<PointsLeader> = emptyList(),
)

@Serializable
data class PointsLeader(val userId: String, val name: String, val points: Double)

@Serializable
data class DoneToday(val total: Int = 0, val mine: Int = 0)

@Serializable
data class DashboardCounts(
    val pending: Int = 0,
    val overdue: Int = 0,
    val recurring: Int = 0,
    val lowInventory: Int = 0,
    val openShopping: Int = 0,
    val billsDue: Int = 0,
)

@Serializable
data class DashboardTask(
    val id: String,
    val title: String,
    val dueDate: String? = null,
    val priority: String = "medium",
    val assignee: UserRef? = null,
    /** "Upstairs · Bedroom" - its room/floor; null = whole house or an older server. */
    val place: String? = null,
)

@Serializable
data class DashboardBill(
    val id: String,
    val name: String,
    val amount: Double,
    val currency: String? = null,
    val dueDate: String? = null,
    /** What is already paid toward its current due date; 0 from a server that doesn't say. */
    val paidTotal: Double = 0.0,
)

@Serializable
data class EventOccurrence(
    val eventId: String,
    val title: String,
    val start: String,
    /** When it ends; null for one without an end. */
    val end: String? = null,
    val allDay: Boolean = false,
    val location: String? = null,
)

/** One row of the household activity log (GET /api/activity, activityService.listActivity). */
@Serializable
data class ActivityEntry(
    val id: String,
    val message: String,
    val createdAt: String,
    val actor: UserRef? = null,
    /** tasks | shopping | inventory | bills | calendar | requests | household (web lib/activityAreas.ts). */
    val area: String = "household",
)

@Serializable
data class ActivityPage(
    val items: List<ActivityEntry> = emptyList(),
    /** Pass back as `before` for the next (older) page; null at the end. */
    val nextBefore: String? = null,
)

/**
 * A household request (RequestDTO) - media, maintenance, purchase or
 * permission. Named to avoid clashing with OkHttp's Request.
 */
@Serializable
data class HouseholdRequest(
    val id: String,
    val category: String,
    val title: String,
    // media
    val mediaType: String? = null,
    val year: Int? = null,
    val season: Int? = null,
    /** A problem with something the household already has, not a request to add it. */
    val issue: Boolean = false,
    /** TV problems: the episode within [season]; null is the whole season. */
    val episode: Int? = null,
    // maintenance; also a media problem's "what's wrong", a purchase's why and
    // a permission's details
    val details: String? = null,
    // purchase
    val url: String? = null,
    val imageUrl: String? = null,
    /** Estimated price of one. */
    val price: Double? = null,
    val quantity: Int? = null,
    /** Approved and put on this shopping list (its name then). */
    val addedToList: String? = null,
    // permission: from and (optionally) until
    val startsAt: String? = null,
    val endsAt: String? = null,
    val assignee: UserRef? = null,
    /**
     * "pending" | "accepted" | "completed", or "declined" (where the head allows
     * declining that kind). Null on media from before statuses.
     */
    val status: String? = null,
    /** Done-by date the assignee committed to - the deadline. */
    val dueAt: String? = null,
    val completedAt: String? = null,
    val declinedAt: String? = null,
    /** Approve workflow (media, purchase, permission): who marked it done, approved or declined it. */
    val decidedBy: UserRef? = null,
    /** Approve workflow: what they said (a decline's reason). */
    val reply: String? = null,
    val requester: UserRef,
    /** Notes anyone in the household added, oldest first. Empty from servers before notes. */
    val notes: List<RequestNote> = emptyList(),
    val createdAt: String,
)

/** A note on a request, for the whole household to read. [author] is null once they've left. */
@Serializable
data class RequestNote(
    val id: String,
    val body: String,
    val author: UserRef? = null,
    val createdAt: String,
)

/**
 * A kind of request that's on in this household, as the signed-in member sees
 * it (RequestModuleView, `GET /api/requests/modules`). The head turns kinds on
 * and configures them in Settings → Request types (website or app).
 */
@Serializable
data class RequestModule(
    /** "media" | "maintenance" | "purchase" | "permission". */
    val id: String,
    /** "approve" (handlers mark it done or decline it) | "assign" (one person accepts it). */
    val workflow: String,
    /** The head's name for it. */
    val label: String,
    /** Shown on the form once it's picked. */
    val note: String? = null,
    /** May ask for it: the Requests "Add" switch and the head's roles for it. */
    val canAsk: Boolean = false,
    /**
     * Approve workflow: marks these done (and declines, where allowed). With
     * [bySupervisors], only the requests of people without supervisors; use
     * [decides] for one request.
     */
    val handles: Boolean = false,
    val allowDecline: Boolean = false,
    /** Approve workflow: a request from someone with supervisors goes to them. */
    val bySupervisors: Boolean = false,
    /** With [bySupervisors]: the members who have supervisors. */
    val supervisedIds: List<String> = emptyList(),
    /** With [bySupervisors]: those of them this member supervises. */
    val supervisingIds: List<String> = emptyList(),
    /** Purchase: the shopping lists this member may put an approved one on. */
    val shoppingLists: List<NamedRef> = emptyList(),
    /** Media: the kinds offered ("movie", "tv"). */
    val mediaTypes: List<String> = emptyList(),
    /** Assign workflow: who this member may ask. */
    val assigneeIds: List<String> = emptyList(),
    /** Assign workflow: picked to start with. */
    val defaultAssigneeId: String? = null,
    /** Assign workflow: accepting needs a done-by date. */
    val requireDueDate: Boolean = true,
    /**
     * The head's pauses on this kind that apply today: media's per kind
     * ("movie", "tv"), any other module's on itself. Empty when it's open, and
     * from a server from before pauses.
     */
    val pauses: List<RequestPauseView> = emptyList(),
)

/**
 * A pause on new requests of one kind (web lib/requestModules.ts). "warn":
 * the message shows and the request still goes in. "closed": the message
 * shows instead of the form and nothing is sent. Problem reports are never
 * paused.
 */
@Serializable
data class RequestPause(
    /** "warn" | "closed". */
    val mode: String,
    val message: String,
    /** The last day it applies ("YYYY-MM-DD", household zone); null = until the head lifts it. */
    val until: String? = null,
)

/** A [RequestPause] that applies today, with what it's on: "movie", "tv", or the module's id. */
@Serializable
data class RequestPauseView(
    val target: String,
    val mode: String,
    val message: String,
    val until: String? = null,
)

/** The head's pauses, one per kind; null = open. */
@Serializable
data class RequestPauses(
    val movie: RequestPause? = null,
    val tv: RequestPause? = null,
    val maintenance: RequestPause? = null,
    val purchase: RequestPause? = null,
    val permission: RequestPause? = null,
) {
    fun of(target: String): RequestPause? = when (target) {
        "movie" -> movie
        "tv" -> tv
        "maintenance" -> maintenance
        "purchase" -> purchase
        "permission" -> permission
        else -> null
    }

    fun with(target: String, pause: RequestPause?): RequestPauses = when (target) {
        "movie" -> copy(movie = pause)
        "tv" -> copy(tv = pause)
        "maintenance" -> copy(maintenance = pause)
        "purchase" -> copy(purchase = pause)
        "permission" -> copy(permission = pause)
        else -> this
    }
}

/**
 * What a request would be paused under (web pauseTarget): its kind of media
 * for a new movie or show, its module otherwise. A media problem report is
 * never paused (null).
 */
fun pauseTarget(category: String, mediaType: String?, issue: Boolean): String? = when {
    category == "media" -> if (issue || mediaType !in listOf("movie", "tv")) null else mediaType
    category in listOf("maintenance", "purchase", "permission") -> category
    else -> null
}

/** An id and a name: a shopping list offered when approving a purchase. */
@Serializable
data class NamedRef(val id: String, val name: String)

/**
 * Settings → Request types (head only; web lib/requestModules.ts): every
 * module's settings. Saved as a whole. Empty [MediaModuleSettings.handlerIds]
 * = everyone with Requests "Approve"; empty
 * [MaintenanceModuleSettings.assigneeIds] = anyone in the household. A server
 * from before Purchase and Permission doesn't send them (the defaults here,
 * off) and ignores them when saved; the same goes for [pauses].
 */
@Serializable
data class RequestModuleSettings(
    val media: MediaModuleSettings = MediaModuleSettings(),
    val maintenance: MaintenanceModuleSettings = MaintenanceModuleSettings(),
    val purchase: DecisionModuleSettings = DecisionModuleSettings(),
    val permission: DecisionModuleSettings = DecisionModuleSettings(askRoles = listOf("teen", "child")),
    val pauses: RequestPauses = RequestPauses(),
)

@Serializable
data class MediaModuleSettings(
    val enabled: Boolean = true,
    /** The name on the Requests page; null = "Media". */
    val label: String? = null,
    /** Shown on the form once it's picked. */
    val note: String? = null,
    /** Roles that may ask ("head", "manager", "adult", "teen", "child", "guest"). */
    val askRoles: List<String> = REQUEST_ROLES,
    val handlerIds: List<String> = emptyList(),
    val allowDecline: Boolean = false,
    /** Not offered for media; always false. */
    val bySupervisors: Boolean = false,
    /** "movie", "tv". */
    val mediaTypes: List<String> = listOf("movie", "tv"),
)

/** Purchase and Permission: yes or no, so [allowDecline] is always true. */
@Serializable
data class DecisionModuleSettings(
    /** Off until the head turns it on. */
    val enabled: Boolean = false,
    val label: String? = null,
    val note: String? = null,
    val askRoles: List<String> = REQUEST_ROLES,
    /** Empty = everyone with Requests "Approve" (for anyone [bySupervisors] doesn't cover). */
    val handlerIds: List<String> = emptyList(),
    val allowDecline: Boolean = true,
    /** The asker's supervisors decide, when they have any. */
    val bySupervisors: Boolean = true,
)

@Serializable
data class MaintenanceModuleSettings(
    val enabled: Boolean = true,
    /** The name on the Requests page; null = "Maintenance". */
    val label: String? = null,
    val note: String? = null,
    val askRoles: List<String> = REQUEST_ROLES,
    val assigneeIds: List<String> = emptyList(),
    /** Picked to start with; one of [assigneeIds] when that has anyone. */
    val defaultAssigneeId: String? = null,
    val requireDueDate: Boolean = true,
    val allowDecline: Boolean = false,
)

/** Every role, in the server's order (web USER_ROLES). */
val REQUEST_ROLES = listOf("head", "manager", "adult", "teen", "child", "guest")

@Serializable
data class NfcTag(
    val id: String,
    val tagId: String,
    val label: String,
    val represents: String = "consumable",
    val item: UserRef? = null, // { id, name } of the bound item
    /** Location tags: the room a scan opens (they have no item). */
    val room: PlaceRef? = null,
    /** "open" (scan sheet) | "notify" (quick notification, app stays closed). */
    val scanAction: String = "open",
    val shoppingListId: String? = null,
) {
    val isLocation: Boolean get() = represents == LOCATION

    companion object {
        const val LOCATION = "location"
    }
}

/** Result of "Add to shopping list" from a tag. */
@Serializable
data class NfcShoppingResult(val itemName: String, val listName: String, val added: Boolean)

/** What a scanned tag resolves to (NfcLookupDTO). */
@Serializable
data class NfcLookup(val tagId: String, val tag: NfcTag? = null, val item: InventoryItem? = null)

/** One scan-history entry (NfcScanDTO). */
@Serializable
data class NfcScan(
    val id: String,
    /** "scan" | "register" */
    val kind: String,
    val tagId: String,
    val itemId: String? = null,
    val itemName: String? = null,
    val amount: Double? = null,
    val resultQuantity: Double? = null,
    /** "nfc" (this app) | "home_assistant" */
    val source: String,
    val actorName: String? = null,
    val createdAt: String,
)

@Serializable
data class ShoppingList(
    val id: String,
    /** Who created it; decides own vs others' for [PageAccess]. Null = nobody recorded. */
    val createdById: String? = null,
    val name: String,
    val kind: String,
    val items: List<ShoppingItem> = emptyList(),
    val openCount: Int = 0,
    val purchasedCount: Int = 0,
)

// --- Settings (head + managers) ----------------------------------------------

/** A category as Settings manages it (CategoryAdminDTO). [kind]: task / shopping / inventory / general. */
@Serializable
data class CategoryAdmin(
    val id: String,
    val name: String,
    val kind: String,
    val color: String? = null,
    val icon: String? = null,
)

/** A Home Assistant connection token (IntegrationDTO); the token itself is shown once, on create. */
@Serializable
data class Integration(val id: String, val name: String, val active: Boolean = true, val createdAt: String)

@Serializable
data class CreatedIntegration(val integration: Integration, val token: String)

/** Head only: the points rate and the household calendar (PointsSettingsDTO). */
@Serializable
data class PointsSettings(val timezone: String, val weekStartsOn: Int = 0, val minutesPerPoint: Double)

@Serializable
data class PaperlessConnection(val source: String, val url: String, val publicUrl: String? = null)

@Serializable
data class PaperlessSkipped(val id: Long, val title: String, val reason: String, val url: String? = null)

@Serializable
data class PaperlessSyncResult(
    val checked: Int = 0,
    /** Count per outcome: created / updated / linked / duplicate / skipped. */
    val imported: Map<String, Int> = emptyMap(),
    val skipped: List<PaperlessSkipped> = emptyList(),
)

/** The household's Paperless bill import (PaperlessStatusDTO). [canEdit]: head may change the connection. */
@Serializable
data class PaperlessStatus(
    val configured: Boolean = false,
    val connection: PaperlessConnection? = null,
    val canEdit: Boolean = false,
    val privateNetworkAllowed: Boolean = false,
    val since: String? = null,
    val lastRunAt: String? = null,
    val lastError: String? = null,
    val lastResult: PaperlessSyncResult? = null,
)
