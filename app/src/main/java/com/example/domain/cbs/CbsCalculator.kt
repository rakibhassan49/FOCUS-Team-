package com.example.domain.cbs

enum class Designation(val code: String, val labelBn: String) {
    FA("FA", "ফিন্যান্সিয়াল অ্যাসোসিয়েট (FA)"),
    UM("UM", "ইউনিট ম্যানেজার (UM)"),
    BM("BM", "ব্রাঞ্চ ম্যানেজার (BM)"),
    AM("AM", "এরিয়া ম্যানেজার (AM)");

    companion object {
        fun fromCode(code: String): Designation =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: FA
    }
}

/**
 * Policy payment term brackets per Guardian Life CBS (GLIL Ref: RB/CBS/FA/Apr-25(Revised)).
 */
enum class PolicyTermBracket(val labelBn: String, val representativeYears: Int) {
    TERM_3_6("৩-৬", 5),
    TERM_7_9("৭-৯", 8),
    TERM_10_11("১০-১১", 10),
    TERM_12_14("১২-১৪", 12), // Default
    TERM_15_19("১৫-১৯", 15),
    TERM_20_PLUS("২০+", 20);

    companion object {
        fun fromYears(years: Int): PolicyTermBracket = when {
            years <= 6 -> TERM_3_6
            years in 7..9 -> TERM_7_9
            years in 10..11 -> TERM_10_11
            years in 12..14 -> TERM_12_14
            years in 15..19 -> TERM_15_19
            else -> TERM_20_PLUS
        }
    }
}

/**
 * Individual Life Single Premium policy term brackets per GLIL CBS Apr-25.
 */
enum class SinglePremiumTermBracket(val labelBn: String, val rate: Double) {
    SP_1_3("১-৩ বছর", 0.02),
    SP_4_6("৪-৬ বছর", 0.03),
    SP_7_9("৭-৯ বছর", 0.04),
    SP_10_PLUS("১০+ বছর", 0.045)
}

enum class CommissionYear(val labelBn: String) {
    YEAR_1("১ম বছর"),
    YEAR_2("২য় বছর"),
    YEAR_3_PLUS("৩য় বছর+")
}

enum class NewJoinerQuarter(val labelBn: String, val minProductiveMonthsFor6L: Int) {
    FULL_YEAR("পূর্ণ বছর / সাধারণ", 5),
    Q3_JOINER("Q3-তে নতুন জয়েন (৩ মাস)", 3),
    Q4_JOINER("Q4-তে নতুন জয়েন (২ মাস)", 2)
}

data class CbsCalculationResult(
    val commission: Double,
    val tax: Double,                    // TDS / Tax deducted at source
    val netCommission: Double,          // commission - tax
    val businessAllowance: Double,      // Monthly Business Support Allowance
    val mobileBill: Double,             // Monthly Mobile Allowance (500 for FYCP >= 30,000 & BC >= 1)
    val quarterlyBonus: Double,         // Quarterly Bonus (shown separately, NOT added to monthly totalIncome)
    val totalIncome: Double,            // netCommission + businessAllowance + mobileBill
    val fycp: Double = 0.0,             // 10% Single Premium + 100% Regular 1st Year Premium
    val persistencyBonus: Double = 0.0, // 2nd Year Persistency Bonus
    val firstYearIncentiveBonus: Double = 0.0, // 1st Year Incentive Bonus
    val yearlyRewardLabelBn: String = "যোগ্য নয়",
    val groupInsuranceCoverage: Double = 0.0,
    val hospitalInsuranceCoverage: Double = 0.0
)

/**
 * Official Guardian Life Insurance Limited (Bangladesh)
 * Compensation and Benefit Schedule (CBS) for FAs
 * Reference: GLIL Ref: RB/CBS/FA/Apr-25(Revised), effective April 2025.
 */
object CbsCalculator {

    const val DEFAULT_TAX_RATE = 0.15
    const val PRODUCTIVE_MONTH_MIN_NCP = 5_000.0
    const val MIN_COLLECTION_RATIO_DEFERRED = 85.0
    const val MIN_COLLECTION_RATIO_2ND_YEAR = 70.0
    const val MIN_INFORCED_POLICIES_INCENTIVE = 12
    const val GROUP_COVERAGE_AMOUNT = 200_000.0
    const val HOSPITAL_COVERAGE_AMOUNT = 50_000.0

