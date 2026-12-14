package com.example.domain.dashboard

import com.example.data.model.ActivityLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import kotlin.math.abs

data class GlilMonthCycle(
    val monthKey: String,
    val labelBn: String,
    val cycleStart: LocalDate,
    val cycleEnd: LocalDate
)

data class PeriodMetricsSnapshot(
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val prospects: Int,
    val customers: Int,
    val convertedTotal: Int,
    val followUps: Int,
    val calls: Int,
    val conversionRatePct: Double,
    val commission: Double,
    val quarterlyBonus: Double,
    val yearlyBonus: Double
)

data class MetricComparisonBadge(
    val textBn: String,
    val isPositive: Boolean,
    val isNegative: Boolean
)

data class MonthlyOrDailyReportComparison(
    val hasPreviousPeriod: Boolean,
    val previousLabelBn: String,
    val prospects: MetricComparisonBadge,
    val customers: MetricComparisonBadge,
    val followUps: MetricComparisonBadge,
    val calls: MetricComparisonBadge,
    val conversionRate: MetricComparisonBadge,
    val commission: MetricComparisonBadge
)

/**
 * Pure Bangladesh-Time (Asia/Dhaka) GLIL Monthly & Past-Day Report calculator.
 * Enforces strict past-only boundaries starting from the user's app start date (never future days).
 */
object MonthlyReportCalculator {

    private val BENGALI_MONTHS = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    fun resolveAppStartDate(
        currentUser: UserProfile?,
        ownProspects: List<Prospect>,
        ownActivityLogs: List<ActivityLog>,
        ownAttendance: List<AttendanceRecord> = emptyList(),
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): LocalDate {
        val candidates = mutableListOf<LocalDate>()
        BangladeshTime.parseIsoDate(currentUser?.joiningDateBdt.orEmpty())?.let { candidates += it }
        ownProspects.forEach { p ->
            BangladeshTime.parseIsoDate(p.createdDateBdt)?.let { candidates += it }
            BangladeshTime.parseIsoDate(p.convertedDateBdt)?.let { candidates += it }
        }
        ownActivityLogs.forEach { l ->
            BangladeshTime.parseIsoDate(l.dateBdt)?.let { candidates += it }
        }
        ownAttendance.forEach { a ->
            BangladeshTime.parseIsoDate(a.dateBdt)?.let { candidates += it }
        }
        val earliest = candidates.filter { !it.isAfter(todayDate) }.minOrNull()
        return earliest ?: todayDate
    }

    fun glilMonthLabelBn(cycleEnd: LocalDate, cycleStart: LocalDate): String {
        val monthName = BENGALI_MONTHS.getOrElse(cycleEnd.monthValue - 1) { "" }
        val yearBn = BangladeshTime.toBengaliDigits(cycleEnd.year.toString())
        val startStr = BangladeshTime.toBengaliDigits(
            "${cycleStart.dayOfMonth.toString().padStart(2, '0')}/${cycleStart.monthValue.toString().padStart(2, '0')}"
        )
        val endStr = BangladeshTime.toBengaliDigits(
            "${cycleEnd.dayOfMonth.toString().padStart(2, '0')}/${cycleEnd.monthValue.toString().padStart(2, '0')}"
        )
        return "$monthName $yearBn ($startStr - $endStr)"
    }

