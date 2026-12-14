package com.example.domain.followup

import com.example.data.model.Prospect
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class FollowUpEvaluation(
    val isDueToday: Boolean,
    val isCompletedToday: Boolean
)

/**
 * Exact BDT Follow-Up & Reminder Interval Logic:
 * 1. If followUpDate == today -> due today.
 * 2. If followUpDate < today and NO call or comment happened on/after followUpDate -> carries over daily until called/commented.
 * 3. If a call or comment occurred today -> marked completedToday = true, and remains visible in Follow-up tab until 11:59:59 PM BDT today.
 * 4. Reminder Interval (3, 7, 15, 30, 90, 180 days): repeats every `intervalDays` after `followUpDateBdt`.
 *    If a recurring interval cycle is missed (no interaction on/after that cycle's date), it also carries over until called/commented.
 */
object FollowUpLogic {

    fun evaluate(prospect: Prospect, today: LocalDate = BangladeshTime.todayDate()): FollowUpEvaluation {
        val anchorDate = BangladeshTime.parseIsoDate(prospect.followUpDateBdt)
            ?: return FollowUpEvaluation(isDueToday = false, isCompletedToday = false)

        val todayIso = BangladeshTime.formatDateIso(today)
        val lastCallDate = BangladeshTime.parseIsoDate(prospect.lastCallDateBdt)
        val lastCommentDate = BangladeshTime.parseIsoDate(prospect.lastCommentDateBdt)
        val lastInteractionDate = listOfNotNull(lastCallDate, lastCommentDate).maxOrNull()

        val interactedToday = lastCallDate == today || lastCommentDate == today

        if (today.isBefore(anchorDate)) {
            return FollowUpEvaluation(isDueToday = false, isCompletedToday = false)
        }

        if (today == anchorDate) {
            return FollowUpEvaluation(isDueToday = true, isCompletedToday = interactedToday)
        }

        // today > anchorDate
        val intervalDays = prospect.reminderIntervalDays.toInt()
        if (intervalDays <= 0) {
            val neverFollowedUp = lastInteractionDate == null || lastInteractionDate.isBefore(anchorDate)
            val completedOnAnchorOrLaterToday = interactedToday && neverFollowedUp.not()
            return FollowUpEvaluation(
                isDueToday = neverFollowedUp || (interactedToday && prospect.lastCallDateBdt == todayIso || prospect.lastCommentDateBdt == todayIso) && (lastInteractionDate == today && isCarryoverCompletedToday(prospect, anchorDate, today)),
                isCompletedToday = interactedToday
            )
        }

        val daysSinceAnchor = ChronoUnit.DAYS.between(anchorDate, today)
        val latestCycleIndex = daysSinceAnchor / intervalDays
        val latestCycleDate = anchorDate.plusDays(latestCycleIndex * intervalDays)

        // Is today an exact recurring interval day, OR did an earlier due cycle/anchor go without interaction?
        val isExactRepeatDay = (daysSinceAnchor % intervalDays) == 0L
        val hasPendingPastFollowUp = lastInteractionDate == null || lastInteractionDate.isBefore(latestCycleDate)

        // If the user already completed this overdue carryover TODAY, keep showing it until 12:00 AM BDT
        val completedTodayFromOverdue = interactedToday && lastInteractionDate == today

        val dueToday = isExactRepeatDay || hasPendingPastFollowUp || completedTodayFromOverdue
        return FollowUpEvaluation(
            isDueToday = dueToday,
            isCompletedToday = dueToday && interactedToday
        )
    }

    private fun isCarryoverCompletedToday(prospect: Prospect, anchorDate: LocalDate, today: LocalDate): Boolean {
        val lastCallDate = BangladeshTime.parseIsoDate(prospect.lastCallDateBdt)
        val lastCommentDate = BangladeshTime.parseIsoDate(prospect.lastCommentDateBdt)
        return (lastCallDate == today || lastCommentDate == today) && !today.isBefore(anchorDate)
    }
}
