package com.example.domain.attendance

import com.example.data.model.AttendanceRecord
import com.example.domain.time.BangladeshTime

object AttendanceLogic {

    const val AUTO_CHECKOUT_HOUR_BDT = 21
    const val AUTO_CHECKOUT_MINUTE_BDT = 0

    /**
     * Checks if an unclosed attendance record belongs to a strictly previous BDT date (< todayIso).
     * Never auto-checks out on the same day before 12:00 AM midnight BDT.
     * For unclosed past days, work hours count from activeCheckInMs until 9:00 PM (21:00 BDT) of that day.
     */
    fun settleAtNinePmIfPastDay(
        record: AttendanceRecord,
        todayIso: String = BangladeshTime.todayIso()
    ): AttendanceRecord? {
        if (!record.isCheckedIn) return null
        val recordDate = BangladeshTime.parseIsoDate(record.dateBdt) ?: return null
        val todayDate = BangladeshTime.parseIsoDate(todayIso) ?: return null
        if (!recordDate.isBefore(todayDate)) {
            // Same day (or future): NEVER auto check out before 12:00 AM midnight!
            return null
        }

        val ninePmMs = BangladeshTime.epochMsForDateAndTime(
            isoDate = record.dateBdt,
            hour24 = AUTO_CHECKOUT_HOUR_BDT,
            minute = AUTO_CHECKOUT_MINUTE_BDT
        )
        val startMs = record.activeCheckInMs
        val elapsedMinutes = if (startMs > 0L && ninePmMs > startMs) {
            (ninePmMs - startMs) / 60_000L
        } else {
            0L
        }

        val updatedSessions = record.sessions + mapOf(
            "checkInMs" to startMs,
            "checkOutMs" to ninePmMs,
            "minutes" to elapsedMinutes,
            "autoClosedAt9Pm" to true
        )

        return record.copy(
            sessions = updatedSessions,
            isCheckedIn = false,
            activeCheckInMs = 0L,
            totalMinutes = (record.totalMinutes + elapsedMinutes).coerceAtLeast(0L)
        )
    }

    /**
     * Computes live total worked minutes for today's display without prematurely cutting off before midnight.
     */
    fun liveWorkedMinutes(record: AttendanceRecord?, nowMs: Long = BangladeshTime.nowEpochMs()): Long {
        if (record == null) return 0L
        val activeMins = if (record.isCheckedIn && record.activeCheckInMs > 0L) {
            ((nowMs - record.activeCheckInMs) / 60_000L).coerceAtLeast(0L)
        } else 0L
        return record.totalMinutes + activeMins
    }
}
