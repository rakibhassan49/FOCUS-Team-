package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.cbs.PolicyTermBracket
import com.example.domain.dashboard.MetricComparisonBadge
import com.example.domain.dashboard.MonthlyReportCalculator
import com.example.domain.followup.FollowUpLogic
import com.example.domain.time.BangladeshTime
import com.example.ui.components.UnifiedProspectCard
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import com.example.ui.viewmodel.FocusViewModel
import java.time.LocalDate

private enum class PersonalDetailSection {
    GRID,
    PROSPECTS,
    NEW_PROSPECTS,
    CUSTOMERS,
    CONVERSION,
    FOLLOWUP,
    CALLS,
    COMMISSION,
    SALARY,
    QUARTERLY_BONUS,
    YEARLY_BONUS,
    MONTHLY_REPORT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalDashboardScreen(
    currentUser: UserProfile?,
    ownProspects: List<Prospect>,
    ownActivityLogs: List<ActivityLog>,
    cycleEndDay: Int,
    onProspectClick: (Prospect) -> Unit,
    onCallRequested: (Prospect) -> Unit,
    onBack: () -> Unit,
    ownAttendanceHistory: List<AttendanceRecord> = emptyList(),
    appSettings: AppSettings? = null,
    isAdminInspectMode: Boolean = false
) {
    var activeSection by remember { mutableStateOf(PersonalDetailSection.GRID) }

    BackHandler {
        if (activeSection != PersonalDetailSection.GRID) {
            activeSection = PersonalDetailSection.GRID
        } else {
            onBack()
        }
    }

    val resolvedSettings = remember(appSettings, cycleEndDay) {
        appSettings ?: AppSettings(cycleEndDay = cycleEndDay.toLong())
    }
    val designation = Designation.fromCode(currentUser?.designation ?: "FA")
    val todayDate = BangladeshTime.todayDate()
    val todayIso = BangladeshTime.todayIso()

    val newProspectsCycle = remember(ownProspects, resolvedSettings) {
        ownProspects.filter { BangladeshTime.isDateInCurrentCycle(it.createdDateBdt, resolvedSettings) }
    }
    val customers = remember(ownProspects) {
        ownProspects.filter { it.status == "CUSTOMER" }
    }
    val convertedTotal = remember(ownProspects) {
        ownProspects.count { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
    }
    val conversionRate = if (ownProspects.isEmpty()) 0.0 else (convertedTotal * 100.0 / ownProspects.size)

    val followUpToday = remember(ownProspects, todayDate) {
        ownProspects.filter { FollowUpLogic.evaluate(it, todayDate).isDueToday }
    }
    val todayCallLogs = remember(ownActivityLogs, todayIso) {
        ownActivityLogs.filter { it.type == "CALL" && it.dateBdt == todayIso }
    }

    val convertedCycleProspects = remember(ownProspects, resolvedSettings) {
        ownProspects.filter {
            (it.status == "CUSTOMER" || it.status == "TEAM_MEMBER") &&
                BangladeshTime.isDateInCurrentCycle(it.convertedDateBdt, resolvedSettings)
        }
    }
    val cycleCommission = remember(convertedCycleProspects) {
        convertedCycleProspects.sumOf { it.commissionEarned }
    }
    val cyclePremium = remember(convertedCycleProspects) {
        convertedCycleProspects.sumOf { it.policyPremium }
    }
    val cyclePolicyCount = convertedCycleProspects.size
    val cycleCbs = remember(cyclePremium, cycleCommission, cyclePolicyCount, designation) {
        val allowance = CbsCalculator.calculateBusinessAllowance(
            fycp = cyclePremium,
            newBusinessCount = cyclePolicyCount,
            designation = designation
        )
        val mobile = CbsCalculator.calculateMobileBill(
            fycp = cyclePremium,
            newBusinessCount = cyclePolicyCount,
            designation = designation
        )
        val tax = cycleCommission * CbsCalculator.DEFAULT_TAX_RATE
        val netComm = cycleCommission - tax
        val totalSalary = netComm + allowance + mobile
        listOf(
            "মোট কমিশন" to cycleCommission,
            "ট্যাক্স (১৫%)" to tax,
            "নেট কমিশন" to netComm,
            "ব্যবসায়িক সাপোর্ট ভাতা" to allowance,
            "মোবাইল ভাতা" to mobile,
            "সর্বমোট বেতন" to totalSalary
        ) to totalSalary
    }

    // Quarterly Bonus + History strictly starting from user's joiningDateBdt
    val (qStart, qEnd) = remember { BangladeshTime.currentQuarterRange() }
    val currentQuarterProspects = remember(ownProspects, qStart, qEnd) {
        ownProspects.filter { p ->
            val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)
            d != null && !d.isBefore(qStart) && !d.isAfter(qEnd) &&
                (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER")
        }
    }
    val currentQuarterPremium = remember(currentQuarterProspects) {
        currentQuarterProspects.sumOf { it.policyPremium }
    }
    val currentQuarterProductiveMonths = remember(currentQuarterProspects) {
        currentQuarterProspects
            .groupBy { p ->
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)!!
                d.year to d.monthValue
            }
            .count { (_, list) -> list.sumOf { it.policyPremium } >= CbsCalculator.PRODUCTIVE_MONTH_MIN_NCP }
    }
    val currentQuarterlyBonus = remember(currentQuarterPremium, currentQuarterProductiveMonths, designation) {
        CbsCalculator.calculateQuarterlyBonus(
            fycp = currentQuarterPremium,
            ncp = currentQuarterPremium,
            productiveMonths = currentQuarterProductiveMonths,
            designation = designation
        )
    }
    val quarterHistory = remember(ownProspects, currentUser?.joiningDateBdt, designation) {
        val joinDate = BangladeshTime.parseIsoDate(currentUser?.joiningDateBdt.orEmpty()) ?: todayDate
        val (joinQStart, _) = BangladeshTime.currentQuarterRange(joinDate)
        val list = mutableListOf<Triple<String, Double, Double>>() // Label, Premium, Bonus
        var cursor = joinQStart
        while (!cursor.isAfter(qStart)) {
            val endMonth = cursor.plusMonths(2)
            val end = endMonth.withDayOfMonth(endMonth.lengthOfMonth())
            val qItems = ownProspects.filter { p ->
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)
                d != null && !d.isBefore(cursor) && !d.isAfter(end) &&
                    (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER")
            }
            val prem = qItems.sumOf { it.policyPremium }
            val prodMonths = qItems
                .groupBy { p ->
                    val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)!!
                    d.year to d.monthValue
                }
                .count { (_, mList) -> mList.sumOf { it.policyPremium } >= CbsCalculator.PRODUCTIVE_MONTH_MIN_NCP }
            val bonus = CbsCalculator.calculateQuarterlyBonus(
                fycp = prem,
                ncp = prem,
                productiveMonths = prodMonths,
                designation = designation
            )
            if (prem > 0.0 || cursor == qStart) {
                list.add(Triple(BangladeshTime.quarterLabelBn(cursor), prem, bonus))
            }
            cursor = cursor.plusMonths(3)
        }
        list.reversed()
    }

