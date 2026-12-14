package com.example.domain.widget

import com.example.domain.challenge.ChallengeEngine
import com.example.domain.time.BangladeshTime
import java.time.ZonedDateTime
import kotlin.math.roundToInt

enum class WidgetThemeMode {
    SIGNED_OUT,
    INACTIVE,
    NORMAL,
    MISSED_CHECKIN_ORANGE,
    EVENING_SHORTFALL_RED
}

data class FocusWidgetSnapshot(
    val uid: String = "",
    val userName: String = "",
    val ancestorUids: List<String> = emptyList(),
    val isActiveUser: Boolean = false,
    val cycleEndDay: Int = 15,
    val snapshotDateIso: String = "",
    val hasRunningChallenge: Boolean = false,
    val challengeDayNumber: Int = 0,
    val challengeDurationDays: Int = 90,
    val challengeOverallPct: Double = 0.0,
    val todayProspectsDone: Int = 0,
    val todayProspectsTarget: Int = 10,
    val todayPlanShowsDone: Int = 0,
    val todayPlanShowsTarget: Int = 0,
    val todayProposalsDone: Int = 0,
    val todayProposalsTarget: Int = 0,
    val isCurrentlyCheckedIn: Boolean = false,
    val hasCheckedInToday: Boolean = false,
    val normalCheckInMinuteBdt: Int = 540
)

data class FocusWidgetAppearance(
    val themeMode: WidgetThemeMode,
    val backgroundColorInt: Int,
    val primaryTextColorInt: Int,
    val secondaryTextColorInt: Int,
    val buttonBgColorInt: Int,
    val buttonTextColorInt: Int,
    val redIntensityFraction: Float,
    val headlineText: String,
    val statusHintText: String,
    val todayWorkText: String,
    val progressPercentInt: Int,
    val checkButtonText: String,
    val targetRouteOnTap: String,
    val transparentHeadlineColorInt: Int = 0xFFFFFFFF.toInt(),
    val transparentAccentColorInt: Int = 0xFF90CAF9.toInt()
)

object FocusWidgetEvaluator {

    const val EVENING_RED_START_MINUTE_BDT = 18 * 60 // 6:00 PM Bangladesh Time

    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_ORANGE_BG = 0xFFFB8C00.toInt()

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun alphaCh(c: Int): Int = (c ushr 24) and 0xFF
    private fun redCh(c: Int): Int = (c ushr 16) and 0xFF
    private fun greenCh(c: Int): Int = (c ushr 8) and 0xFF
    private fun blueCh(c: Int): Int = c and 0xFF

    private fun lerpColor(startColor: Int, endColor: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val a = alphaCh(startColor) + ((alphaCh(endColor) - alphaCh(startColor)) * t).roundToInt()
        val r = redCh(startColor) + ((redCh(endColor) - redCh(startColor)) * t).roundToInt()
        val g = greenCh(startColor) + ((greenCh(endColor) - greenCh(startColor)) * t).roundToInt()
        val b = blueCh(startColor) + ((blueCh(endColor) - blueCh(startColor)) * t).roundToInt()
        return argb(a, r, g, b)
    }

    /**
     * Computes progressive evening red based strictly on how much of today's prospect
     * target remains unfulfilled: small deficit = soft red, large deficit = deep crimson red.
     */
    fun computeEveningShortfallRed(shortfallFraction: Float): Int {
        val f = shortfallFraction.coerceIn(0f, 1f)
        val softRed = 0xFFFFCDD2.toInt()
        val mediumRed = 0xFFE53935.toInt()
        val deepRed = 0xFFA50000.toInt()
        return if (f <= 0.5f) {
            lerpColor(softRed, mediumRed, f * 2f)
        } else {
            lerpColor(mediumRed, deepRed, (f - 0.5f) * 2f)
        }
    }

