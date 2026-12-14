package com.example.domain.time

import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

object BangladeshTime {
    val ZONE_DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")
    val BD_ZONE: ZoneId = ZONE_DHAKA

    private val DATE_ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val DATE_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val TIME_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("hh:mm a")
    private val DATETIME_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy, hh:mm a")

    private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun nowZoned(): ZonedDateTime = ZonedDateTime.now(ZONE_DHAKA)

    fun todayDate(): LocalDate = nowZoned().toLocalDate()

    fun todayIso(): String = todayDate().format(DATE_ISO_FORMATTER)

    fun nowEpochMs(): Long = Instant.now().toEpochMilli()

    fun epochToZoned(epochMs: Long): ZonedDateTime =
        Instant.ofEpochMilli(epochMs).atZone(ZONE_DHAKA)

    fun formatDateIso(date: LocalDate): String = date.format(DATE_ISO_FORMATTER)

    fun parseIsoDate(iso: String): LocalDate? = runCatching {
        LocalDate.parse(iso.trim(), DATE_ISO_FORMATTER)
    }.getOrNull()

    fun epochMsForDateAndTime(isoDate: String, hour24: Int, minute: Int = 0): Long {
        val date = parseIsoDate(isoDate) ?: return 0L
        return ZonedDateTime.of(
            date,
            LocalTime.of(hour24.coerceIn(0, 23), minute.coerceIn(0, 59)),
            ZONE_DHAKA
        ).toInstant().toEpochMilli()
    }

    fun todayEndEpochMs(): Long =
        todayDate().atTime(23, 59, 59).atZone(ZONE_DHAKA).toInstant().toEpochMilli()

    fun isFutureDateBdt(isoDate: String): Boolean {
        val parsed = parseIsoDate(isoDate) ?: return false
        return parsed.isAfter(todayDate())
    }

    fun formatDisplayDate(iso: String, useBengaliDigits: Boolean = true): String {
        val date = parseIsoDate(iso) ?: return iso
        val formatted = date.format(DATE_DISPLAY_FORMATTER)
        return if (useBengaliDigits) toBengaliDigits(formatted) else formatted
    }

    fun formatNowTimeBn(): String {
        val zoned = nowZoned()
        return formatZonedTimeBn(zoned)
    }

    fun formatNowDateTimeBn(): String {
        val zoned = nowZoned()
        return formatZonedDateTimeBn(zoned)
    }

    fun formatZonedTimeBn(zoned: ZonedDateTime): String {
        val period = when (zoned.hour) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..17 -> "বিকাল"
            in 18..19 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = if (zoned.hour % 12 == 0) 12 else zoned.hour % 12
        val min = zoned.minute.toString().padStart(2, '0')
        return "$period ${toBengaliDigits("$hour12:$min")}"
    }

    fun formatZonedDateTimeBn(zoned: ZonedDateTime): String {
        val dateStr = toBengaliDigits(zoned.format(DATE_DISPLAY_FORMATTER))
        return "$dateStr, ${formatZonedTimeBn(zoned)}"
    }

    fun formatEpochDateTimeBn(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return formatZonedDateTimeBn(epochToZoned(epochMs))
    }