    /**
     * Regular premium Basic Commission rate per policy payment term & policy year.
     * Term / Guardian Shield policies have 1st-year commission capped at 25%.
     */
    fun commissionRate(
        term: PolicyTermBracket,
        year: CommissionYear,
        isTermOrShieldPolicy: Boolean = false
    ): Double {
        return when (year) {
            CommissionYear.YEAR_1 -> {
                val base = when (term) {
                    PolicyTermBracket.TERM_3_6 -> 0.05
                    PolicyTermBracket.TERM_7_9 -> 0.10
                    PolicyTermBracket.TERM_10_11 -> 0.22
                    PolicyTermBracket.TERM_12_14 -> 0.25
                    PolicyTermBracket.TERM_15_19 -> 0.32
                    PolicyTermBracket.TERM_20_PLUS -> 0.35
                }
                if (isTermOrShieldPolicy) base.coerceAtMost(0.25) else base
            }
            CommissionYear.YEAR_2 -> when (term) {
                PolicyTermBracket.TERM_3_6 -> 0.05
                PolicyTermBracket.TERM_7_9,
                PolicyTermBracket.TERM_10_11,
                PolicyTermBracket.TERM_12_14,
                PolicyTermBracket.TERM_15_19,
                PolicyTermBracket.TERM_20_PLUS -> 0.10
            }
            CommissionYear.YEAR_3_PLUS -> when (term) {
                PolicyTermBracket.TERM_3_6 -> 0.02
                PolicyTermBracket.TERM_7_9,
                PolicyTermBracket.TERM_10_11,
                PolicyTermBracket.TERM_12_14,
                PolicyTermBracket.TERM_15_19,
                PolicyTermBracket.TERM_20_PLUS -> 0.05
            }
        }
    }

    fun singlePremiumCommissionRate(term: SinglePremiumTermBracket): Double = term.rate

    /**
     * Rule 9(d): FYCP = 10% of single premium + 100% of regular 1st-year premium (excluding extra premium).
     */
    fun calculateFycp(regularFirstYearPremium: Double, singlePremium: Double = 0.0): Double {
        return regularFirstYearPremium.coerceAtLeast(0.0) + (singlePremium.coerceAtLeast(0.0) * 0.10)
    }

    /**
     * Section 2: Monthly Business Support Allowance (GLIL Ref: RB/CBS/FA/Apr-25(Revised)).
     * Both Minimum FYCP and Minimum New Business Count (BC) must be satisfied (Rule 9h).
     * Rule 9(g): Self FA (higher designation code) is NOT eligible.
     */
    fun calculateBusinessAllowance(
        fycp: Double,
        newBusinessCount: Int = if (fycp > 0.0) 1 else 0,
        designation: Designation = Designation.FA,
        allowHigherDesignationOverride: Boolean = false
    ): Double {
        if (!allowHigherDesignationOverride && designation != Designation.FA) return 0.0
        if (fycp <= 0.0 || newBusinessCount < 1) return 0.0
        return when {
            fycp >= 250_000.0 && newBusinessCount >= 3 -> 20_000.0
            fycp >= 150_000.0 && newBusinessCount >= 2 -> 12_000.0
            fycp >= 80_000.0 && newBusinessCount >= 2 -> 6_000.0
            fycp >= 40_000.0 && newBusinessCount >= 1 -> 3_000.0
            fycp >= 20_000.0 && newBusinessCount >= 1 -> 1_500.0
            else -> 0.0
        }
    }

    /**
     * Section 3: Monthly Mobile Allowance — Min FYCP 30,000 & BC >= 1 -> 500 BDT.
     * Rule 9(g): Self FA (higher designation code) is NOT eligible.
     */
    fun calculateMobileBill(
        fycp: Double,
        newBusinessCount: Int = if (fycp > 0.0) 1 else 0,
        designation: Designation = Designation.FA,
        allowHigherDesignationOverride: Boolean = false
    ): Double {
        if (!allowHigherDesignationOverride && designation != Designation.FA) return 0.0
        return if (fycp >= 30_000.0 && newBusinessCount >= 1) 500.0 else 0.0
    }

    /**
     * Section 4: Quarterly Bonus.
     * Conditions: Min FYCP + Min NCP + Min Productive Months (month with NCP >= 5,000).
     * Rule 9(g): Self FA (higher designation code) is NOT eligible.
     */
    fun calculateQuarterlyBonus(
        fycp: Double,
        ncp: Double = fycp,
        productiveMonths: Int = if (fycp >= PRODUCTIVE_MONTH_MIN_NCP) 2 else 0,
        designation: Designation = Designation.FA,
        allowHigherDesignationOverride: Boolean = false
    ): Double {
        if (!allowHigherDesignationOverride && designation != Designation.FA) return 0.0
        return when {
            fycp >= 450_000.0 && ncp >= 200_000.0 && productiveMonths >= 2 -> 15_000.0
            fycp >= 300_000.0 && ncp >= 150_000.0 && productiveMonths >= 2 -> 10_000.0
            fycp >= 125_000.0 && ncp >= 100_000.0 && productiveMonths >= 1 -> 5_000.0
            else -> 0.0
        }
    }

