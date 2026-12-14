package com.example.domain.challenge

import com.example.data.model.ActivityLog
import com.example.data.model.ChallengeConfig
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

enum class ChallengeLifecycleState {
    UPCOMING,
    RUNNING,
    COMPLETED
}

data class ChallengeMetricCounts(
    val prospects: Int = 0,
    val planShows: Int = 0,
    val proposals: Int = 0,
    val customers: Int = 0,
    val teamMembers: Int = 0,
    val ownProspects: Int = 0,
    val teamProspects: Int = 0,
    val ownPlanShows: Int = 0,
    val teamPlanShows: Int = 0,
    val ownProposals: Int = 0,
    val teamProposals: Int = 0,
    val ownCustomers: Int = 0,
    val teamCustomers: Int = 0,
    val ownTeamMembers: Int = 0,
    val teamTeamMembers: Int = 0
)

data class ChallengePhaseReport(
    val phaseIndex: Int, // 1, 2, 3
    val titleBn: String,
    val subtitleBn: String,
    val startDateBdt: String,
    val endDateBdt: String,
    val dayCount: Int,
    val state: ChallengeLifecycleState,
    val targetProspects: Int,
    val targetPlanShows: Int,
    val targetProposals: Int,
    val targetCustomers: Int,
    val targetTeamMembers: Int,
    val dailyProspectTarget: Int,
    val dailyPlanShowTarget: Int,
    val dailyProposalTarget: Int,
    val achieved: ChallengeMetricCounts
)

data class ChallengeDailyTarget(
    val dayNumber: Int,
    val phaseIndex: Int,
    val phaseTitleBn: String,
    val dateBdt: String,
    val prospectsTarget: Int,
    val planShowTarget: Int,
    val proposalTarget: Int,
    val customerPhaseTarget: Int,
    val teamMemberPhaseTarget: Int,
    val achievedToday: ChallengeMetricCounts,
    val baseProspectsTarget: Int = prospectsTarget,
    val basePlanShowTarget: Int = planShowTarget,
    val baseProposalTarget: Int = proposalTarget,
    val carryoverProspects: Int = 0,
    val carryoverPlanShows: Int = 0,
    val carryoverProposals: Int = 0,
    val projectedTomorrowProspects: Int = baseProspectsTarget,
    val projectedTomorrowPlanShows: Int = basePlanShowTarget,
    val projectedTomorrowProposals: Int = baseProposalTarget
) {
    val hasCarryover: Boolean
        get() = carryoverProspects > 0 || carryoverPlanShows > 0 || carryoverProposals > 0
}

data class ChallengeReportSnapshot(
    val config: ChallengeConfig,
    val lifecycleState: ChallengeLifecycleState,
    val startDateBdt: String,
    val endDateBdt: String,
    val daysUntilStart: Int,
    val currentDayNumber: Int, // 0 if upcoming, 1..durationDays if running, durationDays if completed
    val activePhaseIndex: Int, // 1..3
    val phases: List<ChallengePhaseReport>,
    val totalAchieved: ChallengeMetricCounts,
    val dailySnapshot: ChallengeDailyTarget?,
    val overallProgressPct: Double = 0.0,
    val remainingProgressPct: Double = 100.0,
    val daysRemaining: Int = 0
) {
    val activePhase: ChallengePhaseReport?
        get() = phases.firstOrNull { it.phaseIndex == activePhaseIndex } ?: phases.firstOrNull()
}

data class ChallengeIntelligenceReport(
    val adherenceRatePct: Double,
    val elapsedDays: Int,
    val remainingDays: Int,
    val missedDaysCount: Int,
    val onTrackDaysCount: Int,
    val isBehindPace: Boolean,
    val isRepeatedToggling: Boolean,
    val toggleCountRecent: Int,
    val extraProspectsPerDay: Int,
    val extraPlanShowsPerDay: Int,
    val extraProposalsPerDay: Int,
    val statusSummaryBn: String,
    val suggestionsBn: List<String>,
    val motivationBn: String,
    val shouldReportToLeader: Boolean,
    val leaderReportMessageBn: String
)

enum class ChallengeGraphRange(val labelBn: String) {
    ONE_DAY("একদিন"),
    SEVEN_DAYS("সাতদিন"),
    ONE_MONTH("এক মাস"),
    ALL_TOTAL("সর্বমোট")
}

enum class ChallengeMetricType(val labelBn: String, val unitBn: String) {
    PROSPECTS("প্রসপেক্ট", "টি"),
    PLAN_SHOW("প্ল্যান শো", "টি"),
    PROPOSAL("প্রপোজাল", "টি"),
    CUSTOMER("কাস্টমার", "টি"),
    TEAM_MEMBER("টিম মেম্বার", "জন")
}

data class ChallengePastDayReport(
    val dayNumber: Int,
    val dateBdt: String,
    val phaseIndex: Int,
    val phaseTitleBn: String,
    val dailyProspectTarget: Int,
    val dailyPlanShowTarget: Int,
    val dailyProposalTarget: Int,
    val achieved: ChallengeMetricCounts
) {
    fun achievedFor(metric: ChallengeMetricType): Int = when (metric) {
        ChallengeMetricType.PROSPECTS -> achieved.prospects
        ChallengeMetricType.PLAN_SHOW -> achieved.planShows
        ChallengeMetricType.PROPOSAL -> achieved.proposals
        ChallengeMetricType.CUSTOMER -> achieved.customers
        ChallengeMetricType.TEAM_MEMBER -> achieved.teamMembers
    }

    fun targetFor(metric: ChallengeMetricType): Int = when (metric) {
        ChallengeMetricType.PROSPECTS -> dailyProspectTarget
        ChallengeMetricType.PLAN_SHOW -> dailyPlanShowTarget
        ChallengeMetricType.PROPOSAL -> dailyProposalTarget
        ChallengeMetricType.CUSTOMER -> 0
        ChallengeMetricType.TEAM_MEMBER -> 0
    }
}

data class ChallengeGraphReport(
    val range: ChallengeGraphRange,
    val days: List<ChallengePastDayReport>,
    val totalAchieved: ChallengeMetricCounts,
    val periodProspectTarget: Int,
    val periodPlanShowTarget: Int,
    val periodProposalTarget: Int,
    val periodCustomerTarget: Int,
    val periodTeamMemberTarget: Int,
    val isPartialMonth: Boolean,
    val completedMonths: List<ChallengePhaseReport>
)

object ChallengeEngine {

    const val DEFAULT_DURATION_DAYS = 90
    const val MODE_STANDARD_90 = "STANDARD_90"
    const val MODE_CUSTOM = "CUSTOM"

    fun defaultStartDateIso(today: LocalDate = BangladeshTime.todayDate()): String =
        BangladeshTime.formatDateIso(today.plusDays(1L))