    fun formatDurationBn(totalMinutes: Long): String {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${toBengaliDigits(hours.toString())} ঘণ্টা ${toBengaliDigits(mins.toString())} মিনিট"
            hours > 0 -> "${toBengaliDigits(hours.toString())} ঘণ্টা"
            else -> "${toBengaliDigits(mins.toString())} মিনিট"
        }
    }

    fun toBengaliDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(BENGALI_DIGITS[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val idx = BENGALI_DIGITS.indexOf(ch)
            if (idx >= 0) {
                sb.append(('0'.code + idx).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Formats a number using South Asian / Bangladeshi comma grouping:
     * 1000000 -> ১০,০০,০০০
     */
    fun formatBdCurrency(amount: Double, includeSymbol: Boolean = true): String {
        val rounded = amount.roundToLong()
        val formatted = formatBdInteger(rounded)
        return if (includeSymbol) "$formatted৳" else formatted
    }

    fun formatBdInteger(value: Long): String {
        val negative = value < 0
        val digits = kotlin.math.abs(value).toString()
        val result = if (digits.length <= 3) {
            digits
        } else {
            val lastThree = digits.takeLast(3)
            var remaining = digits.dropLast(3)
            val groups = mutableListOf<String>()
            while (remaining.length > 2) {
                groups.add(0, remaining.takeLast(2))
                remaining = remaining.dropLast(2)
            }
            if (remaining.isNotEmpty()) {
                groups.add(0, remaining)
            }
            "${groups.joinToString(",")},$lastThree"
        }
        val signed = if (negative) "-$result" else result
        return toBengaliDigits(signed)
    }

    /**
     * Formats live raw digit string into Bangladeshi comma grouping (e.g. 1000000 -> ১০,০০,০০০).
     */
    fun formatBdInputDigits(raw: String): String {
        val clean = toEnglishDigits(raw).filter { it.isDigit() }
        if (clean.isEmpty()) return ""
        val value = clean.toLongOrNull() ?: return toBengaliDigits(clean)
        return formatBdInteger(value)
    }

    /**
     * Computes the business cycle start/end dates in BDT given configurable cycleEndDay (default 15: 16th to 15th).
     */
    fun currentCycleRange(cycleEndDay: Int = 15, referenceDate: LocalDate = todayDate()): Pair<LocalDate, LocalDate> {
        val clampedEndDay = cycleEndDay.coerceIn(1, 28)
        return if (referenceDate.dayOfMonth <= clampedEndDay) {
            val prevMonth = referenceDate.minusMonths(1)
            val startDay = (clampedEndDay + 1).coerceAtMost(prevMonth.lengthOfMonth())
            val start = prevMonth.withDayOfMonth(startDay)
            val end = referenceDate.withDayOfMonth(clampedEndDay.coerceAtMost(referenceDate.lengthOfMonth()))
            start to end
        } else {
            val nextMonth = referenceDate.plusMonths(1)
            val startDay = (clampedEndDay + 1).coerceAtMost(referenceDate.lengthOfMonth())
            val start = referenceDate.withDayOfMonth(startDay)
            val end = nextMonth.withDayOfMonth(clampedEndDay.coerceAtMost(nextMonth.lengthOfMonth()))
            start to end
        }
    }

    /**
     * Resolves the active or historical business month range using Admin's configured exact closing date.
     * Enforces the rule: every new business month starts on the exact day AFTER the previous month ended.
     */
    fun resolveActiveCycleRange(
        cycleEndDay: Int = 15,
        cycleStartDateBdt: String = "",
        cycleEndDateBdt: String = "",
        cycleHistory: List<com.example.data.model.BusinessCycleEntry> = emptyList(),
        referenceDate: LocalDate = todayDate()
    ): Pair<LocalDate, LocalDate> {
        val explicitEnd = parseIsoDate(cycleEndDateBdt)
        val explicitStart = parseIsoDate(cycleStartDateBdt)
            ?: explicitEnd?.let { end ->
                val (_, defaultStart) = currentCycleRange(cycleEndDay, end)
                // wait: derive fallback start as day after previous cycle ended
                val defaultRange = currentCycleRange(cycleEndDay, end)
                if (!defaultRange.first.isAfter(end)) defaultRange.first else end.minusDays(29)
            }

        // Check recorded history entries first if referenceDate matches any past closed month
        cycleHistory.forEach { entry ->
            val hStart = parseIsoDate(entry.startDateBdt)
            val hEnd = parseIsoDate(entry.endDateBdt)
            if (hStart != null && hEnd != null && !hEnd.isBefore(hStart) &&
                !referenceDate.isBefore(hStart) && !referenceDate.isAfter(hEnd)
            ) {
                return hStart to hEnd
            }
        }

        if (explicitStart != null && explicitEnd != null && !explicitEnd.isBefore(explicitStart)) {
            if (!referenceDate.isBefore(explicitStart) && !referenceDate.isAfter(explicitEnd)) {
                return explicitStart to explicitEnd
            }
            if (referenceDate.isAfter(explicitEnd)) {
                // Previous month ended on explicitEnd -> next month starts on explicitEnd + 1 day
                val clampedEndDay = cycleEndDay.coerceIn(1, 28)
                var nextStart = explicitEnd.plusDays(1L)
                val firstTargetMonth = if (nextStart.dayOfMonth <= clampedEndDay) {
                    nextStart
                } else {
                    nextStart.plusMonths(1L)
                }
                var nextEnd = firstTargetMonth.withDayOfMonth(clampedEndDay.coerceAtMost(firstTargetMonth.lengthOfMonth()))
                if (nextEnd.isBefore(nextStart)) {
                    val m = firstTargetMonth.plusMonths(1L)
                    nextEnd = m.withDayOfMonth(clampedEndDay.coerceAtMost(m.lengthOfMonth()))
                }
                if (!referenceDate.isBefore(nextStart) && !referenceDate.isAfter(nextEnd)) {
                    return nextStart to nextEnd
                }
                var guard = 0
                while (referenceDate.isAfter(nextEnd) && guard < 120) {
                    nextStart = nextEnd.plusDays(1L)
                    val targetM = if (nextStart.dayOfMonth <= clampedEndDay) nextStart else nextStart.plusMonths(1L)
                    nextEnd = targetM.withDayOfMonth(clampedEndDay.coerceAtMost(targetM.lengthOfMonth()))
                    if (!referenceDate.isBefore(nextStart) && !referenceDate.isAfter(nextEnd)) {
                        return nextStart to nextEnd
                    }
                    guard++
                }
                return nextStart to nextEnd
            }
        }
        return currentCycleRange(cycleEndDay, referenceDate)
    }

    fun currentCycleRange(
        settings: com.example.data.model.AppSettings,
        referenceDate: LocalDate = todayDate()
    ): Pair<LocalDate, LocalDate> = resolveActiveCycleRange(
        cycleEndDay = settings.cycleEndDay.toInt(),
        cycleStartDateBdt = settings.currentCycleStartDateBdt,
        cycleEndDateBdt = settings.currentCycleEndDateBdt,
        cycleHistory = settings.parsedCycleHistory(),
        referenceDate = referenceDate
    )

    fun isDateInCurrentCycle(isoDate: String, cycleEndDay: Int = 15): Boolean {
        val date = parseIsoDate(isoDate) ?: return false
        val (start, end) = currentCycleRange(cycleEndDay)
        return !date.isBefore(start) && !date.isAfter(end)
    }

    fun isDateInCurrentCycle(
        isoDate: String,
        settings: com.example.data.model.AppSettings,
        referenceDate: LocalDate = todayDate()
    ): Boolean {
        val date = parseIsoDate(isoDate) ?: return false
        val (start, end) = currentCycleRange(settings, referenceDate)
        return !date.isBefore(start) && !date.isAfter(end)
    }

    fun currentQuarterRange(referenceDate: LocalDate = todayDate()): Pair<LocalDate, LocalDate> {
        val quarterStartMonth = when (referenceDate.monthValue) {
            in 1..3 -> 1
            in 4..6 -> 4
            in 7..9 -> 7
            else -> 10
        }
        val start = LocalDate.of(referenceDate.year, quarterStartMonth, 1)
        val endMonth = start.plusMonths(2)
        val end = endMonth.withDayOfMonth(endMonth.lengthOfMonth())
        return start to end
    }

    fun quarterLabelBn(start: LocalDate): String {
        val months = when (start.monthValue) {
            1 -> "জানুয়ারি - মার্চ"
            4 -> "এপ্রিল - জুন"
            7 -> "জুলাই - সেপ্টেম্বর"
            else -> "অক্টোবর - ডিসেম্বর"
        }
        return "$months ${toBengaliDigits(start.year.toString())}"
    }

    fun currentMonthKey(cycleEndDay: Int = 15, referenceDate: LocalDate = todayDate()): String {
        val (_, end) = currentCycleRange(cycleEndDay, referenceDate)
        return "${end.year}-${end.monthValue.toString().padStart(2, '0')}"
    }

    fun currentMonthKey(
        settings: com.example.data.model.AppSettings,
        referenceDate: LocalDate = todayDate()
    ): String {
        val (_, end) = currentCycleRange(settings, referenceDate)
        return "${end.year}-${end.monthValue.toString().padStart(2, '0')}"
    }

    data class MeetingJoinWindowStatus(
        val canJoin: Boolean,
        val startZoned: ZonedDateTime?,
        val joinOpensAt: ZonedDateTime?,
        val reasonBn: String
    )

    fun parseMeetingStartZoned(
        dateBdt: String,
        startTime24: String,
        timeBdt: String = ""
    ): ZonedDateTime? {
        val date = parseIsoDate(dateBdt) ?: return null
        val time = parseClockTime(startTime24) ?: parseClockTime(timeBdt) ?: return null
        return ZonedDateTime.of(date, time, ZONE_DHAKA)
    }

    fun evaluateMeetingJoinWindow(
        dateBdt: String,
        startTime24: String,
        timeBdt: String = "",
        now: ZonedDateTime = nowZoned()
    ): MeetingJoinWindowStatus {
        val start = parseMeetingStartZoned(dateBdt, startTime24, timeBdt)
            ?: return MeetingJoinWindowStatus(
                canJoin = true,
                startZoned = null,
                joinOpensAt = null,
                reasonBn = ""
            )
        val opensAt = start.minusMinutes(15)
        val canJoin = !now.isBefore(opensAt)
        val reason = if (canJoin) {
            ""
        } else {
            val openText = if (opensAt.toLocalDate() == now.toLocalDate()) {
                formatZonedTimeBn(opensAt)
            } else {
                formatZonedDateTimeBn(opensAt)
            }
            "মিটিং শুরুর ১৫ মিনিট আগে ($openText থেকে) জয়েন করা যাবে"
        }
        return MeetingJoinWindowStatus(
            canJoin = canJoin,
            startZoned = start,
            joinOpensAt = opensAt,
            reasonBn = reason
        )
    }

    private fun parseClockTime(raw: String): LocalTime? {
        val clean = toEnglishDigits(raw).trim()
        if (clean.isEmpty()) return null
        val match = Regex("""(\d{1,2})\s*:\s*(\d{1,2})""").find(clean) ?: return null
        val hourRaw = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (minute !in 0..59) return null

        val lower = clean.lowercase()
        val hour24 = when {
            lower.contains("দুপুর") -> when (hourRaw) {
                12 -> 12
                in 1..5 -> hourRaw + 12
                else -> hourRaw
            }
            lower.contains("বিকাল") || lower.contains("বিকেল") || lower.contains("সন্ধ্যা") -> {
                if (hourRaw in 1..11) hourRaw + 12 else hourRaw
            }
            lower.contains("রাত") -> when {
                hourRaw == 12 -> 0
                hourRaw in 6..11 -> hourRaw + 12
                else -> hourRaw
            }
            lower.contains("সকাল") -> when (hourRaw) {
                12 -> 0
                else -> hourRaw
            }
            lower.contains("pm") -> if (hourRaw in 1..11) hourRaw + 12 else hourRaw
            lower.contains("am") -> if (hourRaw == 12) 0 else hourRaw
            else -> hourRaw
        }
        if (hour24 !in 0..23) return null
        return runCatching { LocalTime.of(hour24, minute) }.getOrNull()
    }
}