    fun evaluateAppearance(
        snapshot: FocusWidgetSnapshot,
        nowBdt: ZonedDateTime = ZonedDateTime.now(BangladeshTime.BD_ZONE)
    ): FocusWidgetAppearance {
        val todayIso = BangladeshTime.formatDateIso(nowBdt.toLocalDate())
        if (snapshot.uid.isBlank()) {
            return FocusWidgetAppearance(
                themeMode = WidgetThemeMode.SIGNED_OUT,
                backgroundColorInt = 0xFFF8FAFF.toInt(),
                primaryTextColorInt = 0xFF1A237E.toInt(),
                secondaryTextColorInt = 0xFF546E7A.toInt(),
                buttonBgColorInt = 0xFF3949AB.toInt(),
                buttonTextColorInt = COLOR_WHITE,
                redIntensityFraction = 0f,
                headlineText = "FOCUS",
                statusHintText = "সাইন ইন করে কাজ শুরু করুন",
                todayWorkText = "অ্যাপ খুলতে ট্যাপ করুন",
                progressPercentInt = 0,
                checkButtonText = "খুলুন",
                targetRouteOnTap = "home",
                transparentHeadlineColorInt = COLOR_WHITE,
                transparentAccentColorInt = 0xFF90CAF9.toInt()
            )
        }

        if (!snapshot.isActiveUser) {
            return FocusWidgetAppearance(
                themeMode = WidgetThemeMode.INACTIVE,
                backgroundColorInt = 0xFFF8FAFF.toInt(),
                primaryTextColorInt = 0xFF1A237E.toInt(),
                secondaryTextColorInt = 0xFF546E7A.toInt(),
                buttonBgColorInt = 0xFF5C6BC0.toInt(),
                buttonTextColorInt = COLOR_WHITE,
                redIntensityFraction = 0f,
                headlineText = "FOCUS • ${snapshot.userName.ifBlank { "প্রোফাইল" }}",
                statusHintText = "লিডার কোড দিয়ে অ্যাকাউন্ট সক্রিয় করুন",
                todayWorkText = "প্রোফাইল খুলতে ট্যাপ করুন",
                progressPercentInt = 0,
                checkButtonText = "প্রোফাইল",
                targetRouteOnTap = "profile",
                transparentHeadlineColorInt = COLOR_WHITE,
                transparentAccentColorInt = 0xFFFFCA28.toInt()
            )
        }

        val isSameDay = snapshot.snapshotDateIso == todayIso
        val effectiveCheckedInNow = isSameDay && snapshot.isCurrentlyCheckedIn
        val effectiveCheckedInToday = isSameDay && (snapshot.hasCheckedInToday || snapshot.isCurrentlyCheckedIn)
        val effectiveProspectDone = if (isSameDay) snapshot.todayProspectsDone.coerceAtLeast(0) else 0
        val effectivePlanDone = if (isSameDay) snapshot.todayPlanShowsDone.coerceAtLeast(0) else 0
        val effectiveProposalDone = if (isSameDay) snapshot.todayProposalsDone.coerceAtLeast(0) else 0

        val prospectTarget = snapshot.todayProspectsTarget.coerceAtLeast(1)
        val prospectRemaining = (prospectTarget - effectiveProspectDone).coerceAtLeast(0)
        val shortfallFraction = (prospectRemaining.toFloat() / prospectTarget.toFloat()).coerceIn(0f, 1f)

        val nowMinuteBdt = nowBdt.hour * 60 + nowBdt.minute
        val isAfterSixPmBdt = nowMinuteBdt >= EVENING_RED_START_MINUTE_BDT
        val missedNormalCheckIn = !effectiveCheckedInToday &&
            !effectiveCheckedInNow &&
            nowMinuteBdt > snapshot.normalCheckInMinuteBdt.coerceIn(0, 1439)

        val themeMode = when {
            isAfterSixPmBdt && prospectRemaining > 0 -> WidgetThemeMode.EVENING_SHORTFALL_RED
            missedNormalCheckIn -> WidgetThemeMode.MISSED_CHECKIN_ORANGE
            else -> WidgetThemeMode.NORMAL
        }

        val bgColor: Int
        val primaryText: Int
        val secondaryText: Int
        val btnBg: Int
        val btnText: Int
        val appliedRedFraction: Float

        when (themeMode) {
            WidgetThemeMode.MISSED_CHECKIN_ORANGE -> {
                bgColor = COLOR_ORANGE_BG
                primaryText = COLOR_WHITE
                secondaryText = 0xFFFFF3E0.toInt()
                btnBg = COLOR_WHITE
                btnText = 0xFFE65100.toInt()
                appliedRedFraction = 0f
            }
            WidgetThemeMode.EVENING_SHORTFALL_RED -> {
                bgColor = computeEveningShortfallRed(shortfallFraction)
                val darkRedBg = shortfallFraction >= 0.38f
                primaryText = if (darkRedBg) COLOR_WHITE else 0xFF5C0000.toInt()
                secondaryText = if (darkRedBg) 0xFFFFEBEE.toInt() else 0xFF7F0000.toInt()
                btnBg = if (darkRedBg) COLOR_WHITE else 0xFFC62828.toInt()
                btnText = if (darkRedBg) 0xFFB71C1C.toInt() else COLOR_WHITE
                appliedRedFraction = shortfallFraction
            }
            else -> {
                val targetMet = prospectRemaining == 0
                bgColor = if (targetMet) 0xFFE8F5E9.toInt() else COLOR_WHITE
                primaryText = if (targetMet) 0xFF1B5E20.toInt() else 0xFF1A237E.toInt()
                secondaryText = if (targetMet) 0xFF2E7D32.toInt() else 0xFF455A64.toInt()
                btnBg = if (effectiveCheckedInNow) 0xFF2E7D32.toInt() else 0xFF3949AB.toInt()
                btnText = COLOR_WHITE
                appliedRedFraction = 0f
            }
        }

        val pDoneBn = BangladeshTime.toBengaliDigits(effectiveProspectDone.toString())
        val pTargetBn = BangladeshTime.toBengaliDigits(prospectTarget.toString())
        val remBn = BangladeshTime.toBengaliDigits(prospectRemaining.toString())

        val headlineText = if (snapshot.hasRunningChallenge) {
            val pctInt = snapshot.challengeOverallPct.roundToInt().coerceIn(0, 100)
            val dayLabel = if (snapshot.challengeDayNumber > 0) {
                ChallengeEngine.formatDayOrdinalBn(snapshot.challengeDayNumber)
            } else {
                BangladeshTime.toBengaliDigits("1")
            }
            val pctBn = BangladeshTime.toBengaliDigits(pctInt.toString())
            "চ্যালেঞ্জ $dayLabel দিন • অগ্রগতি $pctBn%"
        } else {
            val todayPct = ((effectiveProspectDone.toFloat() / prospectTarget.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
            "আজকের টার্গেট • ${BangladeshTime.toBengaliDigits(todayPct.toString())}%"
        }

        val todayWorkParts = buildList {
            add("প্রস্পেক্ট: $pDoneBn/$pTargetBn")
            if (snapshot.todayPlanShowsTarget > 0 || effectivePlanDone > 0) {
                add(
                    "প্ল্যান: ${BangladeshTime.toBengaliDigits(effectivePlanDone.toString())}/" +
                        BangladeshTime.toBengaliDigits(snapshot.todayPlanShowsTarget.coerceAtLeast(1).toString())
                )
            }
            if (snapshot.todayProposalsTarget > 0 || effectiveProposalDone > 0) {
                add(
                    "প্রপোজাল: ${BangladeshTime.toBengaliDigits(effectiveProposalDone.toString())}/" +
                        BangladeshTime.toBengaliDigits(snapshot.todayProposalsTarget.coerceAtLeast(1).toString())
                )
            }
        }.joinToString(" • ")

        val statusHintText = when (themeMode) {
            WidgetThemeMode.EVENING_SHORTFALL_RED ->
                "আজকের প্রস্পেক্ট টার্গেট বাকি $remBn টি"
            WidgetThemeMode.MISSED_CHECKIN_ORANGE ->
                "স্বাভাবিক চেক-ইন সময় পেরিয়ে গেছে"
            else -> if (prospectRemaining == 0) {
                "আজকের প্রস্পেক্ট টার্গেট সম্পন্ন"
            } else if (snapshot.hasRunningChallenge) {
                "চ্যালেঞ্জ চলমান • আজ বাকি $remBn টি"
            } else {
                "আজ বাকি $remBn টি প্রস্পেক্ট"
            }
        }

        val progressPercentInt = if (snapshot.hasRunningChallenge) {
            snapshot.challengeOverallPct.roundToInt().coerceIn(0, 100)
        } else {
            ((effectiveProspectDone.toFloat() / prospectTarget.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        }

        val transparentAccentColor = when (themeMode) {
            WidgetThemeMode.MISSED_CHECKIN_ORANGE -> 0xFFFFB74D.toInt()
            WidgetThemeMode.EVENING_SHORTFALL_RED -> lerpColor(0xFFFF8A80.toInt(), 0xFFFF1744.toInt(), appliedRedFraction)
            else -> if (prospectRemaining == 0) 0xFF69F0AE.toInt() else 0xFFE3F2FD.toInt()
        }

        return FocusWidgetAppearance(
            themeMode = themeMode,
            backgroundColorInt = bgColor,
            primaryTextColorInt = primaryText,
            secondaryTextColorInt = secondaryText,
            buttonBgColorInt = btnBg,
            buttonTextColorInt = btnText,
            redIntensityFraction = appliedRedFraction,
            headlineText = headlineText,
            statusHintText = statusHintText,
            todayWorkText = "আজকের কাজ — $todayWorkParts",
            progressPercentInt = progressPercentInt,
            checkButtonText = if (effectiveCheckedInNow) "চেক আউট" else "চেক ইন",
            targetRouteOnTap = if (snapshot.hasRunningChallenge) "challenge" else "home",
            transparentHeadlineColorInt = COLOR_WHITE,
            transparentAccentColorInt = transparentAccentColor
        )
    }
}