    fun buildAvailableGlilMonths(
        appStartDate: LocalDate,
        cycleEndDay: Int,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        currentCycleStartDateBdt: String = "",
        currentCycleEndDateBdt: String = "",
        cycleHistory: List<com.example.data.model.BusinessCycleEntry> = emptyList()
    ): List<GlilMonthCycle> {
        val safeStart = if (appStartDate.isAfter(todayDate)) todayDate else appStartDate
        val hasCustomRange = currentCycleEndDateBdt.isNotBlank() || cycleHistory.isNotEmpty()
        if (!hasCustomRange) {
            val (firstStart, firstEnd) = BangladeshTime.currentCycleRange(cycleEndDay, safeStart)
            val (currentStart, _) = BangladeshTime.currentCycleRange(cycleEndDay, todayDate)

            val cycles = mutableListOf<GlilMonthCycle>()
            var cursorStart = firstStart
            var cursorEnd = firstEnd
            var guard = 0
            while (!cursorStart.isAfter(currentStart) && !cursorStart.isAfter(todayDate) && guard < 120) {
                val monthKey = "${cursorEnd.year}-${cursorEnd.monthValue.toString().padStart(2, '0')}"
                cycles += GlilMonthCycle(
                    monthKey = monthKey,
                    labelBn = glilMonthLabelBn(cursorEnd, cursorStart),
                    cycleStart = cursorStart,
                    cycleEnd = cursorEnd
                )
                val nextRef = cursorEnd.plusDays(1L)
                val (nextStart, nextEnd) = BangladeshTime.currentCycleRange(cycleEndDay, nextRef)
                if (!nextStart.isAfter(cursorStart)) break
                cursorStart = nextStart
                cursorEnd = nextEnd
                guard += 1
            }
            return cycles.reversed()
        }

        val (firstStart, firstEnd) = BangladeshTime.resolveActiveCycleRange(
            cycleEndDay = cycleEndDay,
            cycleStartDateBdt = currentCycleStartDateBdt,
            cycleEndDateBdt = currentCycleEndDateBdt,
            cycleHistory = cycleHistory,
            referenceDate = safeStart
        )
        val (currentStart, _) = BangladeshTime.resolveActiveCycleRange(
            cycleEndDay = cycleEndDay,
            cycleStartDateBdt = currentCycleStartDateBdt,
            cycleEndDateBdt = currentCycleEndDateBdt,
            cycleHistory = cycleHistory,
            referenceDate = todayDate
        )

        val cycles = mutableListOf<GlilMonthCycle>()
        var cursorStart = firstStart
        var cursorEnd = firstEnd
        var guard = 0
        while (!cursorStart.isAfter(currentStart) && !cursorStart.isAfter(todayDate) && guard < 120) {
            val monthKey = "${cursorEnd.year}-${cursorEnd.monthValue.toString().padStart(2, '0')}"
            cycles += GlilMonthCycle(
                monthKey = monthKey,
                labelBn = glilMonthLabelBn(cursorEnd, cursorStart),
                cycleStart = cursorStart,
                cycleEnd = cursorEnd
            )
            val nextRef = cursorEnd.plusDays(1L)
            val (nextStart, nextEnd) = BangladeshTime.resolveActiveCycleRange(
                cycleEndDay = cycleEndDay,
                cycleStartDateBdt = currentCycleStartDateBdt,
                cycleEndDateBdt = currentCycleEndDateBdt,
                cycleHistory = cycleHistory,
                referenceDate = nextRef
            )
            if (!nextStart.isAfter(cursorStart)) break
            cursorStart = nextStart
            cursorEnd = nextEnd
            guard += 1
        }
        return cycles.reversed()
    }

    fun previousGlilCycle(
        cycle: GlilMonthCycle,
        cycleEndDay: Int,
        cycleHistory: List<com.example.data.model.BusinessCycleEntry> = emptyList(),
        currentCycleStartDateBdt: String = "",
        currentCycleEndDateBdt: String = ""
    ): GlilMonthCycle {
        val prevRef = cycle.cycleStart.minusDays(1L)
        val (pStart, pEnd) = if (cycleHistory.isNotEmpty() || currentCycleEndDateBdt.isNotBlank()) {
            BangladeshTime.resolveActiveCycleRange(
                cycleEndDay = cycleEndDay,
                cycleStartDateBdt = currentCycleStartDateBdt,
                cycleEndDateBdt = currentCycleEndDateBdt,
                cycleHistory = cycleHistory,
                referenceDate = prevRef
            )
        } else {
            BangladeshTime.currentCycleRange(cycleEndDay, prevRef)
        }
        val monthKey = "${pEnd.year}-${pEnd.monthValue.toString().padStart(2, '0')}"
        return GlilMonthCycle(
            monthKey = monthKey,
            labelBn = glilMonthLabelBn(pEnd, pStart),
            cycleStart = pStart,
            cycleEnd = pEnd
        )
    }