    // Yearly Incentive Bonus & Reward (Current Calendar Year in BDT)
    val yearlyConverted = remember(ownProspects, todayDate) {
        ownProspects.filter { p ->
            val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)
            d != null && d.year == todayDate.year && (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER")
        }
    }
    val yearlyPremium = yearlyConverted.sumOf { it.policyPremium }
    val yearlyCommission = yearlyConverted.sumOf { it.commissionEarned }
    val yearlyProductiveMonths = remember(yearlyConverted) {
        yearlyConverted
            .groupBy { p ->
                val d = BangladeshTime.parseIsoDate(p.convertedDateBdt)!!
                d.year to d.monthValue
            }
            .count { (_, list) -> list.sumOf { it.policyPremium } >= CbsCalculator.PRODUCTIVE_MONTH_MIN_NCP }
    }
    val yearlyBonus = remember(yearlyCommission, yearlyConverted) {
        CbsCalculator.calculateFirstYearIncentiveBonus(
            earnedFirstYearBasicCommission = yearlyCommission,
            inforcedNewPolicies = yearlyConverted.size
        )
    }
    val yearlyRewardLabel = remember(yearlyPremium, yearlyProductiveMonths, designation) {
        CbsCalculator.evaluateYearlyRewardBn(
            yearlyFycp = yearlyPremium,
            productiveMonths = yearlyProductiveMonths,
            designation = designation
        )
    }