    fun formatDayOrdinalBn(day: Int): String {
        if (day <= 0) return "০"
        return when (day) {
            1 -> "১ম"
            2 -> "২য়"
            3 -> "৩য়"
            4 -> "৪র্থ"
            5 -> "৫ম"
            6 -> "৬ষ্ঠ"
            7 -> "৭ম"
            8 -> "৮ম"
            9 -> "৯ম"
            10 -> "১০ম"
            else -> "${BangladeshTime.toBengaliDigits(day.toString())}তম"
        }
    }

    fun currentDayHeadlineBn(snapshot: ChallengeReportSnapshot): String =
        when (snapshot.lifecycleState) {
            ChallengeLifecycleState.RUNNING ->
                "আজ চ্যালেঞ্জের ${formatDayOrdinalBn(snapshot.currentDayNumber)} দিন"
            ChallengeLifecycleState.UPCOMING ->
                if (snapshot.daysUntilStart == 1) {
                    "আগামীকাল থেকে চ্যালেঞ্জের ১ম দিন শুরু হবে"
                } else {
                    "আর ${BangladeshTime.toBengaliDigits(snapshot.daysUntilStart.toString())} দিন পর ১ম দিন শুরু হবে"
                }
            ChallengeLifecycleState.COMPLETED ->
                "চ্যালেঞ্জ সম্পন্ন হয়েছে (${formatDayOrdinalBn(snapshot.config.durationDays)} দিন সমাপ্ত)"
        }

    fun currentDayShortBadgeBn(
        config: ChallengeConfig,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): String? {
        if (!config.isActive) return null
        val startDate = BangladeshTime.parseIsoDate(config.startDateBdt) ?: todayDate.plusDays(1L)
        val totalDays = config.durationDays.coerceIn(1, 365)
        val endDate = startDate.plusDays((totalDays - 1).toLong())
        return when {
            todayDate.isBefore(startDate) -> {
                val daysUntil = ChronoUnit.DAYS.between(todayDate, startDate).toInt().coerceAtLeast(1)
                "${BangladeshTime.toBengaliDigits(daysUntil.toString())} দিন পর"
            }
            todayDate.isAfter(endDate) -> "সম্পন্ন"
            else -> {
                val dayNum = (ChronoUnit.DAYS.between(startDate, todayDate).toInt() + 1).coerceIn(1, totalDays)
                "${formatDayOrdinalBn(dayNum)} দিন"
            }
        }
    }

    fun createStandard90Config(
        startDateBdt: String = defaultStartDateIso(),
        createdByUid: String = "",
        createdByName: String = "",
        assignedByLeader: Boolean = false,
        startedAtBdt: String = BangladeshTime.formatNowDateTimeBn()
    ): ChallengeConfig = ChallengeConfig(
        isActive = true,
        mode = MODE_STANDARD_90,
        startDateBdt = startDateBdt,
        durationDays = DEFAULT_DURATION_DAYS,
        createdByUid = createdByUid,
        createdByName = createdByName,
        assignedByLeader = assignedByLeader,
        startedAtBdt = startedAtBdt,
        phase1Prospects = 900,
        phase2Prospects = 600,
        phase3Prospects = 300,
        phase1PlanShow = 90,
        phase2PlanShow = 120,
        phase3PlanShow = 150,
        phase1Proposal = 30,
        phase2Proposal = 60,
        phase3Proposal = 90,
        phase1Customer = 10,
        phase2Customer = 20,
        phase3Customer = 30,
        phase1TeamMember = 3,
        phase2TeamMember = 5,
        phase3TeamMember = 7
    )

