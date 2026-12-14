package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.NotificationItem
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusWarningAmber

/**
 * Exact Header Layout per specification:
 * [App Icon] -> [Commission Counter] -> [Search Icon] -> [Notification Icon + Anchored Menu] -> [Menu Icon]
 */
@Composable
fun FocusCommandHeader(
    monthlyCommission: Double,
    unreadNotificationCount: Int,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isOnline: Boolean = true,
    pendingSyncCount: Int = 0,
    notifications: List<NotificationItem> = emptyList(),
    isNotificationMenuExpanded: Boolean = false,
    onDismissNotificationMenu: () -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onDeleteAllNotifications: () -> Unit = {},
    onDeleteNotification: (NotificationItem) -> Unit = {},
    onNotificationItemClick: (NotificationItem) -> Unit = {},
    onQuickJoinMeetingNotification: ((NotificationItem) -> Unit)? = null,
    onSearchToggle: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onLogoClick: () -> Unit,
    onCommissionClick: () -> Unit,
    onNotificationClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. App Icon
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onLogoClick)
                        .testTag("header_app_icon")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.focus_logo),
                        contentDescription = "FOCUS হোম",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.padding(4.dp)
                    )
                }

                // 2. Middle Area: Commission Counter OR Expanded Search Bar
                AnimatedContent(
                    targetState = isSearchExpanded,
                    modifier = Modifier.weight(1f),
                    label = "HeaderSearchSwap"
                ) { expanded ->
                    if (expanded) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("header_search_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = FocusIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "নাম বা নাম্বার দিয়ে খুঁজুন",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FocusBasicTextField(
                                        value = searchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(FocusIndigo),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                            .testTag("header_search_input")
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "সার্চ মুছুন",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FocusIncomeGreen.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onCommissionClick)
                                .testTag("header_commission_counter")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = "চলতি মাসের কমিশন",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FocusIncomeGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = BangladeshTime.formatBdCurrency(monthlyCommission),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIncomeGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 3. Search Icon
                IconButton(
                    onClick = {
                        if (isSearchExpanded) {
                            onSearchQueryChange("")
                            onSearchToggle(false)
                        } else {
                            onSearchToggle(true)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("header_search_button")
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Outlined.Close else Icons.Default.Search,
                        contentDescription = "সার্চ",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 4. Notification Icon with anchored hanging DropdownMenu
                Box(contentAlignment = Alignment.TopEnd) {
                    IconButton(
                        onClick = onNotificationClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_notification_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge {
                                        Text(
                                            text = BangladeshTime.toBengaliDigits(
                                                unreadNotificationCount.coerceAtMost(99).toString()
                                            )
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (unreadNotificationCount > 0 || isNotificationMenuExpanded) {
                                    Icons.Filled.Notifications
                                } else {
                                    Icons.Outlined.Notifications
                                },
                                contentDescription = "নোটিফিকেশন",
                                tint = if (isNotificationMenuExpanded) FocusIndigo else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = isNotificationMenuExpanded,
                        onDismissRequest = onDismissNotificationMenu,
                        offset = DpOffset(x = (-6).dp, y = 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        shadowElevation = 10.dp,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .width(310.dp)
                            .testTag("notif_anchor_menu")
                    ) {
                        NotificationAnchoredMenuContent(
                            notifications = notifications,
                            onMarkAllRead = onMarkAllNotificationsRead,
                            onDeleteAll = onDeleteAllNotifications,
                            onDeleteNotification = onDeleteNotification,
                            onNotificationClick = { item ->
                                onDismissNotificationMenu()
                                onNotificationItemClick(item)
                            },
                            onQuickJoinMeeting = onQuickJoinMeetingNotification?.let { handler ->
                                { item ->
                                    onDismissNotificationMenu()
                                    handler(item)
                                }
                            },
                            onClose = onDismissNotificationMenu
                        )
                    }
                }

                // 5. Menu Icon (opens Right-side Drawer)
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("header_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "মেনু",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            AnimatedVisibility(visible = !isOnline) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FocusWarningAmber.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("offline_status_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = "অফলাইন মোড",
                        tint = FocusWarningAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    val bannerText = if (pendingSyncCount > 0) {
                        "অফলাইন মোড • ${BangladeshTime.toBengaliDigits(pendingSyncCount.toString())}টি তথ্য অপেক্ষমাণ, নেট পেলে সিঙ্ক হবে"
                    } else {
                        "অফলাইন মোড • তথ্য ফোনে সংরক্ষিত হচ্ছে, নেট পেলে সিঙ্ক হবে"
                    }
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = FocusWarningAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationAnchoredMenuContent(
    notifications: List<NotificationItem>,
    onMarkAllRead: () -> Unit,
    onDeleteAll: () -> Unit,
    onDeleteNotification: (NotificationItem) -> Unit,
    onNotificationClick: (NotificationItem) -> Unit,
    onQuickJoinMeeting: ((NotificationItem) -> Unit)? = null,
    onClose: () -> Unit
) {
    val unreadCount = notifications.count { !it.isRead }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = FocusIndigo,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "নোটিফিকেশন",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (unreadCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = FocusIndigo.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = BangladeshTime.toBengaliDigits(unreadCount.toString()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "বন্ধ করুন",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onMarkAllRead,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("notif_mark_all_read")
            ) {
                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("সব পড়া হয়েছে", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            OutlinedButton(
                onClick = onDeleteAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .testTag("notif_delete_all")
            ) {
                Icon(
                    Icons.Filled.DeleteSweep,
                    contentDescription = null,
                    tint = FocusDangerRed,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("সব ডিলিট", style = MaterialTheme.typography.labelSmall, color = FocusDangerRed, maxLines = 1)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        if (notifications.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsNone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "কোনো নোটিফিকেশন নেই।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                notifications.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (item.isRead) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        } else {
                            FocusIndigo.copy(alpha = 0.1f)
                        },
                        border = if (!item.isRead) {
                            BorderStroke(0.5.dp, FocusIndigo.copy(alpha = 0.35f))
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNotificationClick(item) }
                            .testTag("notif_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!item.isRead) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(FocusIndigo)
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.body.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.targetRoute == "meeting" && item.targetId.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = FocusIncomeGreen.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                onQuickJoinMeeting?.invoke(item) ?: onNotificationClick(item)
                                            }
                                            .testTag("notif_join_meeting_${item.targetId}")
                                    ) {
                                        Text(
                                            text = "জয়েন করুন",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusIncomeGreen,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onDeleteNotification(item) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("notif_delete_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "নোটিফিকেশন ডিলিট",
                                    tint = FocusDangerRed.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
