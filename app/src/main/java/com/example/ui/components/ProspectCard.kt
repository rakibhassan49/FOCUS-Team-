package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Prospect
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import com.example.ui.theme.FocusStatusCustomer
import com.example.ui.theme.FocusStatusLead
import com.example.ui.theme.FocusStatusTeamMember
import com.example.ui.theme.FocusWarningAmber
import com.example.ui.viewmodel.FocusViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-Compact Unified Prospect Card used consistently across Home, Team, and Dashboard lists.
 * - Top: Primary Name (+ Secondary-language Name if present), Right: Follow-up tick + Colored Occupation Badge + Status Badge
 * - Middle: Mobile number(s) & Last call timestamp cleanly stacked beside 48dp Call target
 * - Bottom (conditional): Compact highlighted bordered box for Last comment
 */
@Composable
fun UnifiedProspectCard(
    prospect: Prospect,
    isFollowUpCompletedToday: Boolean = false,
    onCardClick: () -> Unit,
    onCallRequested: (Prospect) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val swipeThreshold = 130f

    val statusColor = when (prospect.status) {
        "PLAN_SHOWN" -> FocusIndigo
        "PROPOSAL_COMPLETE" -> FocusOrange
        "CUSTOMER" -> FocusStatusCustomer
        "TEAM_MEMBER" -> FocusStatusTeamMember
        else -> FocusStatusLead
    }

    val coreOccupation = prospect.occupation.trim()
    val occupationBadgeColors = occupationBadgePalette(coreOccupation)
    val displayNumbers = prospect.phones.ifEmpty { prospect.normalizedPhones }
    val todayIso = BangladeshTime.todayIso()
    val isCalledToday = prospect.lastCallDateBdt == todayIso
    val hasLastCall = prospect.lastCallAtBdt.isNotBlank()
    val hasLastComment = prospect.lastComment.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
    ) {
        // Swipe Reveal Background (Call Action Indicator)
        if (abs(dragOffsetX) > 12f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(FocusIncomeGreen.copy(alpha = 0.16f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (dragOffsetX > 0) Arrangement.Start else Arrangement.End
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "কল করুন",
                    tint = FocusIncomeGreen,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "সরাসরি কল করুন",
                    style = MaterialTheme.typography.labelLarge,
                    color = FocusIncomeGreen
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
                .pointerInput(prospect.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(dragOffsetX) >= swipeThreshold) {
                                onCallRequested(prospect)
                            }
                            dragOffsetX = 0f
                        },
                        onDragCancel = { dragOffsetX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-220f, 220f)
                        }
                    )
                }
                .clickable(onClick = onCardClick)
                .testTag("prospect_card_${prospect.id}"),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isCalledToday) {
                    lerp(MaterialTheme.colorScheme.surface, FocusIncomeGreen, 0.10f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isCalledToday) 2.5.dp else 1.5.dp),
            border = if (isCalledToday) {
                BorderStroke(1.5.dp, FocusIncomeGreen.copy(alpha = 0.72f))
            } else {
                BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
            }
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                // Row 1: Primary Name (+ Secondary Name if present) on Left; Colored Occupation Badge + Status Pill on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = prospect.namePrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (prospect.nameSecondary.isNotBlank()) {
                            Text(
                                text = prospect.nameSecondary.trim(),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isFollowUpCompletedToday) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "আজকের ফলোআপ সম্পন্ন",
                                tint = FocusIncomeGreen,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (coreOccupation.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = occupationBadgeColors.first,
                                modifier = Modifier
                                    .widthIn(max = 98.dp)
                                    .testTag("prospect_occupation_badge_${prospect.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Work,
                                        contentDescription = "পেশা",
                                        tint = occupationBadgeColors.second,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = coreOccupation,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = occupationBadgeColors.second,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("prospect_status_badge_${prospect.id}")
                        ) {
                            Text(
                                text = FocusViewModel.statusLabelBn(prospect.status),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                // Row 2: Mobile Number(s) + Inline Last Call on Left; 48dp Call Button on Right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        displayNumbers.forEachIndexed { index, num ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (index == 0) {
                                    Icon(
                                        imageVector = Icons.Filled.Phone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(16.dp))
                                }
                                Text(
                                    text = BdPhoneUtils.formatDisplay(num, displayBengali = true),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (hasLastCall || isCalledToday) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                if (isCalledToday) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = FocusIncomeGreen.copy(alpha = 0.18f),
                                        modifier = Modifier.testTag("prospect_called_today_badge_${prospect.id}")
                                    ) {
                                        Text(
                                            text = "আজ কল করা হয়েছে",
                                            fontSize = 9.5.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusIncomeGreen,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                        )
                                    }
                                }
                                if (hasLastCall) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .testTag("prospect_last_call_${prospect.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = if (isCalledToday) FocusIncomeGreen else FocusOrange,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "সর্বশেষ কল: ${prospect.lastCallAtBdt.trim()}",
                                            fontSize = 10.5.sp,
                                            lineHeight = 14.sp,
                                            color = if (isCalledToday) FocusIncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isCalledToday) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = { onCallRequested(prospect) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("prospect_call_button_${prospect.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = FocusIncomeGreen.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "${prospect.namePrimary}-কে কল করুন",
                                    tint = FocusIncomeGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Row 3 (Conditional): Compact Highlighted Bordered Box for Last Comment
                if (hasLastComment) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = FocusWarningAmber.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, FocusWarningAmber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prospect_last_comment_box_${prospect.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Comment,
                                contentDescription = "সর্বশেষ মন্তব্য",
                                tint = FocusWarningAmber,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(12.dp)
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.Bold,
                                            color = FocusWarningAmber
                                        )
                                    ) {
                                        append("সর্বশেষ মন্তব্য: ")
                                    }
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        append(prospect.lastComment.trim())
                                    }
                                },
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun occupationBadgePalette(occupation: String): Pair<Color, Color> {
    return when (occupation) {
        "চাকরী" -> FocusIndigo to Color.White
        "ব্যাবসা" -> FocusPurple to Color.White
        "উদ্যোক্তা" -> FocusStatusLead to Color.White
        "গৃহিণী" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
}