    /**
     * Returns strictly completed past days inside [month] starting from [appStartDate],
     * never including today or any future date.
     */
    fun buildSelectablePastDays(
        month: GlilMonthCycle,
        appStartDate: LocalDate,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): List<LocalDate> {
        val yesterday = todayDate.minusDays(1L)
        val effectiveStart = maxOf(month.cycleStart, appStartDate)
        val effectiveEnd = minOf(month.cycleEnd, yesterday)
        if (effectiveEnd.isBefore(effectiveStart)) return emptyList()

        val days = mutableListOf<LocalDate>()
        var cursor = effectiveStart
        var guard = 0
        while (!cursor.isAfter(effectiveEnd) && guard < 40) {
            days += cursor
            cursor = cursor.plusDays(1L)
            guard += 1
        }
        return days.reversed()
    }

    fun computeMetricsForRange(
        fromDate: LocalDate,
        toDate: LocalDate,
        ownProspects: List<Prospect>,
        ownActivityLogs: List<ActivityLog>,
        designation: Designation,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        includePeriodBonuses: Boolean = true,
        bonusAnchorDate: LocalDate = toDate
    ): PeriodMetricsSnapshot {
        val clampedTo = if (toDate.isAfter(todayDate)) todayDate else toDate
        if (clampedTo.isBefore(fromDate)) {
            return PeriodMetricsSnapshot(
                fromDate = fromDate,
                toDate = clampedTo,
                prospects = 0,
                customers = 0,
                convertedTotal = 0,
                followUps = 0,
                calls = 0,
                conversionRatePct = 0.0,
                commission = 0.0,
                quarterlyBonus = 0.0,
                yearlyBonus = 0.0
            )
        }

        fun inRange(iso: String): Boolean {
            val d = BangladeshTime.parseIsoDate(iso) ?: return false
            return !d.isBefore(fromDate) && !d.isAfter(clampedTo)
        }

        val createdCount = ownProspects.count { inRange(it.createdDateBdt) }
        val convertedInRange = ownProspects.filter {
            (it.status == "CUSTOMER" || it.status == "TEAM_MEMBER") && inRange(it.convertedDateBdt)
        }
        val customerCount = convertedInRange.count { it.status == "CUSTOMER" }
        val convertedTotal = convertedInRange.size
        val commission = convertedInRange.sumOf { it.commissionEarned }

        // Count calls accurately without double-counting log + lastCallDateBdt for same prospect on same date
        val callLogsInRange = ownActivityLogs.filter { it.type == "CALL" && inRange(it.dateBdt) }
        val callLogKeys = callLogsInRange
            .filter { it.prospectId.isNotBlank() }
            .mapTo(HashSet()) { "${it.prospectId}_${it.dateBdt}" }
        val unloggedProspectCalls = ownProspects.count { p ->
            inRange(p.lastCallDateBdt) && "${p.id}_${p.lastCallDateBdt}" !in callLogKeys
        }
        val callsCount = callLogsInRange.size + unloggedProspectCalls

        // Count follow-ups per day (distinct prospects touched by call/followup/comment logs or last call/comment date)
        val followUpKeys = HashSet<String>()
        ownActivityLogs.forEachIndexed { idx, log ->
            if (inRange(log.dateBdt) && log.type in setOf("CALL", "FOLLOWUP", "COMMENT")) {
                val targetKey = log.prospectId.ifBlank { log.id.ifBlank { "log_$idx" } }
                followUpKeys.add("${log.dateBdt}|$targetKey")
            }
        }
        ownProspects.forEach { p ->
            if (inRange(p.lastCallDateBdt)) {
                followUpKeys.add("${p.lastCallDateBdt}|${p.id}")
            }
            if (inRange(p.lastCommentDateBdt)) {
                followUpKeys.add("${p.lastCommentDateBdt}|${p.id}")
            }
        }
        val followUpsCount = followUpKeys.size

        val conversionRatePct = when {
            createdCount > 0 -> (convertedTotal * 100.0 / createdCount).coerceAtMost(100.0)
            convertedTotal > 0 -> 100.0
            else -> 0.0
        }

        val (qBonus, yBonus) = if (includePeriodBonuses) {
            val anchor = if (bonusAnchorDate.isAfter(todayDate)) todayDate else bonusAnchorDate
            val (qStart, qEnd) = BangladeshTime.currentQuarterRange(anchor)
            val effectiveQEnd = minOf(qEnd, clampedTo)
            val qConverted = ownProspects.filter { p ->
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)
                d != null && !d.isBefore(qStart) && !d.isAfter(effectiveQEnd) &&
                    (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER")
            }
            val qPrem = qConverted.sumOf { it.policyPremium }
            val qProdMonths = qConverted
                .groupBy { p ->
                    val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)!!
                    d.year to d.monthValue
                }
                .count { (_, list) -> list.sumOf { it.policyPremium } >= CbsCalculator.PRODUCTIVE_MONTH_MIN_NCP }
            val quarterly = CbsCalculator.calculateQuarterlyBonus(
                fycp = qPrem,
                ncp = qPrem,
                productiveMonths = qProdMonths,
                designation = designation
            )

            val yStart = LocalDate.of(anchor.year, 1, 1)
            val yConverted = ownProspects.filter { p ->
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)
                d != null && !d.isBefore(yStart) && !d.isAfter(clampedTo) &&
                    (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER")
            }
            val yComm = yConverted.sumOf { it.commissionEarned }
            val yearly = CbsCalculator.calculateFirstYearIncentiveBonus(
                earnedFirstYearBasicCommission = yComm,
                inforcedNewPolicies = yConverted.size
            )
            quarterly to yearly
        } else {
            0.0 to 0.0
        }

