package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceRecord
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Round Draggable Floating Check-In / Check-Out button:
 * - Circular (CircleShape) with spring click bounce + expanding ripple ring animation.
 * - 1st click triggers Check-In, shows clicked confirmation, and readies button for Check-Out.
 * - 2nd click triggers Check-Out and returns button to Check-In state.
 * - Hoists drag position above visibility check and computes bottom-right defaults synchronously
 *   inside BoxWithConstraints so returning to Home never flashes the button at the top.
 */
@Composable
fun DraggableCheckInOverlay(
    currentRoute: String,
    attendance: AttendanceRecord?,
    deferOptimisticCheckOut: Boolean = false,
    onToggleCheckIn: () -> Unit
) {
    val backendCheckedIn = attendance?.isCheckedIn == true
    var optimisticCheckedIn by remember(backendCheckedIn) { mutableStateOf(backendCheckedIn) }
    var clickPulseCounter by remember { mutableIntStateOf(0) }
    var showClickedFeedback by remember { mutableStateOf(false) }

    // Hoisted above visibility guard so position persists across route changes without resetting to (0, 0)
    var hasCustomOffset by remember { mutableStateOf(false) }
    var customOffsetX by remember { mutableFloatStateOf(0f) }
    var customOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(clickPulseCounter) {
        if (clickPulseCounter > 0) {
            showClickedFeedback = true
            delay(850L)
            showClickedFeedback = false
        }
    }

    val isCheckedIn = optimisticCheckedIn
    val shouldShow = !isCheckedIn || currentRoute == "home" || showClickedFeedback
    if (!shouldShow) return

    var nowMs by remember { mutableLongStateOf(BangladeshTime.nowEpochMs()) }
    LaunchedEffect(isCheckedIn, attendance?.activeCheckInMs) {
        if (isCheckedIn) {
            while (true) {
                nowMs = BangladeshTime.nowEpochMs()
                delay(15_000L)
            }
        }
    }

    val activeSessionMins = if (isCheckedIn && (attendance?.activeCheckInMs ?: 0L) > 0L) {
        ((nowMs - (attendance?.activeCheckInMs ?: nowMs)) / 60_000L).coerceAtLeast(0L)
    } else 0L
    val totalTodayMins = (attendance?.totalMinutes ?: 0L) + activeSessionMins

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var clickBounceActive by remember { mutableStateOf(false) }
    val pulseProgress = remember { Animatable(0f) }

    LaunchedEffect(clickPulseCounter) {
        if (clickPulseCounter > 0) {
            clickBounceActive = true
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
            )
            clickBounceActive = false
        }
    }

    val targetScale = when {
        isPressed -> 0.86f
        clickBounceActive -> 1.10f
        else -> 1f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "check_in_scale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (isCheckedIn) FocusIncomeGreen else Color(0xFFFFCDD2),
        animationSpec = tween(durationMillis = 280),
        label = "check_in_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isCheckedIn) Color.White else FocusDangerRed,
        animationSpec = tween(durationMillis = 280),
        label = "check_in_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCheckedIn) FocusIncomeGreen else Color(0xFFEF9A9A),
        animationSpec = tween(durationMillis = 280),
        label = "check_in_border"
    )

    val containerSizeDp = 84.dp

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val fabSizePx = with(density) { containerSizeDp.toPx() }
        val marginPx = with(density) { 14.dp.toPx() }

        val maxX = (maxWidthPx - fabSizePx - marginPx).coerceAtLeast(marginPx)
        val maxY = (maxHeightPx - fabSizePx - marginPx).coerceAtLeast(marginPx)

        val effectiveX = if (hasCustomOffset) customOffsetX.coerceIn(marginPx, maxX) else maxX
        val effectiveY = if (hasCustomOffset) customOffsetY.coerceIn(marginPx, maxY) else maxY

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(effectiveX.roundToInt(), effectiveY.roundToInt()) }
                .size(containerSizeDp)
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val baseX = if (hasCustomOffset) customOffsetX else maxX
                        val baseY = if (hasCustomOffset) customOffsetY else maxY
                        customOffsetX = (baseX + dragAmount.x).coerceIn(marginPx, maxX)
                        customOffsetY = (baseY + dragAmount.y).coerceIn(marginPx, maxY)
                        hasCustomOffset = true
                    }
                }
        ) {
            // Expanding click pulse ring
            if (pulseProgress.value > 0f && pulseProgress.value < 1f) {
                val ringColor = if (isCheckedIn) FocusIncomeGreen else FocusDangerRed
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseRadius = 35.dp.toPx()
                    val maxExtra = 10.dp.toPx()
                    val currentRadius = baseRadius + (maxExtra * pulseProgress.value)
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - pulseProgress.value) * 0.55f),
                        radius = currentRadius,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = bgColor,
                border = BorderStroke(2.dp, borderColor),
                modifier = Modifier
                    .size(72.dp)
                    .scale(animatedScale)
                    .shadow(8.dp, CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            if (!(isCheckedIn && deferOptimisticCheckOut)) {
                                optimisticCheckedIn = !isCheckedIn
                                clickPulseCounter += 1
                            }
                            onToggleCheckIn()
                        }
                    )
                    .testTag("draggable_checkin_fab")
            ) {
                AnimatedContent(
                    targetState = Triple(showClickedFeedback, isCheckedIn, totalTodayMins),
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.85f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(targetScale = 0.85f))
                    },
                    label = "checkin_fab_content"
                ) { (clickedFlash, checkedInState, mins) ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when {
                            clickedFlash -> {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = if (checkedInState) "চেক ইন সম্পন্ন" else "চেক আউট সম্পন্ন",
                                    tint = fgColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = if (checkedInState) "চেক ইন ✓" else "চেক আউট ✓",
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    textAlign = TextAlign.Center
                                )
                            }
                            checkedInState -> {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "চেক আউট",
                                    tint = fgColor,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "চেক আউট",
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = BangladeshTime.formatDurationBn(mins),
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = fgColor.copy(alpha = 0.92f),
                                    textAlign = TextAlign.Center
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = "চেক ইন",
                                    tint = fgColor,
                                    modifier = Modifier.size(21.dp)
                                )
                                Text(
                                    text = "চেক ইন",
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
