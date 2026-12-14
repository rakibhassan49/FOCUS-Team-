package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.challenge.ChallengeGraphRange
import com.example.domain.challenge.ChallengeGraphReport
import com.example.domain.challenge.ChallengeLifecycleState
import com.example.domain.challenge.ChallengeMetricCounts
import com.example.domain.challenge.ChallengeMetricType
import com.example.domain.challenge.ChallengePastDayReport
import com.example.domain.challenge.ChallengePhaseReport
import com.example.domain.challenge.ChallengeReportSnapshot
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import java.time.LocalDate

@Composable
fun ChallengeReportSummaryCard(
    snapshot: ChallengeReportSnapshot,
    onOpenChallenge: () -> Unit
) {
    val cfg = snapshot.config
    val activeOrFirstPhase = snapshot.activePhase ?: snapshot.phases.firstOrNull()
    val dailyTarget = snapshot.dailySnapshot
    val currentPhaseCounts = activeOrFirstPhase?.achieved ?: ChallengeMetricCounts()

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_challenge_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = FocusIndigo)
                    Column {
                        Text(
                            text = if (cfg.mode == ChallengeEngine.MODE_CUSTOM) {
                                "${bnNum(cfg.durationDays)} দিনের চ্যালেঞ্জ টার্গেট"
                            } else {
                                "৯০ দিনের চ্যালেঞ্জ টার্গেট"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        Text(
                            text = "${BangladeshTime.formatDisplayDate(snapshot.startDateBdt)} – ${BangladeshTime.formatDisplayDate(snapshot.endDateBdt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = FocusIndigo.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = challengeLifecycleLabelBn(snapshot),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (cfg.assignedByLeader && cfg.createdByName.isNotBlank()) {
                Text(
                    text = "টিম লিডার (${cfg.createdByName}) কর্তৃক নির্ধারিত",
                    style = MaterialTheme.typography.labelSmall,
                    color = FocusPurple,
                    fontWeight = FontWeight.SemiBold
                )
            }

            ChallengeDayHighlightBanner(
                snapshot = snapshot,
                testTag = "profile_challenge_current_day_badge"
            )

            // Daily Targets Section — ALWAYS visible on Profile while challenge is active
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FocusIncomeGreen.copy(alpha = 0.08f),
                border = BorderStroke(0.5.dp, FocusIncomeGreen.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_challenge_daily_targets_box")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val dailyHeading = when (snapshot.lifecycleState) {
                        ChallengeLifecycleState.RUNNING ->
                            "প্রতিদিনের টার্গেট (${dailyTarget?.phaseTitleBn ?: ""} • ${ChallengeEngine.formatDayOrdinalBn(snapshot.currentDayNumber)} দিন)"
                        ChallengeLifecycleState.UPCOMING ->
                            "প্রতিদিনের টার্গেট (${activeOrFirstPhase?.titleBn ?: "প্রথম মাস"} • শুরু হলে প্রযোজ্য)"
                        ChallengeLifecycleState.COMPLETED ->
                            "প্রতিদিনের টার্গেট (চ্যালেঞ্জ সম্পন্ন)"
                    }
                    Text(
                        text = dailyHeading,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = FocusIncomeGreen
                    )

                    val achievedToday = dailyTarget?.achievedToday ?: ChallengeMetricCounts()
                    val prosTarget = dailyTarget?.prospectsTarget ?: activeOrFirstPhase?.dailyProspectTarget ?: 0
                    val planTarget = dailyTarget?.planShowTarget ?: activeOrFirstPhase?.dailyPlanShowTarget ?: 0
                    val propTarget = dailyTarget?.proposalTarget ?: activeOrFirstPhase?.dailyProposalTarget ?: 0
                    val custTarget = dailyTarget?.customerPhaseTarget ?: activeOrFirstPhase?.targetCustomers ?: 0
                    val memTarget = dailyTarget?.teamMemberPhaseTarget ?: activeOrFirstPhase?.targetTeamMembers ?: 0

                    ChallengeProgressRow(
                        title = "প্রসপেক্ট (দৈনিক)",
                        done = achievedToday.prospects,
                        target = prosTarget,
                        ownCount = achievedToday.ownProspects,
                        teamCount = achievedToday.teamProspects,
                        unit = "টি",
                        valueTag = "profile_challenge_daily_prospects"
                    )
                    ChallengeProgressRow(
                        title = "প্ল্যান শো (দৈনিক)",
                        done = achievedToday.planShows,
                        target = planTarget,
                        ownCount = achievedToday.ownPlanShows,
                        teamCount = achievedToday.teamPlanShows,
                        unit = "টি",
                        valueTag = "profile_challenge_daily_plan_show"
                    )
                    ChallengeProgressRow(
                        title = "প্রপোজাল কমপ্লিট (দৈনিক)",
                        done = achievedToday.proposals,
                        target = propTarget,
                        ownCount = achievedToday.ownProposals,
                        teamCount = achievedToday.teamProposals,
                        unit = "টি",
                        valueTag = "profile_challenge_daily_proposal"
                    )
                    ChallengeProgressRow(
                        title = "কাস্টমার (${activeOrFirstPhase?.titleBn ?: "মাসিক"} লক্ষ্য)",
                        done = currentPhaseCounts.customers,
                        target = custTarget,
                        ownCount = currentPhaseCounts.ownCustomers,
                        teamCount = currentPhaseCounts.teamCustomers,
                        unit = "টি",
                        valueTag = "profile_challenge_daily_customer"
                    )
                    ChallengeProgressRow(
                        title = "টিম মেম্বার (${activeOrFirstPhase?.titleBn ?: "মাসিক"} লক্ষ্য)",
                        done = currentPhaseCounts.teamMembers,
                        target = memTarget,
                        ownCount = currentPhaseCounts.ownTeamMembers,
                        teamCount = currentPhaseCounts.teamTeamMembers,
                        unit = "জন",
                        valueTag = "profile_challenge_daily_team_member"
                    )
                    if (dailyTarget?.hasCarryover == true) {
                        Text(
                            text = "গত দিনের অপূর্ণ টার্গেট আজকের সাথে সমন্বিত হয়েছে",
                            style = MaterialTheme.typography.labelSmall,
                            color = FocusOrange,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("profile_challenge_carryover_note")
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenChallenge,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("profile_open_challenge_button")
            ) {
                Icon(Icons.Filled.BarChart, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("বিস্তারিত রিপোর্ট দেখুন", color = FocusIndigo, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ChallengeGraphReportCard(
    graphReport: ChallengeGraphReport,
    selectedRange: ChallengeGraphRange,
    selectedMetric: ChallengeMetricType,
    selectedPastDayIso: String?,
    onSelectRange: (ChallengeGraphRange) -> Unit,
    onSelectMetric: (ChallengeMetricType) -> Unit,
    onSelectPastDay: (ChallengePastDayReport) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_graph_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = FocusIndigo.copy(alpha = 0.12f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = "গ্রাফ রিপোর্ট",
                            tint = FocusIndigo,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "গ্রাফ আকারে রিপোর্ট",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "শুধুমাত্র গত হওয়া দিনের ফলাফল",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4 Range Chips: একদিন, সাতদিন, এক মাস, সর্বমোট
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChallengeGraphRange.entries.forEach { range ->
                    val selected = selectedRange == range
                    val tag = when (range) {
                        ChallengeGraphRange.ONE_DAY -> "challenge_graph_range_one_day"
                        ChallengeGraphRange.SEVEN_DAYS -> "challenge_graph_range_seven_days"
                        ChallengeGraphRange.ONE_MONTH -> "challenge_graph_range_one_month"
                        ChallengeGraphRange.ALL_TOTAL -> "challenge_graph_range_all_total"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) FocusIndigo else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectRange(range) }
                            .testTag(tag)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                            Text(
                                text = range.labelBn,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (graphReport.days.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_graph_empty_state")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = FocusIndigo.copy(alpha = 0.65f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "এখনো কোনো গত দিনের রিপোর্ট তৈরি হয়নি",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "চ্যালেঞ্জ শুরুর পর প্রথম দিন সম্পূর্ণ অতিক্রান্ত হলে (বাংলাদেশ সময় অনুযায়ী) গত দিনের গ্রাফ ও রিপোর্ট এখানে দেখাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val firstDay = graphReport.days.first()
                val lastDay = graphReport.days.last()
                val rangeCaption = when {
                    selectedRange == ChallengeGraphRange.ONE_DAY ->
                        "সর্বশেষ গত দিন: ${ChallengeEngine.formatDayOrdinalBn(lastDay.dayNumber)} দিন (${BangladeshTime.formatDisplayDate(lastDay.dateBdt)})"
                    graphReport.isPartialMonth ->
                        "গত ${bnNum(graphReport.days.size)} দিন (${BangladeshTime.formatDisplayDate(firstDay.dateBdt)} – ${BangladeshTime.formatDisplayDate(lastDay.dateBdt)}) • ১ মাস পূর্ণ না হওয়ায় সম্পন্ন ${bnNum(graphReport.days.size)} দিনের রিপোর্ট"
                    else ->
                        "${selectedRange.labelBn}: গত ${bnNum(graphReport.days.size)} দিন (${BangladeshTime.formatDisplayDate(firstDay.dateBdt)} – ${BangladeshTime.formatDisplayDate(lastDay.dateBdt)})"
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FocusIndigo.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = rangeCaption,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusIndigo,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("challenge_graph_range_caption")
                    )
                }

                if (selectedRange != ChallengeGraphRange.ONE_DAY) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChallengeMetricType.entries.forEach { metric ->
                            val isSelected = selectedMetric == metric
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectMetric(metric) },
                                label = {
                                    Text(
                                        text = metric.labelBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = FocusIndigo,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                if (selectedRange == ChallengeGraphRange.ONE_DAY) {
                    SinglePastDayCategoryChart(day = lastDay)
                } else {
                    MultiDayTimelineBarChart(
                        days = graphReport.days,
                        metric = selectedMetric,
                        selectedPastDayIso = selectedPastDayIso,
                        onSelectPastDay = onSelectPastDay
                    )
                }

                HorizontalDivider()

                Text(
                    text = "${selectedRange.labelBn} মোট ফলাফল (${bnNum(graphReport.days.size)} দিন • নিজ + টিম)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                ChallengeGraphTotalsBlock(graphReport = graphReport)
            }
        }
    }
}

@Composable
private fun SinglePastDayCategoryChart(day: ChallengePastDayReport) {
    val metrics = ChallengeMetricType.entries
    val values = metrics.map { m -> day.achievedFor(m) to day.targetFor(m) }
    val maxVal = values.maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1) ?: 1

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_report_graph_canvas")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${ChallengeEngine.formatDayOrdinalBn(day.dayNumber)} দিন — লক্ষ্য বনাম অর্জন",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(color = FocusIndigo.copy(alpha = 0.28f), label = "লক্ষ্য")
                    LegendDot(color = FocusIndigo, label = "অর্জন")
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
            ) {
                val topPad = 14.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(20f)
                val baselineY = topPad + chartHeight
                val gridColor = Color.Gray.copy(alpha = 0.22f)

                for (step in 1..3) {
                    val y = topPad + chartHeight * (1f - step / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                }
                drawLine(
                    color = gridColor,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 1.2.dp.toPx()
                )

                val slotWidth = size.width / metrics.size
                val barW = (slotWidth * 0.26f).coerceIn(12.dp.toPx(), 26.dp.toPx())
                val gap = 4.dp.toPx()

                metrics.forEachIndexed { idx, _ ->
                    val (achieved, target) = values[idx]
                    val centerX = slotWidth * idx + slotWidth / 2f

                    if (target > 0) {
                        val tHeight = ((target.toFloat() / maxVal.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            color = FocusIndigo.copy(alpha = 0.28f),
                            topLeft = Offset(centerX - barW - gap / 2f, baselineY - tHeight),
                            size = Size(barW, tHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }

                    val aHeight = if (achieved > 0) {
                        ((achieved.toFloat() / maxVal.toFloat()) * chartHeight).coerceAtLeast(6.dp.toPx())
                    } else 3.dp.toPx()
                    val aStartX = if (target > 0) centerX + gap / 2f else centerX - barW / 2f
                    val met = target > 0 && achieved >= target
                    val brush = Brush.verticalGradient(
                        colors = if (met) listOf(FocusIncomeGreen, FocusIncomeGreen.copy(alpha = 0.72f))
                        else listOf(FocusIndigo, FocusPurple)
                    )
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(aStartX, baselineY - aHeight),
                        size = Size(barW, aHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                metrics.forEachIndexed { idx, metric ->
                    val (achieved, target) = values[idx]
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (target > 0) "${bnNum(achieved)}/${bnNum(target)}" else bnNum(achieved),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (target > 0 && achieved >= target) FocusIncomeGreen else FocusIndigo,
                            maxLines = 1
                        )
                        Text(
                            text = metric.labelBn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiDayTimelineBarChart(
    days: List<ChallengePastDayReport>,
    metric: ChallengeMetricType,
    selectedPastDayIso: String?,
    onSelectPastDay: (ChallengePastDayReport) -> Unit
) {
    val maxDayTarget = days.maxOfOrNull { it.targetFor(metric) } ?: 0
    val maxVal = maxOf(
        days.maxOfOrNull { it.achievedFor(metric) } ?: 0,
        maxDayTarget,
        1
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_report_graph_canvas")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${metric.labelBn} — প্রতিদিনের গ্রাফ (${bnNum(days.size)} দিন)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                if (maxDayTarget > 0) {
                    LegendDot(color = FocusOrange, label = "দৈনিক লক্ষ্য: ${bnNum(maxDayTarget)}")
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useScroll = days.size > 9
                val slotDp = if (useScroll) 38.dp else (maxWidth / days.size.coerceAtLeast(1))
                val totalChartWidth = if (useScroll) slotDp * days.size else maxWidth
                val scrollState = rememberScrollState()

                Column(
                    modifier = if (useScroll) Modifier.horizontalScroll(scrollState) else Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(totalChartWidth)
                            .height(165.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .matchParentSize()
                        ) {
                            val topPad = 14.dp.toPx()
                            val bottomPad = 4.dp.toPx()
                            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
                            val baselineY = topPad + chartH

                            drawLine(
                                color = Color.Gray.copy(alpha = 0.28f),
                                start = Offset(0f, baselineY),
                                end = Offset(size.width, baselineY),
                                strokeWidth = 1.dp.toPx()
                            )

                            if (maxDayTarget > 0) {
                                val targetY = baselineY - (maxDayTarget.toFloat() / maxVal.toFloat()) * chartH
                                drawLine(
                                    color = FocusOrange.copy(alpha = 0.8f),
                                    start = Offset(0f, targetY),
                                    end = Offset(size.width, targetY),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                )
                            }

                            val slotPx = size.width / days.size.coerceAtLeast(1)
                            val barW = (slotPx * 0.56f).coerceIn(10.dp.toPx(), 28.dp.toPx())

                            days.forEachIndexed { index, d ->
                                val achieved = d.achievedFor(metric)
                                val target = d.targetFor(metric)
                                val barH = if (achieved > 0) {
                                    ((achieved.toFloat() / maxVal.toFloat()) * chartH).coerceAtLeast(6.dp.toPx())
                                } else 3.dp.toPx()
                                val x = slotPx * index + (slotPx - barW) / 2f
                                val selected = d.dateBdt == selectedPastDayIso
                                val met = target > 0 && achieved >= target

                                if (selected) {
                                    drawRoundRect(
                                        color = FocusIndigo.copy(alpha = 0.14f),
                                        topLeft = Offset(slotPx * index + 2.dp.toPx(), topPad - 6.dp.toPx()),
                                        size = Size((slotPx - 4.dp.toPx()).coerceAtLeast(6f), chartH + 8.dp.toPx()),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                    )
                                }

                                val barColorStart = when {
                                    met -> FocusIncomeGreen
                                    selected -> FocusIndigo
                                    else -> FocusIndigo.copy(alpha = 0.82f)
                                }
                                val barColorEnd = if (met) FocusIncomeGreen.copy(alpha = 0.7f) else FocusPurple.copy(alpha = 0.85f)
                                drawRoundRect(
                                    brush = Brush.verticalGradient(listOf(barColorStart, barColorEnd)),
                                    topLeft = Offset(x, baselineY - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                        }

                        // Transparent clickable columns over each day bar so tapping inspects that past day!
                        Row(modifier = Modifier.matchParentSize()) {
                            days.forEach { d ->
                                Box(
                                    modifier = Modifier
                                        .width(slotDp)
                                        .height(165.dp)
                                        .clickable { onSelectPastDay(d) }
                                        .testTag("challenge_graph_bar_day_${d.dayNumber}")
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.width(totalChartWidth)) {
                        days.forEach { d ->
                            val achieved = d.achievedFor(metric)
                            val isSelected = d.dateBdt == selectedPastDayIso
                            Column(
                                modifier = Modifier
                                    .width(slotDp)
                                    .clickable { onSelectPastDay(d) }
                                    .padding(top = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = bnNum(achieved),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "দি-${bnNum(d.dayNumber)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            val tappedDay = days.firstOrNull { it.dateBdt == selectedPastDayIso } ?: days.last()
            val tappedVal = tappedDay.achievedFor(metric)
            Text(
                text = "নির্বাচিত: ${ChallengeEngine.formatDayOrdinalBn(tappedDay.dayNumber)} দিন (${BangladeshTime.formatDisplayDate(tappedDay.dateBdt)}) — ${metric.labelBn}: ${bnNum(tappedVal)} ${metric.unitBn}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = FocusIndigo
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChallengeGraphTotalsBlock(graphReport: ChallengeGraphReport) {
    val achieved = graphReport.totalAchieved
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChallengeProgressRow(
            title = "প্রসপেক্ট",
            done = achieved.prospects,
            target = graphReport.periodProspectTarget,
            ownCount = achieved.ownProspects,
            teamCount = achieved.teamProspects,
            unit = "টি",
            valueTag = "challenge_graph_total_prospects"
        )
        ChallengeProgressRow(
            title = "প্ল্যান শো",
            done = achieved.planShows,
            target = graphReport.periodPlanShowTarget,
            ownCount = achieved.ownPlanShows,
            teamCount = achieved.teamPlanShows,
            unit = "টি",
            valueTag = "challenge_graph_total_plan_show"
        )
        ChallengeProgressRow(
            title = "প্রপোজাল কমপ্লিট",
            done = achieved.proposals,
            target = graphReport.periodProposalTarget,
            ownCount = achieved.ownProposals,
            teamCount = achieved.teamProposals,
            unit = "টি",
            valueTag = "challenge_graph_total_proposal"
        )
        if (graphReport.periodCustomerTarget > 0) {
            ChallengeProgressRow(
                title = "কাস্টমার",
                done = achieved.customers,
                target = graphReport.periodCustomerTarget,
                ownCount = achieved.ownCustomers,
                teamCount = achieved.teamCustomers,
                unit = "টি",
                valueTag = "challenge_graph_total_customer"
            )
        } else {
            ChallengeMetricCountOnlyRow(
                title = "কাস্টমার",
                done = achieved.customers,
                ownCount = achieved.ownCustomers,
                teamCount = achieved.teamCustomers,
                unit = "টি",
                valueTag = "challenge_graph_total_customer"
            )
        }
        if (graphReport.periodTeamMemberTarget > 0) {
            ChallengeProgressRow(
                title = "টিম মেম্বার",
                done = achieved.teamMembers,
                target = graphReport.periodTeamMemberTarget,
                ownCount = achieved.ownTeamMembers,
                teamCount = achieved.teamTeamMembers,
                unit = "জন",
                valueTag = "challenge_graph_total_team_member"
            )
        } else {
            ChallengeMetricCountOnlyRow(
                title = "টিম মেম্বার",
                done = achieved.teamMembers,
                ownCount = achieved.ownTeamMembers,
                teamCount = achieved.teamTeamMembers,
                unit = "জন",
                valueTag = "challenge_graph_total_team_member"
            )
        }
    }
}

@Composable
fun ChallengePastDailyReportCard(
    pastDays: List<ChallengePastDayReport>,
    selectedPastDayIso: String?,
    onSelectPastDay: (ChallengePastDayReport) -> Unit
) {
    val context = LocalContext.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_past_daily_report_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "প্রতিদিনের রিপোর্ট (গত দিনসমূহ)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "গত হওয়া যেকোনো দিনের বিস্তারিত রিপোর্ট দেখুন",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (pastDays.isNotEmpty()) {
                    val selectedDay = pastDays.firstOrNull { it.dateBdt == selectedPastDayIso } ?: pastDays.last()
                    OutlinedButton(
                        onClick = {
                            val minMs = BangladeshTime.parseIsoDate(pastDays.first().dateBdt)?.let {
                                BangladeshTime.epochMsForDateAndTime(pastDays.first().dateBdt, 0, 0)
                            }
                            val maxMs = BangladeshTime.parseIsoDate(pastDays.last().dateBdt)?.let {
                                BangladeshTime.epochMsForDateAndTime(pastDays.last().dateBdt, 23, 59)
                            }
                            val initDate = BangladeshTime.parseIsoDate(selectedDay.dateBdt) ?: BangladeshTime.todayDate().minusDays(1L)
                            val dialog = DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    val pickedIso = BangladeshTime.formatDateIso(LocalDate.of(y, m + 1, d))
                                    pastDays.firstOrNull { it.dateBdt == pickedIso }?.let(onSelectPastDay)
                                },
                                initDate.year,
                                initDate.monthValue - 1,
                                initDate.dayOfMonth
                            )
                            minMs?.let { dialog.datePicker.minDate = it }
                            maxMs?.let { dialog.datePicker.maxDate = it }
                            dialog.show()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("challenge_past_day_calendar_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = "গত দিন নির্বাচন", tint = FocusIndigo, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("তারিখ বাছাই", style = MaterialTheme.typography.labelSmall, color = FocusIndigo, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (pastDays.isEmpty()) {
                Text(
                    text = "গত হওয়া কোনো দিন এখনো নেই। প্রতিটি দিন শেষ হলে স্বয়ংক্রিয়ভাবে সেই দিনের রিপোর্ট এখানে যুক্ত হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val selectedIdx = pastDays.indexOfFirst { it.dateBdt == selectedPastDayIso }.let {
                    if (it >= 0) it else pastDays.lastIndex
                }
                val selectedDay = pastDays[selectedIdx]

                // Quick-select chips for past days (latest first)
                val reversedDays = remember(pastDays) { pastDays.asReversed() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    reversedDays.forEach { d ->
                        val isSelected = d.dateBdt == selectedDay.dateBdt
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectPastDay(d) },
                            label = {
                                Text(
                                    text = "${ChallengeEngine.formatDayOrdinalBn(d.dayNumber)} দিন (${BangladeshTime.formatDisplayDate(d.dateBdt)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FocusIndigo,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("challenge_past_day_chip_${d.dayNumber}")
                        )
                    }
                }

                // Selected Past Day Header & Stepper + Metrics
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FocusIndigo.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_past_day_detail_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (selectedIdx > 0) onSelectPastDay(pastDays[selectedIdx - 1]) },
                                enabled = selectedIdx > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("challenge_past_day_prev_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "আগের দিন")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ChallengeEngine.formatDayOrdinalBn(selectedDay.dayNumber)} দিন (${selectedDay.phaseTitleBn})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIndigo,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = BangladeshTime.formatDisplayDate(selectedDay.dateBdt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { if (selectedIdx < pastDays.lastIndex) onSelectPastDay(pastDays[selectedIdx + 1]) },
                                enabled = selectedIdx < pastDays.lastIndex,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("challenge_past_day_next_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "পরের দিন")
                            }
                        }

                        ChallengeProgressRow(
                            title = "প্রসপেক্ট",
                            done = selectedDay.achieved.prospects,
                            target = selectedDay.dailyProspectTarget,
                            ownCount = selectedDay.achieved.ownProspects,
                            teamCount = selectedDay.achieved.teamProspects,
                            unit = "টি",
                            valueTag = "challenge_past_day_prospects"
                        )
                        ChallengeProgressRow(
                            title = "প্ল্যান শো",
                            done = selectedDay.achieved.planShows,
                            target = selectedDay.dailyPlanShowTarget,
                            ownCount = selectedDay.achieved.ownPlanShows,
                            teamCount = selectedDay.achieved.teamPlanShows,
                            unit = "টি",
                            valueTag = "challenge_past_day_plan_show"
                        )
                        ChallengeProgressRow(
                            title = "প্রপোজাল কমপ্লিট",
                            done = selectedDay.achieved.proposals,
                            target = selectedDay.dailyProposalTarget,
                            ownCount = selectedDay.achieved.ownProposals,
                            teamCount = selectedDay.achieved.teamProposals,
                            unit = "টি",
                            valueTag = "challenge_past_day_proposal"
                        )
                        ChallengeMetricCountOnlyRow(
                            title = "কাস্টমার",
                            done = selectedDay.achieved.customers,
                            ownCount = selectedDay.achieved.ownCustomers,
                            teamCount = selectedDay.achieved.teamCustomers,
                            unit = "টি",
                            valueTag = "challenge_past_day_customer"
                        )
                        ChallengeMetricCountOnlyRow(
                            title = "টিম মেম্বার",
                            done = selectedDay.achieved.teamMembers,
                            ownCount = selectedDay.achieved.ownTeamMembers,
                            teamCount = selectedDay.achieved.teamTeamMembers,
                            unit = "জন",
                            valueTag = "challenge_past_day_team_member"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChallengeCompletedMonthsCard(
    snapshot: ChallengeReportSnapshot,
    completedMonths: List<ChallengePhaseReport>
) {
    var selectedPhaseIdx by remember(completedMonths) { mutableStateOf<Int?>(null) }
    val displayedMonths = remember(completedMonths, selectedPhaseIdx) {
        if (selectedPhaseIdx == null) completedMonths
        else completedMonths.filter { it.phaseIndex == selectedPhaseIdx }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("challenge_completed_months_section")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "প্রতিমাসের রিপোর্ট (গত হওয়া মাস)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (completedMonths.isEmpty()) {
                val firstOrActivePhase = snapshot.activePhase ?: snapshot.phases.firstOrNull()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("challenge_completed_months_empty")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "এখনো কোনো পূর্ণ মাস শেষ হয়নি",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val infoText = if (firstOrActivePhase != null) {
                            "${firstOrActivePhase.titleBn} (${BangladeshTime.formatDisplayDate(firstOrActivePhase.startDateBdt)} – ${BangladeshTime.formatDisplayDate(firstOrActivePhase.endDateBdt)}) শেষ হলেই গত হওয়া মাসের সম্পূর্ণ রিপোর্ট এখানে প্রদর্শিত হবে।"
                        } else {
                            "কোনো পূর্ণ মাস শেষ হলে গত হওয়া মাসের রিপোর্ট এখানে দেখাবে।"
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedPhaseIdx == null,
                        onClick = { selectedPhaseIdx = null },
                        label = { Text("সব গত মাস (${bnNum(completedMonths.size)})", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FocusIndigo,
                            selectedLabelColor = Color.White
                        )
                    )
                    completedMonths.forEach { phase ->
                        FilterChip(
                            selected = selectedPhaseIdx == phase.phaseIndex,
                            onClick = { selectedPhaseIdx = phase.phaseIndex },
                            label = { Text(phase.titleBn, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FocusIndigo,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("challenge_completed_month_chip_${phase.phaseIndex}")
                        )
                    }
                }

                displayedMonths.forEach { phase ->
                    ChallengePhaseCard(phase = phase)
                }
            }
        }
    }
}

@Composable
private fun ChallengeMetricCountOnlyRow(
    title: String,
    done: Int,
    ownCount: Int,
    teamCount: Int,
    unit: String,
    valueTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = "নিজ: ${bnNum(ownCount)} • টিম: ${bnNum(teamCount)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = FocusIndigo.copy(alpha = 0.1f)
        ) {
            Text(
                text = "${bnNum(done)} $unit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = FocusIndigo,
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag(valueTag)
            )
        }
    }
}