        return PeriodMetricsSnapshot(
            fromDate = fromDate,
            toDate = clampedTo,
            prospects = createdCount,
            customers = customerCount,
            convertedTotal = convertedTotal,
            followUps = followUpsCount,
            calls = callsCount,
            conversionRatePct = conversionRatePct,
            commission = commission,
            quarterlyBonus = qBonus,
            yearlyBonus = yBonus
        )
    }

    fun comparePeriods(
        current: PeriodMetricsSnapshot,
        previous: PeriodMetricsSnapshot?,
        previousLabelBn: String
    ): MonthlyOrDailyReportComparison {
        if (previous == null) {
            val neutral = MetricComparisonBadge("পূর্ববর্তী তথ্য নেই", isPositive = false, isNegative = false)
            return MonthlyOrDailyReportComparison(
                hasPreviousPeriod = false,
                previousLabelBn = previousLabelBn,
                prospects = neutral,
                customers = neutral,
                followUps = neutral,
                calls = neutral,
                conversionRate = neutral,
                commission = neutral
            )
        }

        fun intBadge(curr: Int, prev: Int): MetricComparisonBadge {
            val diff = curr - prev
            val absBn = BangladeshTime.toBengaliDigits(abs(diff).toString())
            return when {
                diff > 0 -> MetricComparisonBadge("+$absBn ($previousLabelBn চেয়ে বেশি)", true, false)
                diff < 0 -> MetricComparisonBadge("-$absBn ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        fun pctBadge(curr: Double, prev: Double): MetricComparisonBadge {
            val diff = curr - prev
            val absStr = BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", abs(diff)))
            return when {
                diff >= 0.05 -> MetricComparisonBadge("+$absStr% ($previousLabelBn চেয়ে বেশি)", true, false)
                diff <= -0.05 -> MetricComparisonBadge("-$absStr% ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        fun currencyBadge(curr: Double, prev: Double): MetricComparisonBadge {
            val diff = curr - prev
            val formattedAbs = BangladeshTime.formatBdCurrency(abs(diff))
            return when {
                diff >= 1.0 -> MetricComparisonBadge("+$formattedAbs ($previousLabelBn চেয়ে বেশি)", true, false)
                diff <= -1.0 -> MetricComparisonBadge("-$formattedAbs ($previousLabelBn চেয়ে কম)", false, true)
                else -> MetricComparisonBadge("সমান ($previousLabelBn অনুযায়ী)", false, false)
            }
        }

        return MonthlyOrDailyReportComparison(
            hasPreviousPeriod = true,
            previousLabelBn = previousLabelBn,
            prospects = intBadge(current.prospects, previous.prospects),
            customers = intBadge(current.customers, previous.customers),
            followUps = intBadge(current.followUps, previous.followUps),
            calls = intBadge(current.calls, previous.calls),
            conversionRate = pctBadge(current.conversionRatePct, previous.conversionRatePct),
            commission = currencyBadge(current.commission, previous.commission)
        )
    }
}
