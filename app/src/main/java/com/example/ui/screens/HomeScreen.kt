package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.Prospect
import com.example.domain.followup.FollowUpLogic
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.example.ui.components.UnifiedProspectCard

@Composable
fun HomeScreen(
    prospects: List<Prospect>,
    searchQuery: String,
    onProspectClick: (Prospect) -> Unit,
    onCallRequested: (Prospect) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val todayDate = BangladeshTime.todayDate()

    val filteredProspects = remember(prospects, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            prospects
        } else {
            prospects.filter { p ->
                p.namePrimary.contains(q, ignoreCase = true) ||
                    p.nameSecondary.contains(q, ignoreCase = true) ||
                    BdPhoneUtils.matchesSearch(p.phones.ifEmpty { p.normalizedPhones }, q)
            }
        }
    }

    val followUpPairs = remember(filteredProspects, todayDate) {
        filteredProspects.mapNotNull { p ->
            val eval = FollowUpLogic.evaluate(p, todayDate)
            if (eval.isDueToday) p to eval.isCompletedToday else null
        }.sortedBy { it.second } // Pending follow-ups first, completed today below until midnight
    }

    val allSorted = remember(filteredProspects) {
        filteredProspects.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("home_tab_followup"),
                text = {
                    Text(
                        text = "ফলোআপ (${BangladeshTime.toBengaliDigits(followUpPairs.size.toString())})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("home_tab_all"),
                text = {
                    Text(
                        text = "সকল প্রস্পেক্ট (${BangladeshTime.toBengaliDigits(allSorted.size.toString())})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }

        if (selectedTab == 0) {
            if (followUpPairs.isEmpty()) {
                HomeEmptyState(
                    icon = Icons.Outlined.EventAvailable,
                    title = "আজকের কোনো ফলোআপ বাকি নেই",
                    subtitle = "নিচের 'যুক্ত করুন' বাটনে নতুন প্রস্পেক্ট যোগ করুন অথবা ফলোআপ তারিখ আজকের দিনে সেট করুন।"
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(followUpPairs, key = { it.first.id }) { (prospect, completedToday) ->
                        UnifiedProspectCard(
                            prospect = prospect,
                            isFollowUpCompletedToday = completedToday,
                            onCardClick = { onProspectClick(prospect) },
                            onCallRequested = onCallRequested
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        } else {
            if (allSorted.isEmpty()) {
                HomeEmptyState(
                    icon = Icons.Outlined.PeopleOutline,
                    title = "কোনো প্রস্পেক্ট পাওয়া যায়নি",
                    subtitle = "নিচের 'যুক্ত করুন' বাটনে ক্লিক করে প্রথম প্রস্পেক্ট যুক্ত করুন।"
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(allSorted, key = { it.id }) { prospect ->
                        UnifiedProspectCard(
                            prospect = prospect,
                            isFollowUpCompletedToday = false,
                            onCardClick = { onProspectClick(prospect) },
                            onCallRequested = onCallRequested
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun HomeEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            modifier = Modifier.height(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