    fun evaluate(
        config: ChallengeConfig,
        targetUid: String,
        allProspects: List<Prospect>,
        allActivityLogs: List<ActivityLog>,
        allDownlines: List<UserProfile>,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): ChallengeReportSnapshot? {
        if (!config.isActive) return null
        val startDate = BangladeshTime.parseIsoDate(config.startDateBdt) ?: todayDate.plusDays(1L)
        val totalDays = config.durationDays.coerceIn(1, 365)
        val endDate = startDate.plusDays((totalDays - 1).toLong())
        val startIso = BangladeshTime.formatDateIso(startDate)
        val endIso = BangladeshTime.formatDateIso(endDate)

        val lifecycle = when {
            todayDate.isBefore(startDate) -> ChallengeLifecycleState.UPCOMING
            todayDate.isAfter(endDate) -> ChallengeLifecycleState.COMPLETED
            else -> ChallengeLifecycleState.RUNNING
        }
        val daysUntilStart = if (todayDate.isBefore(startDate)) {
            ChronoUnit.DAYS.between(todayDate, startDate).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val currentDayNumber = when (lifecycle) {
            ChallengeLifecycleState.UPCOMING -> 0
            ChallengeLifecycleState.RUNNING -> (ChronoUnit.DAYS.between(startDate, todayDate).toInt() + 1).coerceIn(1, totalDays)
            ChallengeLifecycleState.COMPLETED -> totalDays
        }

        val (p1Days, p2Days, p3Days) = splitIntoThreePhaseDays(totalDays)
        val phaseRanges = buildList {
            var cursor = startDate
            if (p1Days > 0) {
                val p1End = cursor.plusDays((p1Days - 1).toLong())
                add(Triple(1, cursor, p1End))
                cursor = p1End.plusDays(1L)
            }
            if (p2Days > 0) {
                val p2End = cursor.plusDays((p2Days - 1).toLong())
                add(Triple(2, cursor, p2End))
                cursor = p2End.plusDays(1L)
            }
            if (p3Days > 0) {
                val p3End = cursor.plusDays((p3Days - 1).toLong())
                add(Triple(3, cursor, p3End))
            }
        }

        val phases = phaseRanges.map { (idx, pStart, pEnd) ->
            val pStartIso = BangladeshTime.formatDateIso(pStart)
            val pEndIso = BangladeshTime.formatDateIso(pEnd)
            val daysInPhase = (ChronoUnit.DAYS.between(pStart, pEnd).toInt() + 1).coerceAtLeast(1)
            val pState = when {
                todayDate.isBefore(pStart) -> ChallengeLifecycleState.UPCOMING
                todayDate.isAfter(pEnd) -> ChallengeLifecycleState.COMPLETED
                else -> ChallengeLifecycleState.RUNNING
            }
            val (tPros, tPlan, tProp, tCust, tMember) = when (idx) {
                1 -> PhaseTargetTuple(
                    config.phase1Prospects,
                    config.phase1PlanShow,
                    config.phase1Proposal,
                    config.phase1Customer,
                    config.phase1TeamMember
                )
                2 -> PhaseTargetTuple(
                    config.phase2Prospects,
                    config.phase2PlanShow,
                    config.phase2Proposal,
                    config.phase2Customer,
                    config.phase2TeamMember
                )
                else -> PhaseTargetTuple(
                    config.phase3Prospects,
                    config.phase3PlanShow,
                    config.phase3Proposal,
                    config.phase3Customer,
                    config.phase3TeamMember
                )
            }
            val achieved = countMetricsInRange(
                targetUid = targetUid,
                fromIso = pStartIso,
                toIso = pEndIso,
                allProspects = allProspects,
                allActivityLogs = allActivityLogs,
                allDownlines = allDownlines
            )
            val titleBn = when (idx) {
                1 -> "প্রথম মাস"
                2 -> "দ্বিতীয় মাস"
                else -> "তৃতীয় মাস"
            }
            val startDayNum = ChronoUnit.DAYS.between(startDate, pStart).toInt() + 1
            val endDayNum = ChronoUnit.DAYS.between(startDate, pEnd).toInt() + 1
            val subtitleBn = "দিন ${BangladeshTime.toBengaliDigits(startDayNum.toString())}–${BangladeshTime.toBengaliDigits(endDayNum.toString())} (${BangladeshTime.toBengaliDigits(daysInPhase.toString())} দিন)"
            ChallengePhaseReport(
                phaseIndex = idx,
                titleBn = titleBn,
                subtitleBn = subtitleBn,
                startDateBdt = pStartIso,
                endDateBdt = pEndIso,
                dayCount = daysInPhase,
                state = pState,
                targetProspects = tPros,
                targetPlanShows = tPlan,
                targetProposals = tProp,
                targetCustomers = tCust,
                targetTeamMembers = tMember,
                dailyProspectTarget = perDayTarget(tPros, daysInPhase),
                dailyPlanShowTarget = perDayTarget(tPlan, daysInPhase),
                dailyProposalTarget = perDayTarget(tProp, daysInPhase),
                achieved = achieved
            )
        }

        val activePhaseIdx = when (lifecycle) {
            ChallengeLifecycleState.UPCOMING -> 1
            ChallengeLifecycleState.COMPLETED -> phases.lastOrNull()?.phaseIndex ?: 1
            ChallengeLifecycleState.RUNNING -> phases.firstOrNull { it.state == ChallengeLifecycleState.RUNNING }?.phaseIndex ?: 1
        }

        val totalAchieved = countMetricsInRange(
            targetUid = targetUid,
            fromIso = startIso,
            toIso = endIso,
            allProspects = allProspects,
            allActivityLogs = allActivityLogs,
            allDownlines = allDownlines
        )

        val overallProgressPct = computeOverallProgressPct(totalAchieved, config)
        val remainingProgressPct = ((100.0 - overallProgressPct).coerceIn(0.0, 100.0) * 10.0).toInt() / 10.0
        val daysRemaining = when (lifecycle) {
            ChallengeLifecycleState.UPCOMING -> totalDays
            ChallengeLifecycleState.RUNNING -> (totalDays - currentDayNumber).coerceAtLeast(0)
            ChallengeLifecycleState.COMPLETED -> 0
        }

        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val activePhase = phases.firstOrNull { it.phaseIndex == activePhaseIdx } ?: phases.firstOrNull()
        val dailySnapshot = if (lifecycle == ChallengeLifecycleState.RUNNING && activePhase != null) {
            val todayCounts = countMetricsInRange(
                targetUid = targetUid,
                fromIso = todayIso,
                toIso = todayIso,
                allProspects = allProspects,
                allActivityLogs = allActivityLogs,
                allDownlines = allDownlines
            )

            // Compute dynamic carryover shortfall from strictly elapsed past challenge days (< todayDate)
            val yesterdayDate = todayDate.minusDays(1L)
            var expectedPastPros = 0
            var expectedPastPlan = 0
            var expectedPastProp = 0
            if (!yesterdayDate.isBefore(startDate)) {
                val pastEnd = if (yesterdayDate.isBefore(endDate)) yesterdayDate else endDate
                val elapsedCount = (ChronoUnit.DAYS.between(startDate, pastEnd).toInt() + 1).coerceAtLeast(0)
                for (i in 0 until elapsedCount) {
                    val d = startDate.plusDays(i.toLong())
                    val p = phases.firstOrNull { ph ->
                        val ps = BangladeshTime.parseIsoDate(ph.startDateBdt)
                        val pe = BangladeshTime.parseIsoDate(ph.endDateBdt)
                        ps != null && pe != null && !d.isBefore(ps) && !d.isAfter(pe)
                    } ?: activePhase
                    expectedPastPros += p.dailyProspectTarget
                    expectedPastPlan += p.dailyPlanShowTarget
                    expectedPastProp += p.dailyProposalTarget
                }
            }
            val pastAchieved = if (!yesterdayDate.isBefore(startDate)) {
                val pastEndIso = BangladeshTime.formatDateIso(if (yesterdayDate.isBefore(endDate)) yesterdayDate else endDate)
                countMetricsInRange(
                    targetUid = targetUid,
                    fromIso = startIso,
                    toIso = pastEndIso,
                    allProspects = allProspects,
                    allActivityLogs = allActivityLogs,
                    allDownlines = allDownlines
                )
            } else {
                ChallengeMetricCounts()
            }

            val basePros = activePhase.dailyProspectTarget
            val basePlan = activePhase.dailyPlanShowTarget
            val baseProp = activePhase.dailyProposalTarget

            val maxCarryPros = (config.totalProspects - pastAchieved.prospects - basePros).coerceAtLeast(0)
            val maxCarryPlan = (config.totalPlanShow - pastAchieved.planShows - basePlan).coerceAtLeast(0)
            val maxCarryProp = (config.totalProposal - pastAchieved.proposals - baseProp).coerceAtLeast(0)

            val carryPros = (expectedPastPros - pastAchieved.prospects).coerceAtLeast(0).coerceAtMost(maxCarryPros)
            val carryPlan = (expectedPastPlan - pastAchieved.planShows).coerceAtLeast(0).coerceAtMost(maxCarryPlan)
            val carryProp = (expectedPastProp - pastAchieved.proposals).coerceAtLeast(0).coerceAtMost(maxCarryProp)

            val adjustedPros = basePros + carryPros
            val adjustedPlan = basePlan + carryPlan
            val adjustedProp = baseProp + carryProp

            // Projected tomorrow targets if today's current achieved remains incomplete
            val tomorrowDate = todayDate.plusDays(1L)
            val tomorrowPhase = if (!tomorrowDate.isAfter(endDate)) {
                phases.firstOrNull { ph ->
                    val ps = BangladeshTime.parseIsoDate(ph.startDateBdt)
                    val pe = BangladeshTime.parseIsoDate(ph.endDateBdt)
                    ps != null && pe != null && !tomorrowDate.isBefore(ps) && !tomorrowDate.isAfter(pe)
                } ?: activePhase
            } else activePhase
            val todayDeficitPros = (adjustedPros - todayCounts.prospects).coerceAtLeast(0)
            val todayDeficitPlan = (adjustedPlan - todayCounts.planShows).coerceAtLeast(0)
            val todayDeficitProp = (adjustedProp - todayCounts.proposals).coerceAtLeast(0)

            val projectedTomorrowPros = tomorrowPhase.dailyProspectTarget + todayDeficitPros
                .coerceAtMost((config.totalProspects - pastAchieved.prospects - todayCounts.prospects - tomorrowPhase.dailyProspectTarget).coerceAtLeast(0))
            val projectedTomorrowPlan = tomorrowPhase.dailyPlanShowTarget + todayDeficitPlan
                .coerceAtMost((config.totalPlanShow - pastAchieved.planShows - todayCounts.planShows - tomorrowPhase.dailyPlanShowTarget).coerceAtLeast(0))
            val projectedTomorrowProp = tomorrowPhase.dailyProposalTarget + todayDeficitProp
                .coerceAtMost((config.totalProposal - pastAchieved.proposals - todayCounts.proposals - tomorrowPhase.dailyProposalTarget).coerceAtLeast(0))

            ChallengeDailyTarget(
                dayNumber = currentDayNumber,
                phaseIndex = activePhase.phaseIndex,
                phaseTitleBn = activePhase.titleBn,
                dateBdt = todayIso,
                prospectsTarget = adjustedPros,
                planShowTarget = adjustedPlan,
                proposalTarget = adjustedProp,
                customerPhaseTarget = activePhase.targetCustomers,
                teamMemberPhaseTarget = activePhase.targetTeamMembers,
                achievedToday = todayCounts,
                baseProspectsTarget = basePros,
                basePlanShowTarget = basePlan,
                baseProposalTarget = baseProp,
                carryoverProspects = carryPros,
                carryoverPlanShows = carryPlan,
                carryoverProposals = carryProp,
                projectedTomorrowProspects = projectedTomorrowPros,
                projectedTomorrowPlanShows = projectedTomorrowPlan,
                projectedTomorrowProposals = projectedTomorrowProp
            )
        } else {
            null
        }

        return ChallengeReportSnapshot(
            config = config,
            lifecycleState = lifecycle,
            startDateBdt = startIso,
            endDateBdt = endIso,
            daysUntilStart = daysUntilStart,
            currentDayNumber = currentDayNumber,
            activePhaseIndex = activePhaseIdx,
            phases = phases,
            totalAchieved = totalAchieved,
            dailySnapshot = dailySnapshot,
            overallProgressPct = overallProgressPct,
            remainingProgressPct = remainingProgressPct,
            daysRemaining = daysRemaining
        )
    }

    fun computeOverallProgressPct(
        achieved: ChallengeMetricCounts,
        config: ChallengeConfig
    ): Double {
        val ratios = mutableListOf<Double>()
        if (config.totalProspects > 0) {
            ratios += (achieved.prospects.toDouble() / config.totalProspects.toDouble()).coerceIn(0.0, 1.0)
        }
        if (config.totalPlanShow > 0) {
            ratios += (achieved.planShows.toDouble() / config.totalPlanShow.toDouble()).coerceIn(0.0, 1.0)
        }
        if (config.totalProposal > 0) {
            ratios += (achieved.proposals.toDouble() / config.totalProposal.toDouble()).coerceIn(0.0, 1.0)
        }
        if (config.totalCustomer > 0) {
            ratios += (achieved.customers.toDouble() / config.totalCustomer.toDouble()).coerceIn(0.0, 1.0)
        }
        if (config.totalTeamMember > 0) {
            ratios += (achieved.teamMembers.toDouble() / config.totalTeamMember.toDouble()).coerceIn(0.0, 1.0)
        }
        if (ratios.isEmpty()) return 0.0
        val avgPct = (ratios.average() * 100.0).coerceIn(0.0, 100.0)
        return (avgPct * 10.0).toInt() / 10.0
    }

    fun recordChallengeStartedStats(
        existing: com.example.data.model.ChallengeStats,
        dateIso: String = BangladeshTime.todayIso(),
        startedByLeader: Boolean = false
    ): com.example.data.model.ChallengeStats {
        val tag = if (startedByLeader) "LEADER" else "SELF"
        val updatedHistory = (existing.startStopHistory + "START|$dateIso|$tag").takeLast(30)
        val toggles30d = countRecentToggleEvents(updatedHistory, dateIso)
        return existing.copy(
            startStopHistory = updatedHistory,
            toggleCount30d = toggles30d
        )
    }

    fun recordChallengeEndedStats(
        existing: com.example.data.model.ChallengeStats,
        config: ChallengeConfig,
        snapshot: ChallengeReportSnapshot,
        wasStoppedEarly: Boolean,
        dateIso: String = BangladeshTime.todayIso()
    ): com.example.data.model.ChallengeStats {
        val endKind = if (wasStoppedEarly) "STOP" else "DONE"
        val endedKey = "${config.startDateBdt}_${config.durationDays}_${config.startedAtBdt}_$endKind"
        if (existing.lastEndedKey == endedKey && endedKey.isNotBlank()) {
            return existing
        }
        val pct = snapshot.overallProgressPct.coerceIn(0.0, 100.0)
        val qualifiesTrophy = pct > 85.0
        val eventStr = "$endKind|$dateIso|${pct}%"
        val updatedHistory = (existing.startStopHistory + eventStr).takeLast(30)
        val toggles30d = countRecentToggleEvents(updatedHistory, dateIso)

        val newTrophyEarned = existing.trophyEarned || qualifiesTrophy
        val newBestPct = when {
            qualifiesTrophy -> maxOf(existing.bestProgressPct, pct)
            existing.trophyEarned -> existing.bestProgressPct
            else -> maxOf(existing.bestProgressPct, pct)
        }
        val pctBn = BangladeshTime.toBengaliDigits(
            if (pct % 1.0 == 0.0) pct.toInt().toString() else String.format(java.util.Locale.US, "%.1f", pct)
        )
        val summary = if (qualifiesTrophy) {
            "সফলভাবে চ্যালেঞ্জ সম্পন্ন হয়েছে ($pctBn% অগ্রগতি — গোল্ডেন ট্রফি অর্জিত)।"
        } else {
            "চ্যালেঞ্জ সমাপ্ত হয়েছে ($pctBn% অগ্রগতি — ট্রফির জন্য ৮৫%-এর বেশি প্রয়োজন)।"
        }

        return existing.copy(
            bestProgressPct = newBestPct,
            trophyEarned = newTrophyEarned,
            completedChallengesCount = existing.completedChallengesCount + 1,
            qualifyingChallengesCount = existing.qualifyingChallengesCount + if (qualifiesTrophy) 1 else 0,
            toggleCount30d = toggles30d,
            startStopHistory = updatedHistory,
            lastEndedKey = endedKey,
            lastResultSummaryBn = summary
        )
    }

    internal fun countRecentToggleEvents(
        history: List<String>,
        referenceDateIso: String = BangladeshTime.todayIso()
    ): Int {
        val refDate = BangladeshTime.parseIsoDate(referenceDateIso) ?: BangladeshTime.todayDate()
        val cutoff = refDate.minusDays(30L)
        return history.count { entry ->
            val parts = entry.split("|")
            val d = BangladeshTime.parseIsoDate(parts.getOrNull(1).orEmpty())
            d != null && !d.isBefore(cutoff) && !d.isAfter(refDate)
        }
    }

    fun analyzeBehavior(
        userName: String,
        snapshot: ChallengeReportSnapshot,
        pastDays: List<ChallengePastDayReport>,
        stats: com.example.data.model.ChallengeStats,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): ChallengeIntelligenceReport {
        val cleanName = userName.trim().ifBlank { "সদস্য" }
        val cfg = snapshot.config
        val elapsedDays = pastDays.size
        val remainingDays = snapshot.daysRemaining.coerceAtLeast(1)
        val toggleCountRecent = countRecentToggleEvents(stats.startStopHistory, BangladeshTime.formatDateIso(todayDate))
        val isRepeatedToggling = toggleCountRecent >= 3

        var onTrackDays = 0
        var missedDays = 0
        pastDays.forEach { day ->
            val metPros = day.dailyProspectTarget <= 0 || day.achieved.prospects >= day.dailyProspectTarget
            val metPlan = day.dailyPlanShowTarget <= 0 || day.achieved.planShows >= day.dailyPlanShowTarget
            val metProp = day.dailyProposalTarget <= 0 || day.achieved.proposals >= day.dailyProposalTarget
            if (metPros && metPlan && metProp) onTrackDays++ else missedDays++
        }

        val adherencePct = if (elapsedDays > 0) {
            ((onTrackDays.toDouble() / elapsedDays.toDouble()) * 100.0 * 10.0).toInt() / 10.0
        } else 100.0

        val remPros = (cfg.totalProspects - snapshot.totalAchieved.prospects).coerceAtLeast(0)
        val remPlan = (cfg.totalPlanShow - snapshot.totalAchieved.planShows).coerceAtLeast(0)
        val remProp = (cfg.totalProposal - snapshot.totalAchieved.proposals).coerceAtLeast(0)

        val neededProsPerDay = if (remPros > 0) ceil(remPros.toDouble() / remainingDays.toDouble()).toInt() else 0
        val neededPlanPerDay = if (remPlan > 0) ceil(remPlan.toDouble() / remainingDays.toDouble()).toInt() else 0
        val neededPropPerDay = if (remProp > 0) ceil(remProp.toDouble() / remainingDays.toDouble()).toInt() else 0

        val daily = snapshot.dailySnapshot
        val extraPros = ((daily?.carryoverProspects ?: 0)).coerceAtLeast(0)
        val extraPlan = ((daily?.carryoverPlanShows ?: 0)).coerceAtLeast(0)
        val extraProp = ((daily?.carryoverProposals ?: 0)).coerceAtLeast(0)

        val expectedPctByTime = if (cfg.durationDays > 0 && snapshot.currentDayNumber > 0) {
            (snapshot.currentDayNumber.toDouble() / cfg.durationDays.toDouble()) * 100.0
        } else 0.0
        val isBehindPace = elapsedDays >= 1 && (
            extraPros > 0 || extraPlan > 0 || extraProp > 0 ||
                (expectedPctByTime > 5.0 && snapshot.overallProgressPct < expectedPctByTime * 0.80)
            )

        val suggestions = mutableListOf<String>()
        if (daily?.hasCarryover == true) {
            val parts = buildList {
                if (extraPros > 0) add("প্রসপেক্ট +${BangladeshTime.toBengaliDigits(extraPros.toString())}টি")
                if (extraPlan > 0) add("প্ল্যান শো +${BangladeshTime.toBengaliDigits(extraPlan.toString())}টি")
                if (extraProp > 0) add("প্রপোজাল +${BangladeshTime.toBengaliDigits(extraProp.toString())}টি")
            }.joinToString(", ")
            suggestions += "গত দিনগুলোর ঘাটতি পূরণে আজ অতিরিক্ত টার্গেট যুক্ত হয়েছে ($parts)।"
        }
        if (isBehindPace) {
            suggestions += "লক্ষ্যে পৌঁছাতে বাকি ${BangladeshTime.toBengaliDigits(remainingDays.toString())} দিন গড়ে দৈনিক ${BangladeshTime.toBengaliDigits(neededProsPerDay.toString())}টি প্রসপেক্ট, ${BangladeshTime.toBengaliDigits(neededPlanPerDay.toString())}টি প্ল্যান শো ও ${BangladeshTime.toBengaliDigits(neededPropPerDay.toString())}টি প্রপোজাল সম্পন্ন করা জরুরি।"
        } else if (snapshot.lifecycleState == ChallengeLifecycleState.RUNNING) {
            suggestions += "আপনার কাজের ধারাবাহিকতা ভালো রয়েছে! প্রতিদিনের রিপোর্ট নিয়মিত ডাইরিতে লিখে রাখুন এবং আজকের টার্গেট সময়মতো পূরণ করুন।"
        } else if (snapshot.lifecycleState == ChallengeLifecycleState.UPCOMING) {
            suggestions += "চ্যালেঞ্জ শুরুর আগেই সম্ভাব্য প্রসপেক্ট তালিকা ও ডাইরি পরিকল্পনা প্রস্তুত রাখুন।"
        }
        if (isRepeatedToggling) {
            suggestions += "সাম্প্রতিক ৩০ দিনে বারবার চ্যালেঞ্জ চালু/বন্ধ (${BangladeshTime.toBengaliDigits(toggleCountRecent.toString())} বার) লক্ষ্য করা গেছে। একটি নির্দিষ্ট পরিকল্পনায় স্থির থাকলে ৮৫%+ সাফল্য ও গোল্ডেন ট্রফি অর্জন সহজ হবে।"
        }

        val statusSummaryBn = when {
            snapshot.lifecycleState == ChallengeLifecycleState.UPCOMING ->
                "চ্যালেঞ্জ শুরুর অপেক্ষায় — প্রস্তুতির সঠিক সময়।"
            isRepeatedToggling && isBehindPace ->
                "সতর্কতা: কাজের গতি কম এবং বারবার চ্যালেঞ্জ শুরু/বন্ধ হচ্ছে।"
            isBehindPace ->
                "টার্গেট থেকে কিছুটা পিছিয়ে আছেন — কাজের গতি বাড়ানো প্রয়োজন।"
            snapshot.overallProgressPct >= 85.0 ->
                "অসাধারণ! গোল্ডেন ট্রফির লক্ষ্যমাত্রা (৮৫%+) অতিক্রম করেছে।"
            else ->
                "চমৎকার গতি! আপনি নিয়মিত টার্গেট অনুযায়ী এগোচ্ছেন।"
        }

        val motivationBn = when {
            isBehindPace -> "সফল হতে পরিশ্রমের বিপরীত কিছু নেই তাই বেশি বেশি পরিশ্রম করুন এবং সফলতা অর্জন করুন।"
            snapshot.overallProgressPct >= 85.0 -> "আপনার পরিশ্রম সাফল্যের পথে এগিয়ে নিয়েছে—শেষ দিন পর্যন্ত এই ধারাবাহিকতা ধরে রাখুন!"
            else -> "প্রতিদিন ছোট ছোট সাফল্য বড় অর্জন তৈরি করে। নিয়মিত কাজ ও ডাইরি নোট বজায় রাখুন!"
        }

        val shouldReportLeader = (elapsedDays >= 2 && missedDays >= 2 && isBehindPace) || isRepeatedToggling
        val leaderReportMessageBn = buildString {
            append("$cleanName-এর চ্যালেঞ্জ পর্যবেক্ষণ রিপোর্ট: ")
            if (isRepeatedToggling) {
                append("গত ৩০ দিনে ${BangladeshTime.toBengaliDigits(toggleCountRecent.toString())} বার চ্যালেঞ্জ চালু/বন্ধ করেছেন। ")
            }
            val pctBn = BangladeshTime.toBengaliDigits(snapshot.overallProgressPct.toInt().toString())
            append("বর্তমান অগ্রগতি $pctBn%। ")
            if (isBehindPace) {
                append("গত ${BangladeshTime.toBengaliDigits(missedDays.toString())} দিন দৈনিক টার্গেট অপূর্ণ ছিল (প্রয়োজনীয় দৈনিক গতি: ${BangladeshTime.toBengaliDigits(neededProsPerDay.toString())} প্রসপেক্ট)।")
            }
        }.take(480)

        return ChallengeIntelligenceReport(
            adherenceRatePct = adherencePct,
            elapsedDays = elapsedDays,
            remainingDays = remainingDays,
            missedDaysCount = missedDays,
            onTrackDaysCount = onTrackDays,
            isBehindPace = isBehindPace,
            isRepeatedToggling = isRepeatedToggling,
            toggleCountRecent = toggleCountRecent,
            extraProspectsPerDay = neededProsPerDay,
            extraPlanShowsPerDay = neededPlanPerDay,
            extraProposalsPerDay = neededPropPerDay,
            statusSummaryBn = statusSummaryBn,
            suggestionsBn = suggestions,
            motivationBn = motivationBn,
            shouldReportToLeader = shouldReportLeader,
            leaderReportMessageBn = leaderReportMessageBn
        )
    }

    internal fun splitIntoThreePhaseDays(totalDays: Int): Triple<Int, Int, Int> {
        val safe = totalDays.coerceAtLeast(1)
        if (safe < 3) return Triple(safe, 0, 0)
        val base = safe / 3
        val rem = safe % 3
        val d1 = base + if (rem >= 1) 1 else 0
        val d2 = base + if (rem >= 2) 1 else 0
        val d3 = base
        return Triple(d1, d2, d3)
    }

    private fun perDayTarget(phaseTarget: Int, daysInPhase: Int): Int {
        if (phaseTarget <= 0 || daysInPhase <= 0) return 0
        return ceil(phaseTarget.toDouble() / daysInPhase.toDouble()).toInt().coerceAtLeast(1)
    }

    fun countMetricsInRange(
        targetUid: String,
        fromIso: String,
        toIso: String,
        allProspects: List<Prospect>,
        allActivityLogs: List<ActivityLog>,
        allDownlines: List<UserProfile>
    ): ChallengeMetricCounts {
        if (targetUid.isBlank()) return ChallengeMetricCounts()
        val fromDate = BangladeshTime.parseIsoDate(fromIso) ?: return ChallengeMetricCounts()
        val toDate = BangladeshTime.parseIsoDate(toIso) ?: return ChallengeMetricCounts()

        fun inRange(iso: String): Boolean {
            val d = BangladeshTime.parseIsoDate(iso) ?: return false
            return !d.isBefore(fromDate) && !d.isAfter(toDate)
        }

        val scopedDownlines = allDownlines
            .filter { it.uid.isNotBlank() && it.uid != targetUid && (targetUid in it.ancestorUids || it.uplineUid == targetUid) }
            .distinctBy { it.uid }
        val teamMemberUids = scopedDownlines.mapTo(HashSet()) { it.uid }

        val scopedProspects = allProspects
            .filter {
                it.ownerUid == targetUid ||
                    targetUid in it.ancestorUids ||
                    it.ownerUid in teamMemberUids
            }
            .distinctBy { it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" } }

        val scopedLogs = allActivityLogs
            .filter {
                it.actorUid == targetUid ||
                    targetUid in it.ancestorUids ||
                    it.prospectOwnerUid == targetUid ||
                    it.actorUid in teamMemberUids ||
                    it.prospectOwnerUid in teamMemberUids
            }
            .distinctBy { it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" } }

        // 1. Prospects (createdDateBdt in range + manual INVITE logs without prospectId)
        val ownCreatedProspects = scopedProspects.count { it.ownerUid == targetUid && inRange(it.createdDateBdt) }
        val teamCreatedProspects = scopedProspects.count { it.ownerUid != targetUid && inRange(it.createdDateBdt) }
        val ownManualInvites = scopedLogs.count { it.type == "INVITE" && it.prospectId.isBlank() && it.actorUid == targetUid && inRange(it.dateBdt) }
        val teamManualInvites = scopedLogs.count { it.type == "INVITE" && it.prospectId.isBlank() && it.actorUid != targetUid && inRange(it.dateBdt) }
        val ownProspects = ownCreatedProspects + ownManualInvites
        val teamProspects = teamCreatedProspects + teamManualInvites

        // 2. Plan Show (1 per unique prospect, combining PLAN_SHOWN logs + direct PLAN_SHOWN prospects without logs)
        val planShowKeysByOwner = mutableMapOf<String, Boolean>() // key -> isOwn
        scopedLogs
            .filter { it.type == "PLAN_SHOWN" && inRange(it.dateBdt) }
            .forEach { log ->
                val key = log.prospectId.ifBlank { log.id.ifBlank { "${log.actorUid}_${log.dateBdt}_${log.hashCode()}" } }
                val isOwn = log.actorUid == targetUid || log.prospectOwnerUid == targetUid
                planShowKeysByOwner.putIfAbsent(key, isOwn)
            }
        scopedProspects
            .filter { it.planShownCount > 0L && inRange(it.createdDateBdt) }
            .forEach { p ->
                val key = p.id.ifBlank { "${p.ownerUid}_${p.namePrimary}_${p.hashCode()}" }
                planShowKeysByOwner.putIfAbsent(key, p.ownerUid == targetUid)
            }
        val ownPlanShows = planShowKeysByOwner.values.count { it }
        val teamPlanShows = planShowKeysByOwner.values.count { !it }

        // 3. Proposal Complete (1 per unique prospect)
        val proposalKeysByOwner = mutableMapOf<String, Boolean>()
        scopedLogs
            .filter { it.type == "PROPOSAL_COMPLETE" && inRange(it.dateBdt) }
            .forEach { log ->
                val key = log.prospectId.ifBlank { log.id.ifBlank { "${log.actorUid}_${log.dateBdt}_${log.hashCode()}" } }
                val isOwn = log.actorUid == targetUid || log.prospectOwnerUid == targetUid
                proposalKeysByOwner.putIfAbsent(key, isOwn)
            }
        scopedProspects
            .filter { it.proposalCompletedCount > 0L && inRange(it.createdDateBdt) }
            .forEach { p ->
                val key = p.id.ifBlank { "${p.ownerUid}_${p.namePrimary}_${p.hashCode()}" }
                proposalKeysByOwner.putIfAbsent(key, p.ownerUid == targetUid)
            }
        val ownProposals = proposalKeysByOwner.values.count { it }
        val teamProposals = proposalKeysByOwner.values.count { !it }

        // 4. Customer (status == CUSTOMER or TEAM_MEMBER converted in range)
        val customerProspects = scopedProspects.filter { p ->
            (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER") &&
                inRange(p.convertedDateBdt.ifBlank { p.createdDateBdt })
        }
        val ownCustomers = customerProspects.count { it.ownerUid == targetUid }
        val teamCustomers = customerProspects.count { it.ownerUid != targetUid }

        // 5. Team Members (downlines joined in range + prospects marked TEAM_MEMBER in range not already matched by phone)
        val joinedDownlinesInRange = scopedDownlines.filter { inRange(it.joiningDateBdt) }
        val downlinePhones = joinedDownlinesInRange
            .map { BdPhoneUtils.normalize(it.phone) }
            .filter { it.length == 11 }
            .toSet()

        val ownJoinedDownlines = joinedDownlinesInRange.count { it.uplineUid == targetUid }
        val teamJoinedDownlines = joinedDownlinesInRange.count { it.uplineUid != targetUid }

        val teamMemberProspects = scopedProspects.filter { p ->
            p.status == "TEAM_MEMBER" &&
                inRange(p.convertedDateBdt.ifBlank { p.createdDateBdt }) &&
                p.normalizedPhones.none { it in downlinePhones }
        }
        val ownTeamMemberProspects = teamMemberProspects.count { it.ownerUid == targetUid }
        val teamTeamMemberProspects = teamMemberProspects.count { it.ownerUid != targetUid }

        val ownTeamMembers = ownJoinedDownlines + ownTeamMemberProspects
        val teamTeamMembers = teamJoinedDownlines + teamTeamMemberProspects

        return ChallengeMetricCounts(
            prospects = ownProspects + teamProspects,
            planShows = ownPlanShows + teamPlanShows,
            proposals = ownProposals + teamProposals,
            customers = ownCustomers + teamCustomers,
            teamMembers = ownTeamMembers + teamTeamMembers,
            ownProspects = ownProspects,
            teamProspects = teamProspects,
            ownPlanShows = ownPlanShows,
            teamPlanShows = teamPlanShows,
            ownProposals = ownProposals,
            teamProposals = teamProposals,
            ownCustomers = ownCustomers,
            teamCustomers = teamCustomers,
            ownTeamMembers = ownTeamMembers,
            teamTeamMembers = teamTeamMembers
        )
    }

    fun buildPastDays(
        snapshot: ChallengeReportSnapshot,
        targetUid: String,
        allProspects: List<Prospect>,
        allActivityLogs: List<ActivityLog>,
        allDownlines: List<UserProfile>,
        todayDate: LocalDate = BangladeshTime.todayDate()
    ): List<ChallengePastDayReport> {
        if (targetUid.isBlank() || !snapshot.config.isActive) return emptyList()
        val startDate = BangladeshTime.parseIsoDate(snapshot.startDateBdt) ?: return emptyList()
        val endDate = BangladeshTime.parseIsoDate(snapshot.endDateBdt) ?: return emptyList()
        // Only past/elapsed challenge days strictly before today (BDT)
        val yesterday = todayDate.minusDays(1L)
        val lastPastDate = if (yesterday.isBefore(endDate)) yesterday else endDate
        if (lastPastDate.isBefore(startDate)) return emptyList()

        val scopedDownlines = allDownlines
            .filter { it.uid.isNotBlank() && it.uid != targetUid && (targetUid in it.ancestorUids || it.uplineUid == targetUid) }
            .distinctBy { it.uid }
        val teamMemberUids = scopedDownlines.mapTo(HashSet()) { it.uid }

        val scopedProspects = allProspects
            .filter {
                it.ownerUid == targetUid ||
                    targetUid in it.ancestorUids ||
                    it.ownerUid in teamMemberUids
            }
            .distinctBy { it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" } }

        val scopedLogs = allActivityLogs
            .filter {
                it.actorUid == targetUid ||
                    targetUid in it.ancestorUids ||
                    it.prospectOwnerUid == targetUid ||
                    it.actorUid in teamMemberUids ||
                    it.prospectOwnerUid in teamMemberUids
            }
            .distinctBy { it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" } }

        val prospectsWithPlanLog = scopedLogs
            .filter { it.type == "PLAN_SHOWN" && it.prospectId.isNotBlank() }
            .mapTo(HashSet()) { it.prospectId }
        val prospectsWithPropLog = scopedLogs
            .filter { it.type == "PROPOSAL_COMPLETE" && it.prospectId.isNotBlank() }
            .mapTo(HashSet()) { it.prospectId }

        val createdByDate = scopedProspects.groupBy { it.createdDateBdt }
        val convertedByDate = scopedProspects
            .filter { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
            .groupBy { it.convertedDateBdt.ifBlank { it.createdDateBdt } }
        val logsByDate = scopedLogs.groupBy { it.dateBdt }
        val downlinesByDate = scopedDownlines.groupBy { it.joiningDateBdt }

        val elapsedCount = ChronoUnit.DAYS.between(startDate, lastPastDate).toInt() + 1
        val results = ArrayList<ChallengePastDayReport>(elapsedCount)

        for (i in 0 until elapsedCount) {
            val dDate = startDate.plusDays(i.toLong())
            val dIso = BangladeshTime.formatDateIso(dDate)
            val phase = snapshot.phases.firstOrNull { p ->
                val ps = BangladeshTime.parseIsoDate(p.startDateBdt)
                val pe = BangladeshTime.parseIsoDate(p.endDateBdt)
                ps != null && pe != null && !dDate.isBefore(ps) && !dDate.isAfter(pe)
            } ?: snapshot.phases.firstOrNull()

            val dayProspects = createdByDate[dIso].orEmpty()
            val dayLogs = logsByDate[dIso].orEmpty()
            val dayConverted = convertedByDate[dIso].orEmpty()
            val dayDownlines = downlinesByDate[dIso].orEmpty()

            val ownCreated = dayProspects.count { it.ownerUid == targetUid }
            val teamCreated = dayProspects.count { it.ownerUid != targetUid }
            val ownManualInvites = dayLogs.count { it.type == "INVITE" && it.prospectId.isBlank() && it.actorUid == targetUid }
            val teamManualInvites = dayLogs.count { it.type == "INVITE" && it.prospectId.isBlank() && it.actorUid != targetUid }
            val ownProspects = ownCreated + ownManualInvites
            val teamProspects = teamCreated + teamManualInvites

            val planKeys = mutableMapOf<String, Boolean>()
            dayLogs.filter { it.type == "PLAN_SHOWN" }.forEach { log ->
                val key = log.prospectId.ifBlank { log.id.ifBlank { "${log.actorUid}_${log.dateBdt}_${log.hashCode()}" } }
                planKeys.putIfAbsent(key, log.actorUid == targetUid || log.prospectOwnerUid == targetUid)
            }
            dayProspects.filter { it.planShownCount > 0L && it.id !in prospectsWithPlanLog }.forEach { p ->
                val key = p.id.ifBlank { "${p.ownerUid}_${p.namePrimary}_${p.hashCode()}" }
                planKeys.putIfAbsent(key, p.ownerUid == targetUid)
            }
            val ownPlanShows = planKeys.values.count { it }
            val teamPlanShows = planKeys.values.count { !it }

            val propKeys = mutableMapOf<String, Boolean>()
            dayLogs.filter { it.type == "PROPOSAL_COMPLETE" }.forEach { log ->
                val key = log.prospectId.ifBlank { log.id.ifBlank { "${log.actorUid}_${log.dateBdt}_${log.hashCode()}" } }
                propKeys.putIfAbsent(key, log.actorUid == targetUid || log.prospectOwnerUid == targetUid)
            }
            dayProspects.filter { it.proposalCompletedCount > 0L && it.id !in prospectsWithPropLog }.forEach { p ->
                val key = p.id.ifBlank { "${p.ownerUid}_${p.namePrimary}_${p.hashCode()}" }
                propKeys.putIfAbsent(key, p.ownerUid == targetUid)
            }
            val ownProposals = propKeys.values.count { it }
            val teamProposals = propKeys.values.count { !it }

            val ownCustomers = dayConverted.count { it.ownerUid == targetUid }
            val teamCustomers = dayConverted.count { it.ownerUid != targetUid }

            val downlinePhones = dayDownlines
                .map { BdPhoneUtils.normalize(it.phone) }
                .filter { it.length == 11 }
                .toSet()
            val ownJoined = dayDownlines.count { it.uplineUid == targetUid }
            val teamJoined = dayDownlines.count { it.uplineUid != targetUid }
            val teamMemberConverted = dayConverted.filter { p ->
                p.status == "TEAM_MEMBER" && p.normalizedPhones.none { it in downlinePhones }
            }
            val ownMembers = ownJoined + teamMemberConverted.count { it.ownerUid == targetUid }
            val teamMembers = teamJoined + teamMemberConverted.count { it.ownerUid != targetUid }

            results.add(
                ChallengePastDayReport(
                    dayNumber = i + 1,
                    dateBdt = dIso,
                    phaseIndex = phase?.phaseIndex ?: 1,
                    phaseTitleBn = phase?.titleBn ?: "প্রথম মাস",
                    dailyProspectTarget = phase?.dailyProspectTarget ?: 0,
                    dailyPlanShowTarget = phase?.dailyPlanShowTarget ?: 0,
                    dailyProposalTarget = phase?.dailyProposalTarget ?: 0,
                    achieved = ChallengeMetricCounts(
                        prospects = ownProspects + teamProspects,
                        planShows = ownPlanShows + teamPlanShows,
                        proposals = ownProposals + teamProposals,
                        customers = ownCustomers + teamCustomers,
                        teamMembers = ownMembers + teamMembers,
                        ownProspects = ownProspects,
                        teamProspects = teamProspects,
                        ownPlanShows = ownPlanShows,
                        teamPlanShows = teamPlanShows,
                        ownProposals = ownProposals,
                        teamProposals = teamProposals,
                        ownCustomers = ownCustomers,
                        teamCustomers = teamCustomers,
                        ownTeamMembers = ownMembers,
                        teamTeamMembers = teamMembers
                    )
                )
            )
        }
        return results
    }

    fun buildGraphReport(
        snapshot: ChallengeReportSnapshot,
        pastDays: List<ChallengePastDayReport>,
        range: ChallengeGraphRange,
        targetUid: String,
        allProspects: List<Prospect>,
        allActivityLogs: List<ActivityLog>,
        allDownlines: List<UserProfile>
    ): ChallengeGraphReport {
        val selectedDays = when (range) {
            ChallengeGraphRange.ONE_DAY -> pastDays.takeLast(1)
            ChallengeGraphRange.SEVEN_DAYS -> pastDays.takeLast(7)
            ChallengeGraphRange.ONE_MONTH -> pastDays.takeLast(30)
            ChallengeGraphRange.ALL_TOTAL -> pastDays
        }
        val completedMonths = snapshot.phases.filter { it.state == ChallengeLifecycleState.COMPLETED }
        if (selectedDays.isEmpty()) {
            return ChallengeGraphReport(
                range = range,
                days = emptyList(),
                totalAchieved = ChallengeMetricCounts(),
                periodProspectTarget = 0,
                periodPlanShowTarget = 0,
                periodProposalTarget = 0,
                periodCustomerTarget = 0,
                periodTeamMemberTarget = 0,
                isPartialMonth = false,
                completedMonths = completedMonths
            )
        }

        val fromIso = selectedDays.first().dateBdt
        val toIso = selectedDays.last().dateBdt
        val totalAchieved = countMetricsInRange(
            targetUid = targetUid,
            fromIso = fromIso,
            toIso = toIso,
            allProspects = allProspects,
            allActivityLogs = allActivityLogs,
            allDownlines = allDownlines
        )
        val cfg = snapshot.config
        val refPhase = snapshot.phases.firstOrNull { it.phaseIndex == selectedDays.last().phaseIndex }
            ?: snapshot.phases.firstOrNull()
        val (custTarget, memTarget) = when (range) {
            ChallengeGraphRange.ALL_TOTAL -> cfg.totalCustomer to cfg.totalTeamMember
            ChallengeGraphRange.ONE_MONTH -> (refPhase?.targetCustomers ?: cfg.phase1Customer) to (refPhase?.targetTeamMembers ?: cfg.phase1TeamMember)
            ChallengeGraphRange.SEVEN_DAYS -> {
                val pDays = (refPhase?.dayCount ?: 30).coerceAtLeast(1)
                val c = ceil(((refPhase?.targetCustomers ?: 0).toDouble() * selectedDays.size) / pDays).toInt()
                val m = ceil(((refPhase?.targetTeamMembers ?: 0).toDouble() * selectedDays.size) / pDays).toInt()
                c to m
            }
            ChallengeGraphRange.ONE_DAY -> 0 to 0
        }

        return ChallengeGraphReport(
            range = range,
            days = selectedDays,
            totalAchieved = totalAchieved,
            periodProspectTarget = selectedDays.sumOf { it.dailyProspectTarget },
            periodPlanShowTarget = selectedDays.sumOf { it.dailyPlanShowTarget },
            periodProposalTarget = selectedDays.sumOf { it.dailyProposalTarget },
            periodCustomerTarget = custTarget,
            periodTeamMemberTarget = memTarget,
            isPartialMonth = range == ChallengeGraphRange.ONE_MONTH && pastDays.size < 30,
            completedMonths = completedMonths
        )
    }

    private data class PhaseTargetTuple(
        val prospects: Int,
        val planShow: Int,
        val proposal: Int,
        val customer: Int,
        val teamMember: Int
    )
}