    /**
     * Section 5: Yearly Reward (GLIL Apr-25).
     */
    fun evaluateYearlyRewardBn(
        yearlyFycp: Double,
        productiveMonths: Int,
        deferredCollectionRatioPct: Double = 100.0,
        secondYearCollectionRatioPct: Double = 100.0,
        joinerQuarter: NewJoinerQuarter = NewJoinerQuarter.FULL_YEAR,
        designation: Designation = Designation.FA,
        allowHigherDesignationOverride: Boolean = false
    ): String {
        if (!allowHigherDesignationOverride && designation != Designation.FA) {
            return "Self FA (উচ্চতর পদবী) প্রযোজ্য নয়"
        }
        val isNewJoiner = joinerQuarter != NewJoinerQuarter.FULL_YEAR
        val collectionOk = deferredCollectionRatioPct >= MIN_COLLECTION_RATIO_DEFERRED &&
            (isNewJoiner || secondYearCollectionRatioPct >= MIN_COLLECTION_RATIO_2ND_YEAR)
        if (!collectionOk) {
            return "কালেকশন অনুপাত শর্ত পূরণ হয়নি (ডেফার্ড ৮৫% / ২য় বছর ৭০%)"
        }
        return when {
            yearlyFycp >= 2_000_000.0 && productiveMonths >= 8 ->
                "বার্ষিক সেলস কনফারেন্স + ল্যাপটপ / ভ্যাকেশন ভাতা"
            yearlyFycp >= 1_000_000.0 && productiveMonths >= 5 ->
                "বার্ষিক সেলস কনফারেন্স"
            yearlyFycp >= 600_000.0 && isNewJoiner && productiveMonths >= joinerQuarter.minProductiveMonthsFor6L ->
                "বার্ষিক সেলস কনফারেন্স (${joinerQuarter.labelBn})"
            else -> "যোগ্য নয়"
        }
    }

    /**
     * Section 6: 2nd Year Persistency Bonus (payable at end of business year, valid FA license required).
     */
    fun calculateSecondYearPersistencyBonus(
        secondYearRenewalCommission: Double,
        persistencyRatioPct: Double,
        hasValidFaLicense: Boolean = true
    ): Double {
        if (!hasValidFaLicense || secondYearRenewalCommission <= 0.0) return 0.0
        val bonusRate = when {
            persistencyRatioPct >= 90.0 -> 0.15
            persistencyRatioPct >= 80.0 -> 0.125
            persistencyRatioPct >= 70.0 -> 0.10
            else -> 0.0
        }
        return secondYearRenewalCommission * bonusRate
    }

    /**
     * Section 7: 1st Year Incentive Bonus (payable at end of business year).
     * Requires minimum 12 inforced new policies during the business year (observation period 2 months).
     */
    fun calculateFirstYearIncentiveBonus(
        earnedFirstYearBasicCommission: Double,
        inforcedNewPolicies: Int
    ): Double {
        if (inforcedNewPolicies < MIN_INFORCED_POLICIES_INCENTIVE || earnedFirstYearBasicCommission <= 0.0) {
            return 0.0
        }
        val rate = when {
            earnedFirstYearBasicCommission >= 100_000.0 -> 0.30
            earnedFirstYearBasicCommission >= 50_000.0 -> 0.20
            earnedFirstYearBasicCommission >= 20_000.0 -> 0.10
            else -> 0.0
        }
        return earnedFirstYearBasicCommission * rate
    }

    /**
     * Section 8: Half-yearly Group & Health Insurance Coverage (Jan-Jun / Jul-Dec, for self).
     */
    fun isEligibleForGroupAndHealthCoverage(
        halfYearNewPolicies: Int,
        halfYearFycp: Double,
        halfYearProductiveMonths: Int
    ): Boolean {
        return halfYearNewPolicies >= 6 &&
            halfYearFycp >= 250_000.0 &&
            halfYearProductiveMonths >= 3
    }