    val title = when (activeSection) {
        PersonalDetailSection.GRID -> if (isAdminInspectMode) {
            "ড্যাশবোর্ড (${currentUser?.name.orEmpty().ifBlank { "ব্যবহারকারী" }})"
        } else {
            "ব্যক্তিগত ড্যাশবোর্ড"
        }
        PersonalDetailSection.PROSPECTS -> "সকল প্রস্পেক্ট"
        PersonalDetailSection.NEW_PROSPECTS -> "নতুন প্রস্পেক্ট (চলতি মাস)"
        PersonalDetailSection.CUSTOMERS -> "কাস্টমার তালিকা"
        PersonalDetailSection.CONVERSION -> "কনভার্শন রেট"
        PersonalDetailSection.FOLLOWUP -> "আজকের ফলোআপ"
        PersonalDetailSection.CALLS -> "আজকের কল লগ"
        PersonalDetailSection.COMMISSION -> "চলতি মাসের কমিশন"
        PersonalDetailSection.SALARY -> "মোট বেতন ও ভাতা (CBS)"
        PersonalDetailSection.QUARTERLY_BONUS -> "ত্রৈমাসিক বোনাস ও ইতিহাস"
        PersonalDetailSection.YEARLY_BONUS -> "বাৎসরিক বোনাস"
        PersonalDetailSection.MONTHLY_REPORT -> "মাসিক ও অতীত দিনের রিপোর্ট"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeSection != PersonalDetailSection.GRID) activeSection = PersonalDetailSection.GRID
                        else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeSection) {
                PersonalDetailSection.GRID -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("dashboard_grid_list")
                    ) {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashboardMetricTile(
                                    title = "প্রস্পেক্ট",
                                    value = BangladeshTime.toBengaliDigits(ownProspects.size.toString()),
                                    icon = Icons.Filled.PersonAdd,
                                    tint = FocusIndigo,
                                    onClick = { activeSection = PersonalDetailSection.PROSPECTS },
                                    modifier = Modifier.weight(1f)
                                )
                                DashboardMetricTile(
                                    title = "নতুন প্রস্পেক্ট",
                                    value = BangladeshTime.toBengaliDigits(newProspectsCycle.size.toString()),
                                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                                    tint = FocusCyan,
                                    onClick = { activeSection = PersonalDetailSection.NEW_PROSPECTS },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashboardMetricTile(
                                    title = "কাস্টমার",
                                    value = BangladeshTime.toBengaliDigits(customers.size.toString()),
                                    icon = Icons.Filled.VerifiedUser,
                                    tint = FocusPurple,
                                    onClick = { activeSection = PersonalDetailSection.CUSTOMERS },
                                    modifier = Modifier.weight(1f)
                                )
                                DashboardMetricTile(
                                    title = "কনভার্শন রেট",
                                    value = "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", conversionRate))}%",
                                    icon = Icons.Filled.Percent,
                                    tint = FocusOrange,
                                    onClick = { activeSection = PersonalDetailSection.CONVERSION },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashboardMetricTile(
                                    title = "ফলোআপ",
                                    value = BangladeshTime.toBengaliDigits(followUpToday.size.toString()),
                                    icon = Icons.Filled.CheckCircle,
                                    tint = FocusIndigo,
                                    onClick = { activeSection = PersonalDetailSection.FOLLOWUP },
                                    modifier = Modifier.weight(1f)
                                )
                                DashboardMetricTile(
                                    title = "কল",
                                    value = BangladeshTime.toBengaliDigits(todayCallLogs.size.toString()),
                                    icon = Icons.AutoMirrored.Filled.PhoneCallback,
                                    tint = FocusOrange,
                                    onClick = { activeSection = PersonalDetailSection.CALLS },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashboardMetricTile(
                                    title = "কমিশন",
                                    value = BangladeshTime.formatBdCurrency(cycleCommission),
                                    icon = Icons.Filled.MonetizationOn,
                                    tint = FocusIncomeGreen,
                                    onClick = { activeSection = PersonalDetailSection.COMMISSION },
                                    modifier = Modifier.weight(1f)
                                )
                                DashboardMetricTile(
                                    title = "মোট বেতন",
                                    value = BangladeshTime.formatBdCurrency(cycleCbs.second),
                                    icon = Icons.Filled.Payments,
                                    tint = FocusIncomeGreen,
                                    onClick = { activeSection = PersonalDetailSection.SALARY },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DashboardMetricTile(
                                    title = "ত্রৈমাসিক বোনাস",
                                    value = BangladeshTime.formatBdCurrency(currentQuarterlyBonus),
                                    icon = Icons.Filled.CardGiftcard,
                                    tint = FocusPurple,
                                    onClick = { activeSection = PersonalDetailSection.QUARTERLY_BONUS },
                                    modifier = Modifier.weight(1f)
                                )
                                DashboardMetricTile(
                                    title = "বাৎসরিক বোনাস",
                                    value = BangladeshTime.formatBdCurrency(yearlyBonus),
                                    icon = Icons.Filled.AccountBalanceWallet,
                                    tint = FocusIndigo,
                                    onClick = { activeSection = PersonalDetailSection.YEARLY_BONUS },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            val currentGlilMonths = remember(currentUser, ownProspects, ownActivityLogs, ownAttendanceHistory, resolvedSettings, todayDate) {
                                val start = MonthlyReportCalculator.resolveAppStartDate(
                                    currentUser = currentUser,
                                    ownProspects = ownProspects,
                                    ownActivityLogs = ownActivityLogs,
                                    ownAttendance = ownAttendanceHistory,
                                    todayDate = todayDate
                                )
                                MonthlyReportCalculator.buildAvailableGlilMonths(
                                    appStartDate = start,
                                    cycleEndDay = resolvedSettings.cycleEndDay.toInt(),
                                    todayDate = todayDate,
                                    currentCycleStartDateBdt = resolvedSettings.currentCycleStartDateBdt,
                                    currentCycleEndDateBdt = resolvedSettings.currentCycleEndDateBdt,
                                    cycleHistory = resolvedSettings.parsedCycleHistory()
                                )
                            }
                            DashboardMetricTile(
                                title = "মাসিক রিপোর্ট (GLIL ক্যালেন্ডার ও অতীত দিন)",
                                value = currentGlilMonths.firstOrNull()?.labelBn ?: "বিস্তারিত দেখুন",
                                icon = Icons.Filled.DateRange,
                                tint = FocusCyan,
                                onClick = { activeSection = PersonalDetailSection.MONTHLY_REPORT },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_tile_monthly_report")
                            )
                        }
                    }
                }

                PersonalDetailSection.PROSPECTS,
                PersonalDetailSection.NEW_PROSPECTS,
                PersonalDetailSection.CUSTOMERS,
                PersonalDetailSection.FOLLOWUP -> {
                    val itemsToShow = when (activeSection) {
                        PersonalDetailSection.NEW_PROSPECTS -> newProspectsCycle
                        PersonalDetailSection.CUSTOMERS -> customers
                        PersonalDetailSection.FOLLOWUP -> followUpToday
                        else -> ownProspects
                    }
                    if (itemsToShow.isEmpty()) {
                        BoxEmptyMessage("কোনো প্রস্পেক্ট পাওয়া যায়নি")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(itemsToShow, key = { it.id }) { p ->
                                UnifiedProspectCard(
                                    prospect = p,
                                    isFollowUpCompletedToday = FollowUpLogic.evaluate(p, todayDate).isCompletedToday,
                                    onCardClick = { onProspectClick(p) },
                                    onCallRequested = onCallRequested
                                )
                            }
                        }
                    }
                }

                PersonalDetailSection.CONVERSION -> {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BreakdownCard(
                            title = "কনভার্শন বিশ্লেষণ",
                            rows = listOf(
                                "মোট প্রস্পেক্ট" to BangladeshTime.toBengaliDigits(ownProspects.size.toString()),
                                "মোট কাস্টমার" to BangladeshTime.toBengaliDigits(customers.size.toString()),
                                "কনভার্টেড টিম মেম্বার" to BangladeshTime.toBengaliDigits(ownProspects.count { it.status == "TEAM_MEMBER" }.toString()),
                                "কনভার্শন রেট" to "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", conversionRate))}%"
                            )
                        )
                    }
                }

                PersonalDetailSection.CALLS -> {
                    if (todayCallLogs.isEmpty()) {
                        BoxEmptyMessage("আজকে এখনো কোনো কল লগ নেই")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(todayCallLogs, key = { it.id }) { log ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                        Text(log.note.ifBlank { "কল সম্পন্ন" }, fontWeight = FontWeight.Medium)
                                        Text(BangladeshTime.formatDisplayDate(log.dateBdt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                PersonalDetailSection.COMMISSION -> {
                    if (convertedCycleProspects.isEmpty()) {
                        BoxEmptyMessage("চলতি মাসে এখনো কোনো কমিশন অর্জিত হয়নি")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(convertedCycleProspects, key = { it.id }) { p ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.namePrimary, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${FocusViewModel.statusLabelBn(p.status)} • প্রিমিয়াম: ${BangladeshTime.formatBdCurrency(p.policyPremium)} • মেয়াদ: ${BangladeshTime.toBengaliDigits(p.policyTermYears.toString())} বছর",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = BangladeshTime.formatBdCurrency(p.commissionEarned),
                                            color = FocusIncomeGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PersonalDetailSection.SALARY -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        BreakdownCard(
                            title = "চলতি মাসের বেতন ও CBS হিসাব (${designation.code})",
                            rows = cycleCbs.first.map { (k, v) -> k to BangladeshTime.formatBdCurrency(v) }
                        )
                    }
                }

                PersonalDetailSection.QUARTERLY_BONUS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            BreakdownCard(
                                title = "চলতি ত্রৈমাসিক: ${BangladeshTime.quarterLabelBn(qStart)}",
                                rows = listOf(
                                    "১ম বছরের প্রিমিয়াম" to BangladeshTime.formatBdCurrency(currentQuarterPremium),
                                    "অর্জিত ত্রৈমাসিক বোনাস" to BangladeshTime.formatBdCurrency(currentQuarterlyBonus)
                                )
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("পূর্ববর্তী ত্রৈমাসিক ইতিহাস (জয়েনিং থেকে)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(quarterHistory) { (label, prem, bonus) ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(label, fontWeight = FontWeight.SemiBold)
                                        Text("প্রিমিয়াম: ${BangladeshTime.formatBdCurrency(prem)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(BangladeshTime.formatBdCurrency(bonus), color = FocusPurple, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                PersonalDetailSection.YEARLY_BONUS -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        BreakdownCard(
                            title = "বাৎসরিক বোনাস ও রিওয়ার্ড (${BangladeshTime.toBengaliDigits(todayDate.year.toString())})",
                            rows = listOf(
                                "বাৎসরিক ১ম বছর প্রিমিয়াম (FYCP)" to BangladeshTime.formatBdCurrency(yearlyPremium),
                                "মোট পলিসি সংখ্যা (১২+ প্রয়োজন)" to "${BangladeshTime.toBengaliDigits(yearlyConverted.size.toString())} টি",
                                "বাৎসরিক অর্জিত কমিশন" to BangladeshTime.formatBdCurrency(yearlyCommission),
                                "বাৎসরিক রিওয়ার্ড" to yearlyRewardLabel,
                                "১ম বছর ইনসেনটিভ বোনাস" to BangladeshTime.formatBdCurrency(yearlyBonus)
                            )
                        )
                    }
                }

                PersonalDetailSection.MONTHLY_REPORT -> {
                    MonthlyReportSection(
                        currentUser = currentUser,
                        ownProspects = ownProspects,
                        ownActivityLogs = ownActivityLogs,
                        ownAttendanceHistory = ownAttendanceHistory,
                        appSettings = resolvedSettings,
                        designation = designation,
                        todayDate = todayDate
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyReportSection(
    currentUser: UserProfile?,
    ownProspects: List<Prospect>,
    ownActivityLogs: List<ActivityLog>,
    ownAttendanceHistory: List<AttendanceRecord>,
    appSettings: AppSettings,
    designation: Designation,
    todayDate: LocalDate
) {
    val cycleEndDay = appSettings.cycleEndDay.toInt().coerceIn(1, 28)
    val appStartDate = remember(currentUser, ownProspects, ownActivityLogs, ownAttendanceHistory, todayDate) {
        MonthlyReportCalculator.resolveAppStartDate(
            currentUser = currentUser,
            ownProspects = ownProspects,
            ownActivityLogs = ownActivityLogs,
            ownAttendance = ownAttendanceHistory,
            todayDate = todayDate
        )
    }
    val availableMonths = remember(appStartDate, appSettings, todayDate) {
        MonthlyReportCalculator.buildAvailableGlilMonths(
            appStartDate = appStartDate,
            cycleEndDay = cycleEndDay,
            todayDate = todayDate,
            currentCycleStartDateBdt = appSettings.currentCycleStartDateBdt,
            currentCycleEndDateBdt = appSettings.currentCycleEndDateBdt,
            cycleHistory = appSettings.parsedCycleHistory()
        )
    }

    var reportMode by remember { mutableIntStateOf(0) } // 0 = মাসিক রিপোর্ট, 1 = অতীত দিনের রিপোর্ট
    var selectedMonthKey by remember(availableMonths) {
        mutableStateOf(availableMonths.firstOrNull()?.monthKey.orEmpty())
    }
    val selectedMonth = availableMonths.firstOrNull { it.monthKey == selectedMonthKey }
        ?: availableMonths.firstOrNull()

    val selectablePastDays = remember(selectedMonth, appStartDate, todayDate) {
        if (selectedMonth == null) emptyList()
        else MonthlyReportCalculator.buildSelectablePastDays(selectedMonth, appStartDate, todayDate)
    }
    var selectedPastDate by remember(selectablePastDays) {
        mutableStateOf(selectablePastDays.firstOrNull())
    }

    val currentMetrics = remember(
        reportMode,
        selectedMonth,
        selectedPastDate,
        ownProspects,
        ownActivityLogs,
        designation,
        todayDate
    ) {
        when {
            reportMode == 0 && selectedMonth != null -> MonthlyReportCalculator.computeMetricsForRange(
                fromDate = selectedMonth.cycleStart,
                toDate = selectedMonth.cycleEnd,
                ownProspects = ownProspects,
                ownActivityLogs = ownActivityLogs,
                designation = designation,
                todayDate = todayDate,
                includePeriodBonuses = true,
                bonusAnchorDate = minOf(selectedMonth.cycleEnd, todayDate)
            )
            reportMode == 1 && selectedPastDate != null -> MonthlyReportCalculator.computeMetricsForRange(
                fromDate = selectedPastDate!!,
                toDate = selectedPastDate!!,
                ownProspects = ownProspects,
                ownActivityLogs = ownActivityLogs,
                designation = designation,
                todayDate = todayDate,
                includePeriodBonuses = true,
                bonusAnchorDate = selectedPastDate!!
            )
            else -> null
        }
    }

    val comparison = remember(
        reportMode,
        selectedMonth,
        selectedPastDate,
        availableMonths,
        appStartDate,
        currentMetrics,
        ownProspects,
        ownActivityLogs,
        designation,
        todayDate,
        cycleEndDay
    ) {
        if (currentMetrics == null) return@remember null
        if (reportMode == 0 && selectedMonth != null) {
            val prevCycle = MonthlyReportCalculator.previousGlilCycle(
                cycle = selectedMonth,
                cycleEndDay = cycleEndDay,
                cycleHistory = appSettings.parsedCycleHistory(),
                currentCycleStartDateBdt = appSettings.currentCycleStartDateBdt,
                currentCycleEndDateBdt = appSettings.currentCycleEndDateBdt
            )
            val prevAvailable = availableMonths.firstOrNull { it.monthKey == prevCycle.monthKey }
            val prevMetrics = prevAvailable?.let {
                MonthlyReportCalculator.computeMetricsForRange(
                    fromDate = it.cycleStart,
                    toDate = it.cycleEnd,
                    ownProspects = ownProspects,
                    ownActivityLogs = ownActivityLogs,
                    designation = designation,
                    todayDate = todayDate,
                    includePeriodBonuses = false
                )
            }
            MonthlyReportCalculator.comparePeriods(
                current = currentMetrics,
                previous = prevMetrics,
                previousLabelBn = "আগের মাসের"
            )
        } else if (reportMode == 1 && selectedPastDate != null) {
            val prevDay = selectedPastDate!!.minusDays(1L)
            val prevMetrics = if (!prevDay.isBefore(appStartDate)) {
                MonthlyReportCalculator.computeMetricsForRange(
                    fromDate = prevDay,
                    toDate = prevDay,
                    ownProspects = ownProspects,
                    ownActivityLogs = ownActivityLogs,
                    designation = designation,
                    todayDate = todayDate,
                    includePeriodBonuses = false
                )
            } else {
                null
            }
            MonthlyReportCalculator.comparePeriods(
                current = currentMetrics,
                previous = prevMetrics,
                previousLabelBn = "আগের দিনের"
            )
        } else {
            null
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("monthly_report_container")
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "গার্ডিয়ান লাইফ ক্যালেন্ডার অনুযায়ী রিপোর্ট",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "অ্যাপ ব্যবহার শুরু: ${BangladeshTime.formatDisplayDate(BangladeshTime.formatDateIso(appStartDate))} • শুধুমাত্র শুরুর তারিখ থেকে বর্তমান ও অতীতের তথ্য প্রদর্শিত হচ্ছে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = reportMode == 0,
                            onClick = { reportMode = 0 },
                            label = { Text("মাসিক রিপোর্ট") },
                            modifier = Modifier.weight(1f).testTag("monthly_report_mode_month")
                        )
                        FilterChip(
                            selected = reportMode == 1,
                            onClick = { reportMode = 1 },
                            label = { Text("অতীত দিনের রিপোর্ট") },
                            modifier = Modifier.weight(1f).testTag("monthly_report_mode_day")
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "গার্ডিয়ান লাইফ মাস নির্বাচন করুন",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("monthly_report_month_selector")
                ) {
                    items(availableMonths, key = { it.monthKey }) { cycle ->
                        FilterChip(
                            selected = cycle.monthKey == selectedMonth?.monthKey,
                            onClick = { selectedMonthKey = cycle.monthKey },
                            label = { Text(cycle.labelBn) },
                            modifier = Modifier.testTag("monthly_chip_${cycle.monthKey}")
                        )
                    }
                }
            }
        }

        if (reportMode == 1) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "অতীত দিন নির্বাচন করুন (ভবিষ্যৎ ও আজকের দিন প্রযোজ্য নয়)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (selectablePastDays.isEmpty()) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Text(
                                text = "এই মাসে এখনো কোনো সম্পন্ন হওয়া অতীত দিন নেই।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(14.dp)
                            )
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("monthly_report_day_selector")
                        ) {
                            items(selectablePastDays, key = { BangladeshTime.formatDateIso(it) }) { day ->
                                val iso = BangladeshTime.formatDateIso(day)
                                FilterChip(
                                    selected = selectedPastDate == day,
                                    onClick = { selectedPastDate = day },
                                    label = { Text(BangladeshTime.formatDisplayDate(iso)) },
                                    modifier = Modifier.testTag("past_day_chip_$iso")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (currentMetrics != null && comparison != null && (reportMode == 0 || selectedPastDate != null)) {
            item {
                val periodHeader = if (reportMode == 0 && selectedMonth != null) {
                    selectedMonth.labelBn
                } else {
                    BangladeshTime.formatDisplayDate(BangladeshTime.formatDateIso(selectedPastDate!!))
                }
                Text(
                    text = "রিপোর্টের সারাংশ: $periodHeader",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = FocusIndigo
                )
            }

            item {
                MonthlyMetricComparisonCard(
                    title = "প্রস্পেক্ট",
                    value = BangladeshTime.toBengaliDigits(currentMetrics.prospects.toString()),
                    comparison = comparison.prospects,
                    accentColor = FocusIndigo,
                    cardTag = "monthly_metric_prospects"
                )
            }
            item {
                MonthlyMetricComparisonCard(
                    title = "কাস্টমার",
                    value = BangladeshTime.toBengaliDigits(currentMetrics.customers.toString()),
                    comparison = comparison.customers,
                    accentColor = FocusPurple,
                    cardTag = "monthly_metric_customers"
                )
            }
            item {
                MonthlyMetricComparisonCard(
                    title = "ফলোআপ",
                    value = BangladeshTime.toBengaliDigits(currentMetrics.followUps.toString()),
                    comparison = comparison.followUps,
                    accentColor = FocusCyan,
                    cardTag = "monthly_metric_followups"
                )
            }
            item {
                MonthlyMetricComparisonCard(
                    title = "কল",
                    value = BangladeshTime.toBengaliDigits(currentMetrics.calls.toString()),
                    comparison = comparison.calls,
                    accentColor = FocusOrange,
                    cardTag = "monthly_metric_calls"
                )
            }
            item {
                MonthlyMetricComparisonCard(
                    title = "কনভার্শন রেট",
                    value = "${BangladeshTime.toBengaliDigits(String.format(java.util.Locale.US, "%.1f", currentMetrics.conversionRatePct))}%",
                    comparison = comparison.conversionRate,
                    accentColor = FocusOrange,
                    cardTag = "monthly_metric_conversion"
                )
            }
            item {
                MonthlyMetricComparisonCard(
                    title = "কমিশন",
                    value = BangladeshTime.formatBdCurrency(currentMetrics.commission),
                    comparison = comparison.commission,
                    accentColor = FocusIncomeGreen,
                    cardTag = "monthly_metric_commission"
                )
            }

            if (currentMetrics.quarterlyBonus > 0.0) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().testTag("monthly_metric_quarterly_bonus")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ত্রৈমাসিক বোনাস", fontWeight = FontWeight.Bold)
                            Text(
                                text = BangladeshTime.formatBdCurrency(currentMetrics.quarterlyBonus),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FocusPurple
                            )
                        }
                    }
                }
            }

            if (currentMetrics.yearlyBonus > 0.0) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().testTag("monthly_metric_yearly_bonus")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("বাৎসরিক বোনাস", fontWeight = FontWeight.Bold)
                            Text(
                                text = BangladeshTime.formatBdCurrency(currentMetrics.yearlyBonus),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FocusIndigo
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyMetricComparisonCard(
    title: String,
    value: String,
    comparison: MetricComparisonBadge,
    accentColor: Color,
    cardTag: String
) {
    val badgeBg = when {
        comparison.isPositive -> FocusIncomeGreen.copy(alpha = 0.14f)
        comparison.isNegative -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        comparison.isPositive -> FocusIncomeGreen
        comparison.isNegative -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag(cardTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = comparison.textBn,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@Composable
private fun BreakdownCard(title: String, rows: List<Pair<String, String>>) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            HorizontalDivider()
            rows.forEachIndexed { idx, (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (idx == rows.lastIndex) FocusIncomeGreen else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
