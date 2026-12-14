package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.CommissionYear
import com.example.domain.cbs.Designation
import com.example.domain.cbs.PolicyTermBracket
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(
    userDesignation: Designation,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var premiumInput by remember { mutableStateOf("") }
    var policyCountInput by remember { mutableStateOf("") }
    var selectedYear by remember { mutableStateOf(CommissionYear.YEAR_1) }
    var selectedTerm by remember { mutableStateOf(PolicyTermBracket.TERM_12_14) }

    fun parseAmount(formatted: String): Double =
        BangladeshTime.toEnglishDigits(formatted).filter { it.isDigit() }.toDoubleOrNull() ?: 0.0

    val parsedPolicyCountDigits = remember(policyCountInput) {
        BangladeshTime.toEnglishDigits(policyCountInput).filter { it.isDigit() }
    }
    val effectivePolicyCount = remember(parsedPolicyCountDigits, premiumInput) {
        val prem = parseAmount(premiumInput)
        when {
            parsedPolicyCountDigits.isNotEmpty() ->
                parsedPolicyCountDigits.toIntOrNull()?.coerceIn(0, 999) ?: 0
            prem > 0.0 -> 1
            else -> 0
        }
    }

    val result = remember(premiumInput, effectivePolicyCount, selectedYear, selectedTerm, userDesignation) {
        val prem = parseAmount(premiumInput)
        val y1 = if (selectedYear == CommissionYear.YEAR_1) prem else 0.0
        val y2 = if (selectedYear == CommissionYear.YEAR_2) prem else 0.0
        val y3 = if (selectedYear == CommissionYear.YEAR_3_PLUS) prem else 0.0

        CbsCalculator.calculate(
            year1Premium = y1,
            year2Premium = y2,
            year3PlusPremium = y3,
            term = selectedTerm,
            newBusinessCount = if (selectedYear == CommissionYear.YEAR_1) effectivePolicyCount else 0,
            inforcedPoliciesCount = if (selectedYear == CommissionYear.YEAR_1) effectivePolicyCount else 0,
            designation = userDesignation,
            allowHigherDesignationOverride = true
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("কমিশন ক্যালকুলেটর") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Modern Split Input Bar: 85% Premium Input + 15% Policy Count Input
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(
                        listOf(
                            FocusIndigo.copy(alpha = 0.45f),
                            FocusIncomeGreen.copy(alpha = 0.35f)
                        )
                    )
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_split_input_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FocusOutlinedTextField(
                        value = premiumInput,
                        onValueChange = { raw -> premiumInput = BangladeshTime.formatBdInputDigits(raw) },
                        label = {
                            Text(
                                text = "প্রিমিয়ামের পরিমাণ (৳)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = { Text("০") },
                        textStyle = LocalTextStyle.current.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("calc_premium_input")
                    )

                    CompactPolicyCountField(
                        value = policyCountInput,
                        onValueChange = { raw ->
                            val clean = BangladeshTime.toEnglishDigits(raw)
                                .filter { it.isDigit() }
                                .take(3)
                            policyCountInput = if (clean.isEmpty()) "" else BangladeshTime.toBengaliDigits(clean)
                        },
                        modifier = Modifier.weight(0.15f)
                    )
                }
            }

            // 2. Automatic Live CBS Result Card (immediately below split inputs)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactResultRow(
                        label = "মোট কমিশন",
                        value = BangladeshTime.formatBdCurrency(result.commission),
                        valueColor = FocusIndigo
                    )
                    CompactResultRow(
                        label = "১৫% ভ্যাট / ট্যাক্স কর্তন",
                        value = "- ${BangladeshTime.formatBdCurrency(result.tax)}",
                        valueColor = FocusDangerRed
                    )
                    CompactResultRow(
                        label = "কমিশন (১৫% ভ্যাট বাদে)",
                        value = BangladeshTime.formatBdCurrency(result.netCommission),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        valueTag = "calc_net_commission"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    CompactResultRow(
                        label = "মাসিক বিজনেস ভাতা (${BangladeshTime.toBengaliDigits(effectivePolicyCount.toString())} পলিসি)",
                        value = BangladeshTime.formatBdCurrency(result.businessAllowance),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        valueTag = "calc_business_allowance"
                    )
                    CompactResultRow(
                        label = "মোবাইল বিল",
                        value = BangladeshTime.formatBdCurrency(result.mobileBill),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        valueTag = "calc_mobile_bill"
                    )

                    if (result.quarterlyBonus > 0.0) {
                        CompactResultRow(
                            label = "ত্রৈমাসিক বোনাস",
                            value = BangladeshTime.formatBdCurrency(result.quarterlyBonus),
                            valueColor = FocusOrange,
                            valueTag = "calc_quarterly_bonus"
                        )
                    }

                    if (result.firstYearIncentiveBonus > 0.0) {
                        CompactResultRow(
                            label = "বার্ষিক ইনসেনটিভ বোনাস",
                            value = BangladeshTime.formatBdCurrency(result.firstYearIncentiveBonus),
                            valueColor = FocusIndigo,
                            valueTag = "calc_incentive_bonus"
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusIncomeGreen.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "মোট প্রাপ্য (মাসিক)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen
                            )
                            Text(
                                text = BangladeshTime.formatBdCurrency(result.totalIncome),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen,
                                modifier = Modifier.testTag("calc_total_income")
                            )
                        }
                    }
                }
            }

            // 3. Commission Year (Row 1 of 3) & Policy Term (Rows 2-3 of 3) — Compact 3x3 Uniform Button Grid
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "কমিশনের বছর",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CommissionYear.entries.forEach { yr ->
                        CalculatorGridOptionButton(
                            label = yr.labelBn,
                            selected = selectedYear == yr,
                            onClick = { selectedYear = yr },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calc_year_${yr.name}")
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "পলিসির মেয়াদ (বছর)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                PolicyTermBracket.entries.chunked(3).forEach { rowBrackets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowBrackets.forEach { bracket ->
                            CalculatorGridOptionButton(
                                label = "${bracket.labelBn} বছর",
                                selected = selectedTerm == bracket,
                                onClick = { selectedTerm = bracket },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("calc_term_${bracket.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact 15% width Policy Count field styled with the exact boundary floating-label design
 * ("পলিসি") so narrow screens never clip the Bengali label inside M3's wide notch padding.
 */
@Composable
private fun CompactPolicyCountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var tfv by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    if (tfv.text != value) {
        tfv = TextFieldValue(
            text = value,
            selection = TextRange(value.length),
            composition = null
        )
    }

    val borderColor = if (isFocused) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val labelColor = if (isFocused) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier.padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = if (isFocused) 1.8.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 4.dp, vertical = 10.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "১",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = tfv,
                onValueChange = { incoming ->
                    tfv = incoming
                    if (incoming.text != value) {
                        onValueChange(incoming.text)
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(FocusIndigo),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_policy_count_input")
            )
        }

        Text(
            text = "পলিসি",
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-6).dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 3.dp)
        )
    }
}

@Composable
private fun CalculatorGridOptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = if (selected) FocusIndigo else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CompactResultRow(
    label: String,
    value: String,
    valueColor: Color,
    valueTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier
        )
    }
}