    /**
     * Full CBS calculation supporting regular multi-year premiums, single premium, term/shield cap,
     * business count (BC), NCP, productive months, persistency & 1st-year incentive bonuses.
     */
    fun calculate(
        year1Premium: Double,
        year2Premium: Double = 0.0,
        year3PlusPremium: Double = 0.0,
        singlePremium: Double = 0.0,
        term: PolicyTermBracket = PolicyTermBracket.TERM_12_14,
        singlePremiumTerm: SinglePremiumTermBracket = SinglePremiumTermBracket.SP_10_PLUS,
        isTermOrShieldPolicy: Boolean = false,
        newBusinessCount: Int = if (year1Premium > 0.0 || singlePremium > 0.0) 1 else 0,
        ncpAmount: Double = calculateFycp(year1Premium, singlePremium),
        productiveMonths: Int = if (ncpAmount >= PRODUCTIVE_MONTH_MIN_NCP) 2 else 0,
        persistencyRatioPct: Double = 0.0,
        inforcedPoliciesCount: Int = newBusinessCount,
        deferredCollectionRatioPct: Double = 100.0,
        secondYearCollectionRatioPct: Double = 100.0,
        joinerQuarter: NewJoinerQuarter = NewJoinerQuarter.FULL_YEAR,
        designation: Designation = Designation.FA,
        allowHigherDesignationOverride: Boolean = false,
        taxRate: Double = DEFAULT_TAX_RATE
    ): CbsCalculationResult {
        val y1 = year1Premium.coerceAtLeast(0.0)
        val y2 = year2Premium.coerceAtLeast(0.0)
        val y3 = year3PlusPremium.coerceAtLeast(0.0)
        val sp = singlePremium.coerceAtLeast(0.0)

        val y1Comm = y1 * commissionRate(term, CommissionYear.YEAR_1, isTermOrShieldPolicy)
        val spComm = sp * singlePremiumCommissionRate(singlePremiumTerm)
        val totalY1BasicComm = y1Comm + spComm
        val y2Comm = y2 * commissionRate(term, CommissionYear.YEAR_2, isTermOrShieldPolicy)
        val y3Comm = y3 * commissionRate(term, CommissionYear.YEAR_3_PLUS, isTermOrShieldPolicy)

        val grossCommission = totalY1BasicComm + y2Comm + y3Comm
        val tax = grossCommission * taxRate.coerceIn(0.0, 1.0)
        val netCommission = grossCommission - tax

        val fycp = calculateFycp(y1, sp)
        val allowance = calculateBusinessAllowance(
            fycp = fycp,
            newBusinessCount = newBusinessCount,
            designation = designation,
            allowHigherDesignationOverride = allowHigherDesignationOverride
        )
        val mobileBill = calculateMobileBill(
            fycp = fycp,
            newBusinessCount = newBusinessCount,
            designation = designation,
            allowHigherDesignationOverride = allowHigherDesignationOverride
        )
        val quarterlyBonus = calculateQuarterlyBonus(
            fycp = fycp,
            ncp = ncpAmount,
            productiveMonths = productiveMonths,
            designation = designation,
            allowHigherDesignationOverride = allowHigherDesignationOverride
        )
        val persistencyBonus = calculateSecondYearPersistencyBonus(
            secondYearRenewalCommission = y2Comm,
            persistencyRatioPct = persistencyRatioPct
        )
        val incentiveBonus = calculateFirstYearIncentiveBonus(
            earnedFirstYearBasicCommission = totalY1BasicComm,
            inforcedNewPolicies = inforcedPoliciesCount
        )
        val rewardLabel = evaluateYearlyRewardBn(
            yearlyFycp = fycp,
            productiveMonths = productiveMonths,
            deferredCollectionRatioPct = deferredCollectionRatioPct,
            secondYearCollectionRatioPct = secondYearCollectionRatioPct,
            joinerQuarter = joinerQuarter,
            designation = designation,
            allowHigherDesignationOverride = allowHigherDesignationOverride
        )
        val healthEligible = isEligibleForGroupAndHealthCoverage(
            halfYearNewPolicies = newBusinessCount,
            halfYearFycp = fycp,
            halfYearProductiveMonths = productiveMonths
        )

        val totalIncome = netCommission + allowance + mobileBill

        return CbsCalculationResult(
            commission = grossCommission,
            tax = tax,
            netCommission = netCommission,
            businessAllowance = allowance,
            mobileBill = mobileBill,
            quarterlyBonus = quarterlyBonus,
            totalIncome = totalIncome,
            fycp = fycp,
            persistencyBonus = persistencyBonus,
            firstYearIncentiveBonus = incentiveBonus,
            yearlyRewardLabelBn = rewardLabel,
            groupInsuranceCoverage = if (healthEligible) GROUP_COVERAGE_AMOUNT else 0.0,
            hospitalInsuranceCoverage = if (healthEligible) HOSPITAL_COVERAGE_AMOUNT else 0.0
        )
    }

    /**
     * Convenience helper when converting a Prospect from Lead -> Customer / Team Member (1st-year policy).
     */
    fun calculateProspectConversionCommission(
        premium: Double,
        policyTermYears: Int,
        designation: Designation = Designation.FA,
        isTermOrShieldPolicy: Boolean = false
    ): Double {
        val term = PolicyTermBracket.fromYears(policyTermYears)
        return premium.coerceAtLeast(0.0) * commissionRate(term, CommissionYear.YEAR_1, isTermOrShieldPolicy)
    }
}
