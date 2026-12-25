package com.c1131g.reminder

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class ReminderKind { CUSTOM, WATCH, FRIEND, BIRTHDAY }

enum class RepeatRule { ONCE, DAILY, WEEKLY, WEEKDAYS, MONTHLY, YEARLY }

data class ReminderItem(
    val id: String,
    val ownerId: String,
    val title: String,
    val kind: ReminderKind,
    val note: String,
    val tags: List<String>,
    val startDate: LocalDate,
    val time: LocalTime,
    val repeat: RepeatRule,
    val weekdayMask: Int = 0,
    val completedThrough: LocalDate? = null,
    val snoozedUntilMillis: Long? = null,
)

fun ReminderItem.displayTitle(): String =
    if (kind == ReminderKind.FRIEND && !title.trim().startsWith("Call ", ignoreCase = true)) "Call ${title.trim()}" else title

/** The occurrence waiting to be completed. It stays in the past until you complete it, so it can show as overdue. */
fun ReminderItem.nextDue(today: LocalDate = LocalDate.now()): LocalDateTime? {
    if (repeat == RepeatRule.ONCE) return if (completedThrough == null) startDate.atTime(time) else null
    val open = maxOf(startDate, completedThrough?.plusDays(1) ?: startDate)
    // A birthday that has passed isn't overdue; the next one is what matters.
    val birthday = kind == ReminderKind.BIRTHDAY && repeat == RepeatRule.YEARLY
    return occurrenceFrom(if (birthday) maxOf(open, today) else open)
}

/** The first date on or after [first] that the repeat rule lands on. */
private fun ReminderItem.occurrenceFrom(first: LocalDate): LocalDateTime? {
    for (offset in 0 until 366 * 5) {
        val date = first.plusDays(offset.toLong())
        val matches = when (repeat) {
            RepeatRule.ONCE -> false
            RepeatRule.DAILY -> true
            RepeatRule.WEEKLY -> date.dayOfWeek == startDate.dayOfWeek
            RepeatRule.WEEKDAYS -> weekdayMask and (1 shl (date.dayOfWeek.value - 1)) != 0
            RepeatRule.MONTHLY -> date.dayOfMonth == minOf(startDate.dayOfMonth, date.lengthOfMonth())
            RepeatRule.YEARLY -> date.month == startDate.month && date.dayOfMonth == minOf(startDate.dayOfMonth, date.lengthOfMonth())
        }
        if (matches) return date.atTime(time)
    }
    return null
}

/** When the waiting occurrence alerts, or alerted: its due time, or the end of a snooze. */
fun ReminderItem.alertAt(now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
    val due = nextDue(now.toLocalDate()) ?: return null
    val snoozed = snoozedUntilMillis?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime() }
    return if (snoozed != null && snoozed.isAfter(due)) snoozed else due
}

/**
 * The next time the phone should ring. An ignored repeating reminder stays overdue but still
 * rings at each later occurrence, instead of going silent until it is completed.
 */
fun ReminderItem.nextAlarm(now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
    val alert = alertAt(now) ?: return null
    if (alert.isAfter(now)) return alert
    val today = now.toLocalDate()
    return occurrenceFrom(today)?.takeIf { it.isAfter(now) } ?: occurrenceFrom(today.plusDays(1))
}

fun weekdayMask(days: Collection<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }
