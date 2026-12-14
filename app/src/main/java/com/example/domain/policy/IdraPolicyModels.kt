package com.example.domain.policy

import com.example.domain.time.BangladeshTime
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

const val IDRA_PORTAL_URL = "https://e-service.idra.org.bd/customer-portal"

data class LifeInsuranceCompany(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val keywords: List<String>,
    val portalOptionValue: String? = null
) {
    val dropdownLabel: String
        get() = nameBn.ifBlank { nameEn }
}

data class PolicySearchQuery(
    val company: LifeInsuranceCompany,
    val policyNumber: String,
    val dobIso: String
)

data class PolicyDetailField(
    val label: String,
    val value: String
)

data class PolicyReceiptDetail(
    val rowIndex: Int,
    val receiptNumber: String = "",
    val date: String = "",
    val amount: String = "",
    val fields: List<PolicyDetailField> = emptyList(),
    val rawText: String = "",
    val actionHref: String = "",
    val serialNo: String = "",
    val officeName: String = "",
    val policyNumber: String = "",
    val orNumber: String = "",
    val receiptDate: String = "",
    val installmentNo: String = "",
    val holderName: String = "",
    val holderAddress: String = "",
    val riskDate: String = "",
    val planAndTerm: String = "",
    val dueDate: String = "",
    val sumAssured: String = "",
    val paymentMode: String = "",
    val premiumRate: String = "",
    val bmPrNo: String = "",
    val bmPrDate: String = "",
    val nextDueDate: String = "",
    val adjustedInstallments: String = "",
    val totalPremium: String = "",
    val lateFee: String = "",
    val otherFee: String = "",
    val grandTotal: String = "",
    val companyName: String = "",
    val companyEmail: String = "",
    val companyWeb: String = "",
    val companyLogoUrl: String = "",
    val qrPayload: String = ""
) {
    val hasDetails: Boolean
        get() = fields.isNotEmpty() ||
            rawText.isNotBlank() ||
            officeName.isNotBlank() ||
            holderName.isNotBlank() ||
            grandTotal.isNotBlank()

    val hasStructuredReceipt: Boolean
        get() = officeName.isNotBlank() ||
            orNumber.isNotBlank() ||
            grandTotal.isNotBlank() ||
            holderAddress.isNotBlank() ||
            totalPremium.isNotBlank()
}

data class PolicyPaymentTable(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val receiptDetails: List<PolicyReceiptDetail> = emptyList()
)

data class PolicySearchResult(
    val companyNameBn: String,
    val companyNameEn: String,
    val policyNumber: String,
    val dobIso: String,
    val holderName: String,
    val policyStatus: String,
    val fields: List<PolicyDetailField>,
    val paymentFields: List<PolicyDetailField> = emptyList(),
    val paymentTables: List<PolicyPaymentTable> = emptyList(),
    val rawSummary: String = "",
    val fetchedAtBdt: String = "",
    val fetchedAtEpochMs: Long = 0L,
    val sourceUrl: String = IDRA_PORTAL_URL
) {
    val hasPaymentInfo: Boolean
        get() = paymentTables.any { tbl ->
            tbl.rows.isNotEmpty() || tbl.receiptDetails.any { it.hasDetails }
        }
}

object DobInputHelper {
    private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    private fun extractDigitsPreserveScript(raw: String): String =
        raw.filter { it in '0'..'9' || it in BENGALI_DIGITS }.take(8)

    /**
     * Formats direct numeric DOB typing as dd/MM/yyyy, automatically inserting '/' after
     * 2 digits and after 4 digits while handling Backspace smoothly.
     * Example: "১৬১০১৯৯৬" -> "১৬/১০/১৯৯৬", "16101996" -> "16/10/1996".
     */
    fun formatDobTypingInput(previous: String, incoming: String): String {
        val prevDigits = extractDigitsPreserveScript(previous)
        var nextDigits = extractDigitsPreserveScript(incoming)
        val isDeleting = incoming.length < previous.length

        // When user presses Backspace on "16/" or "16/10/", drop the preceding digit cleanly
        if (isDeleting && previous.endsWith("/") && nextDigits == prevDigits && nextDigits.isNotEmpty()) {
            nextDigits = nextDigits.dropLast(1)
        }

        if (nextDigits.isEmpty()) return ""

        val sb = StringBuilder()
        nextDigits.forEachIndexed { idx, ch ->
            sb.append(ch)
            if (idx == 1) {
                if (!isDeleting || nextDigits.length > 2) sb.append('/')
            } else if (idx == 3) {
                if (!isDeleting || nextDigits.length > 4) sb.append('/')
            }
        }
        return sb.toString()
    }

    /**
     * Parses typed dd/MM/yyyy (or dd-MM-yyyy / 8 digits) in Bengali or English digits
     * into canonical non-future BDT ISO date (yyyy-MM-dd), or null if incomplete/invalid.
     */
    fun parseDobInputToIso(input: String): String? {
        val eng = BangladeshTime.toEnglishDigits(input).trim()
        val match = Regex("^(\\d{1,2})[/\\-](\\d{1,2})[/\\-](\\d{4})$").matchEntire(eng)
            ?: Regex("^(\\d{2})(\\d{2})(\\d{4})$").matchEntire(eng)
            ?: return null

        val day = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val year = match.groupValues[3].toIntOrNull() ?: return null

        if (year < 1900 || month !in 1..12 || day !in 1..31) return null
        val parsed = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        if (parsed.isAfter(BangladeshTime.todayDate())) return null
        return BangladeshTime.formatDateIso(parsed)
    }

    fun formatIsoToDobInput(iso: String, useBengaliDigits: Boolean = true): String {
        val parsed = BangladeshTime.parseIsoDate(iso) ?: return ""
        val formatted = parsed.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        return if (useBengaliDigits) BangladeshTime.toBengaliDigits(formatted) else formatted
    }
}

sealed interface IdraPortalParseOutcome {
    data class Found(val result: PolicySearchResult) : IdraPortalParseOutcome
    data class NotFound(val messageBn: String, val rawPortalMessage: String = "") : IdraPortalParseOutcome
    data class NeedsVerification(val reasonBn: String) : IdraPortalParseOutcome
    data class Error(val messageBn: String) : IdraPortalParseOutcome
}

sealed interface PolicySearchUiState {
    data object Idle : PolicySearchUiState
    data class Loading(val statusMessageBn: String) : PolicySearchUiState
    data class NeedsVerification(val reasonBn: String) : PolicySearchUiState
    data class Success(val result: PolicySearchResult) : PolicySearchUiState
    data class EmptyOrNotFound(val messageBn: String, val query: PolicySearchQuery) : PolicySearchUiState
    data class Error(val messageBn: String) : PolicySearchUiState
}

object IdraInsuranceCatalog {

    val GUARDIAN_LIFE = LifeInsuranceCompany(
        id = "guardian_life",
        nameEn = "Guardian Life Insurance Limited",
        nameBn = "গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড",
        keywords = listOf("guardian", "glil", "গার্ডিয়ান", "গার্ডিয়ান")
    )

    val DEFAULT_COMPANIES: List<LifeInsuranceCompany> = listOf(
        GUARDIAN_LIFE,
        LifeInsuranceCompany(
            id = "jiban_bima",
            nameEn = "Jiban Bima Corporation",
            nameBn = "জীবন বীমা কর্পোরেশন",
            keywords = listOf("jiban bima", "jbc", "জীবন বীমা")
        ),
        LifeInsuranceCompany(
            id = "metlife",
            nameEn = "MetLife Bangladesh (ALICO)",
            nameBn = "মেটলাইফ বাংলাদেশ",
            keywords = listOf("metlife", "american life", "alico", "মেটলাইফ")
        ),
        LifeInsuranceCompany(
            id = "national_life",
            nameEn = "National Life Insurance PLC",
            nameBn = "ন্যাশনাল লাইফ ইন্স্যুরেন্স পিএলসি",
            keywords = listOf("national life", "nli", "ন্যাশনাল লাইফ")
        ),
        LifeInsuranceCompany(
            id = "delta_life",
            nameEn = "Delta Life Insurance Company Limited",
            nameBn = "ডেল্টা লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("delta life", "dlic", "ডেল্টা লাইফ")
        ),
        LifeInsuranceCompany(
            id = "popular_life",
            nameEn = "Popular Life Insurance Company Limited",
            nameBn = "পপুলার লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("popular life", "পপুলার লাইফ")
        ),
        LifeInsuranceCompany(
            id = "pragati_life",
            nameEn = "Pragati Life Insurance Limited",
            nameBn = "প্রগতি লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("pragati life", "প্রগতি লাইফ")
        ),
        LifeInsuranceCompany(
            id = "fareast_islami",
            nameEn = "Fareast Islami Life Insurance Company Limited",
            nameBn = "ফারইস্ট ইসলামী লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("fareast", "ফারইস্ট")
        ),
        LifeInsuranceCompany(
            id = "prime_islami",
            nameEn = "Prime Islami Life Insurance Limited",
            nameBn = "প্রাইম ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("prime islami", "prime life", "প্রাইম ইসলামী")
        ),
        LifeInsuranceCompany(
            id = "sandhani_life",
            nameEn = "Sandhani Life Insurance Company Limited",
            nameBn = "সন্ধানী লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("sandhani", "সন্ধানী")
        ),
        LifeInsuranceCompany(
            id = "shanta_life",
            nameEn = "Shanta Life Insurance PLC",
            nameBn = "শান্তা লাইফ ইন্স্যুরেন্স পিএলসি",
            keywords = listOf("shanta", "শান্তা")
        ),
        LifeInsuranceCompany(
            id = "rupali_life",
            nameEn = "Rupali Life Insurance Company Limited",
            nameBn = "রূপালী লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("rupali life", "রূপালী লাইফ")
        ),
        LifeInsuranceCompany(
            id = "sonali_life",
            nameEn = "Sonali Life Insurance Company Limited",
            nameBn = "সোনালী লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("sonali life", "সোনালী লাইফ")
        ),
        LifeInsuranceCompany(
            id = "meghna_life",
            nameEn = "Meghna Life Insurance PLC",
            nameBn = "মেঘনা লাইফ ইন্স্যুরেন্স পিএলসি",
            keywords = listOf("meghna life", "meghnalife", "মেঘনা লাইফ")
        ),
        LifeInsuranceCompany(
            id = "akij_takaful",
            nameEn = "Akij Takaful Life Insurance PLC",
            nameBn = "আকিজ তাকাফুল লাইফ ইন্স্যুরেন্স পিএলসি",
            keywords = listOf("akij", "takaful", "আকিজ")
        ),
        LifeInsuranceCompany(
            id = "alpha_islami",
            nameEn = "Alpha Islami Life Insurance Limited",
            nameBn = "আলফা ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("alpha islami", "alpha life", "আলফা")
        ),
        LifeInsuranceCompany(
            id = "astha_life",
            nameEn = "Astha Life Insurance Company Limited",
            nameBn = "আস্থা লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("astha", "আস্থা")
        ),
        LifeInsuranceCompany(
            id = "baira_life",
            nameEn = "BAIRA Life Insurance Company Limited",
            nameBn = "বায়রা লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("baira", "বায়রা", "বায়রা")
        ),
        LifeInsuranceCompany(
            id = "bengal_islami",
            nameEn = "Bengal Islami Life Insurance Limited",
            nameBn = "বেঙ্গল ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("bengal islami", "বেঙ্গল")
        ),
        LifeInsuranceCompany(
            id = "best_life",
            nameEn = "Best Life Insurance Limited",
            nameBn = "বেস্ট লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("best life", "বেস্ট লাইফ")
        ),
        LifeInsuranceCompany(
            id = "bondhon_life",
            nameEn = "Bondhon Life Insurance Company Limited",
            nameBn = "বন্ধন লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("bondhon", "বন্ধন")
        ),
        LifeInsuranceCompany(
            id = "chartered_life",
            nameEn = "Chartered Life Insurance PLC",
            nameBn = "চার্টার্ড লাইফ ইন্স্যুরেন্স পিএলসি",
            keywords = listOf("chartered", "চার্টার্ড")
        ),
        LifeInsuranceCompany(
            id = "diamond_life",
            nameEn = "Diamond Life Insurance Company Limited",
            nameBn = "ডায়মন্ড লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("diamond life", "ডায়মন্ড", "ডায়মন্ড")
        ),
        LifeInsuranceCompany(
            id = "golden_life",
            nameEn = "Golden Life Insurance Limited",
            nameBn = "গোল্ডেন লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("golden life", "গোল্ডেন")
        ),
        LifeInsuranceCompany(
            id = "homeland_life",
            nameEn = "Homeland Life Insurance Company Limited",
            nameBn = "হোমল্যান্ড লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("homeland", "হোমল্যান্ড")
        ),
        LifeInsuranceCompany(
            id = "jamuna_life",
            nameEn = "Jamuna Life Insurance Company Limited",
            nameBn = "যমুনা লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("jamuna life", "যমুনা লাইফ")
        ),
        LifeInsuranceCompany(
            id = "lic_bangladesh",
            nameEn = "LIC Bangladesh Limited",
            nameBn = "এলআইসি বাংলাদেশ লিমিটেড",
            keywords = listOf("lic", "life insurance corporation", "এলআইসি")
        ),
        LifeInsuranceCompany(
            id = "mercantile_islami",
            nameEn = "Mercantile Islami Life Insurance Limited",
            nameBn = "মার্কেন্টাইল ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("mercantile", "মার্কেন্টাইল")
        ),
        LifeInsuranceCompany(
            id = "nrb_islami",
            nameEn = "NRB Islami Life Insurance Company Limited",
            nameBn = "এনআরবি ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("nrb", "এনআরবি")
        ),
        LifeInsuranceCompany(
            id = "padma_islami",
            nameEn = "Padma Islami Life Insurance Limited",
            nameBn = "পদ্মা ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("padma islami", "padma life", "পদ্মা")
        ),
        LifeInsuranceCompany(
            id = "progressive_life",
            nameEn = "Progressive Life Insurance Company Limited",
            nameBn = "প্রগ্রেসিভ লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("progressive", "প্রগ্রেসিভ")
        ),
        LifeInsuranceCompany(
            id = "protective_islami",
            nameEn = "Protective Islami Life Insurance Company Limited",
            nameBn = "প্রটেক্টিভ ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("protective", "প্রটেক্টিভ")
        ),
        LifeInsuranceCompany(
            id = "sunflower_life",
            nameEn = "Sunflower Life Insurance Company Limited",
            nameBn = "সানফ্লাওয়ার লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("sunflower", "সানফ্লাওয়ার")
        ),
        LifeInsuranceCompany(
            id = "sunlife",
            nameEn = "Sunlife Insurance Company Limited",
            nameBn = "সানলাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("sunlife", "সানলাইফ")
        ),
        LifeInsuranceCompany(
            id = "swadesh_life",
            nameEn = "Swadesh Life Insurance Company Limited",
            nameBn = "স্বদেশ লাইফ ইন্স্যুরেন্স কোম্পানি লিমিটেড",
            keywords = listOf("swadesh", "স্বদেশ")
        ),
        LifeInsuranceCompany(
            id = "trust_islami",
            nameEn = "Trust Islami Life Insurance Limited",
            nameBn = "ট্রাস্ট ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("trust islami", "ট্রাস্ট")
        ),
        LifeInsuranceCompany(
            id = "zenith_islami",
            nameEn = "Zenith Islami Life Insurance Limited",
            nameBn = "জেনিথ ইসলামী লাইফ ইন্স্যুরেন্স লিমিটেড",
            keywords = listOf("zenith", "জেনিথ")
        )
    )

    fun normalizePolicyNumber(raw: String): String =
        BangladeshTime.toEnglishDigits(raw).trim()

    fun formatDobForPortalDdMmYyyy(isoDate: String): String {
        val date = BangladeshTime.parseIsoDate(isoDate) ?: return ""
        return date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    }

    fun formatDobForPortalDdMmYyyyDash(isoDate: String): String {
        val date = BangladeshTime.parseIsoDate(isoDate) ?: return ""
        return date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
    }

    fun isValidNonFutureDob(isoDate: String): Boolean {
        val parsed = BangladeshTime.parseIsoDate(isoDate) ?: return false
        return !parsed.isAfter(BangladeshTime.todayDate())
    }

    /**
     * Merges live option (value, label) entries discovered from the IDRA customer portal
     * into the catalog while keeping Guardian Life Insurance Limited first and preserving
     * any extra companies IDRA may add dynamically.
     */
    fun mergeWithLivePortalOptions(
        liveOptions: List<Pair<String, String>>
    ): List<LifeInsuranceCompany> {
        if (liveOptions.isEmpty()) return DEFAULT_COMPANIES

        val filteredLive = liveOptions.filter { (value, label) ->
            val clean = label.trim().lowercase()
            clean.isNotBlank() &&
                !clean.contains("select") &&
                !clean.contains("choose") &&
                !clean.contains("নির্বাচন") &&
                (value.isNotBlank() || clean.length > 2)
        }
        if (filteredLive.isEmpty()) return DEFAULT_COMPANIES

        val matchedLiveValues = mutableSetOf<String>()
        val updatedBuiltIn = DEFAULT_COMPANIES.map { company ->
            val best = findMatchingPortalOption(company, filteredLive)
            if (best != null) {
                matchedLiveValues.add(best.first + "|" + best.second)
                company.copy(portalOptionValue = best.first)
            } else {
                company
            }
        }

        val extras = filteredLive.mapNotNull { (value, label) ->
            val key = "$value|$label"
            if (key in matchedLiveValues) return@mapNotNull null
            val cleanLabel = label.trim()
            if (cleanLabel.length < 3) return@mapNotNull null
            val safeId = "live_" + cleanLabel.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            LifeInsuranceCompany(
                id = safeId.ifBlank { "live_${value.hashCode()}" },
                nameEn = cleanLabel,
                nameBn = cleanLabel,
                keywords = listOf(cleanLabel.lowercase()),
                portalOptionValue = value.ifBlank { cleanLabel }
            )
        }

        return updatedBuiltIn + extras
    }

    fun findMatchingPortalOption(
        company: LifeInsuranceCompany,
        liveOptions: List<Pair<String, String>>
    ): Pair<String, String>? {
        val exactPortalVal = company.portalOptionValue?.takeIf { it.isNotBlank() }
        if (exactPortalVal != null) {
            liveOptions.firstOrNull { it.first.equals(exactPortalVal, ignoreCase = true) }?.let { return it }
        }
        val enLower = company.nameEn.lowercase()
        liveOptions.firstOrNull { (_, label) ->
            label.trim().equals(company.nameEn, ignoreCase = true) ||
                label.trim().equals(company.nameBn, ignoreCase = true)
        }?.let { return it }

        val candidateKeywords = (company.keywords + listOf(
            enLower.replace("company", "").replace("limited", "").replace("plc", "").trim()
        )).map { it.trim().lowercase() }.filter { it.length >= 3 }

        return liveOptions.firstOrNull { (value, label) ->
            val target = "${value.lowercase()} ${label.lowercase()}"
            candidateKeywords.any { kw -> target.contains(kw) }
        }
    }
}

object IdraResultParser {

    private val CAPTCHA_KEYWORDS = listOf(
        "captcha", "recaptcha", "g-recaptcha", "hcaptcha", "turnstile",
        "enter the code", "security code", "verification code",
        "verify otp", "enter otp", "otp code", "ওটিপি", "ক্যাপচা", "যাচাই কোড"
    )

    private val NOT_FOUND_KEYWORDS = listOf(
        "no record found", "no data found", "policy not found", "record not found",
        "not found", "invalid policy", "invalid date of birth", "does not match",
        "mismatch", "no policy", "পলিসি পাওয়া যায়নি", "তথ্য পাওয়া যায়নি", "সঠিক নয়"
    )

    private val TECHNICAL_KEYS = setOf(
        "success", "status_code", "statuscode", "code", "token", "csrf",
        "_token", "id", "created_at", "updated_at", "timestamp", "error", "errors"
    )

    private val FIELD_LABEL_MAP = mapOf(
        "policyholdername" to "পলিসিহোল্ডারের নাম",
        "holdername" to "পলিসিহোল্ডারের নাম",
        "insuredname" to "পলিসিহোল্ডারের নাম",
        "clientname" to "পলিসিহোল্ডারের নাম",
        "customername" to "গ্রাহকের নাম",
        "name" to "পলিসিহোল্ডারের নাম",
        "policynumber" to "পলিসি নাম্বার",
        "policyno" to "পলিসি নাম্বার",
        "policy_no" to "পলিসি নাম্বার",
        "companyname" to "ইন্সুরেন্স কোম্পানি",
        "insurername" to "ইন্সুরেন্স কোম্পানি",
        "company" to "ইন্সুরেন্স কোম্পানি",
        "policystatus" to "পলিসির অবস্থা",
        "status" to "পলিসির অবস্থা",
        "planname" to "প্ল্যানের নাম",
        "productname" to "প্ল্যানের নাম",
        "policyname" to "পলিসির নাম",
        "sumassured" to "বীমা অঙ্ক (Sum Assured)",
        "faceamount" to "বীমা অঙ্ক",
        "premium" to "প্রিমিয়াম",
        "premiumamount" to "প্রিমিয়াম পরিমাণ",
        "totalpremiumpaid" to "মোট জমাকৃত প্রিমিয়াম",
        "totalpaid" to "মোট জমাকৃত অর্থ",
        "mode" to "প্রিমিয়াম মোড",
        "premiummode" to "প্রিমিয়াম মোড",
        "paymentmode" to "প্রিমিয়াম মোড",
        "term" to "পলিসির মেয়াদ",
        "policyterm" to "পলিসির মেয়াদ",
        "commencementdate" to "শুরুর তারিখ",
        "startdate" to "শুরুর তারিখ",
        "issuedate" to "ইস্যু তারিখ",
        "maturitydate" to "মেয়াদোত্তীর্ণের তারিখ",
        "nextduedate" to "পরবর্তী জমার তারিখ",
        "duedate" to "পরবর্তী জমার তারিখ",
        "lastpaymentdate" to "সর্বশেষ জমার তারিখ",
        "dob" to "জন্ম তারিখ",
        "dateofbirth" to "জন্ম তারিখ",
        "nomineename" to "নমিনির নাম",
        "nominee" to "নমিনি",
        "branch" to "শাখা",
        "branchname" to "শাখার নাম",
        "mobile" to "মোবাইল",
        "phone" to "ফোন নাম্বার",
        "receiptno" to "রিসিপ্ট নাম্বার",
        "receiptnumber" to "রিসিপ্ট নাম্বার",
        "mrno" to "রিসিপ্ট নাম্বার",
        "mrnumber" to "রিসিপ্ট নাম্বার",
        "prno" to "রিসিপ্ট নাম্বার",
        "prnumber" to "রিসিপ্ট নাম্বার",
        "receiptdate" to "তারিখ",
        "paymentdate" to "তারিখ",
        "depositdate" to "তারিখ",
        "collectiondate" to "তারিখ",
        "date" to "তারিখ",
        "amount" to "অ্যামাউন্ট",
        "paidamount" to "অ্যামাউন্ট",
        "depositamount" to "অ্যামাউন্ট",
        "paymentmethod" to "পেমেন্ট পদ্ধতি",
        "paymethod" to "পেমেন্ট পদ্ধতি",
        "chequeno" to "চেক নাম্বার",
        "bankname" to "ব্যাংকের নাম",
        "installmentno" to "কিস্তি নাম্বার",
        "address" to "ঠিকানা",
        "mobilenumber" to "মোবাইল নাম্বার",
        "gender" to "লিঙ্গ",
        "plan" to "প্ল্যান",
        "premiumunitamount" to "প্রিমিয়াম ইউনিট অ্যামাউন্ট",
        "paidinstallments" to "পরিশোধিত কিস্তি সংখ্যা",
        "paidpremium" to "পরিশোধিত প্রিমিয়াম",
        "riskdate" to "ঝুঁকির তারিখ",
        "nextpremiumduedate" to "পরবর্তী প্রিমিয়াম জমার তারিখ",
        "action" to "তথ্য পাস",
        "details" to "তথ্য পাস",
        "view" to "তথ্য পাস"
    )

    fun parseApiJson(
        jsonText: String,
        query: PolicySearchQuery,
        fetchedAtBdt: String = BangladeshTime.formatNowDateTimeBn(),
        fetchedAtEpochMs: Long = BangladeshTime.nowEpochMs()
    ): IdraPortalParseOutcome? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null

        val root = runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    if (arr.length() == 0) {
                        return IdraPortalParseOutcome.NotFound(
                            messageBn = "আইডিআরএ পোর্টালে এই তথ্যে কোনো পলিসি পাওয়া যায়নি।",
                            rawPortalMessage = "Empty result"
                        )
                    }
                    arr.optJSONObject(0) ?: return null
                }
                else -> return null
            }
        }.getOrNull() ?: return null

        val rootTextLower = trimmed.lowercase()
        val message = root.optString("message").ifBlank {
            root.optString("msg").ifBlank { root.optString("error") }
        }.trim()

        if (message.isNotBlank() && CAPTCHA_KEYWORDS.any { message.lowercase().contains(it) }) {
            return IdraPortalParseOutcome.NeedsVerification(
                reasonBn = "আইডিআরএ পোর্টালে ক্যাপচা বা ওটিপি যাচাই প্রয়োজন।"
            )
        }

        val explicitFalse = (root.has("success") && !root.optBoolean("success", true)) ||
            (root.has("status") && root.opt("status") == false)
        if (explicitFalse || (message.isNotBlank() && NOT_FOUND_KEYWORDS.any { message.lowercase().contains(it) })) {
            return IdraPortalParseOutcome.NotFound(
                messageBn = if (message.isNotBlank()) "পোর্টাল বার্তা: $message" else "পলিসি তথ্য পাওয়া যায়নি।",
                rawPortalMessage = message
            )
        }

        // Unwrap nested data / policy / result object if present
        val payloadObj = unwrapDataObject(root)
        if (payloadObj == null) {
            if (root.has("data") && root.opt("data") is JSONArray && (root.optJSONArray("data")?.length() == 0)) {
                return IdraPortalParseOutcome.NotFound(
                    messageBn = message.ifBlank { "আইডিআরএ পোর্টালে এই তথ্যে কোনো পলিসি পাওয়া যায়নি।" },
                    rawPortalMessage = message
                )
            }
            return null
        }

        val fields = extractFieldsFromJsonObject(payloadObj)
        val paymentTables = extractPaymentTablesFromJson(root) +
            if (payloadObj !== root) extractPaymentTablesFromJson(payloadObj) else emptyList()
        val dedupTables = deduplicateTables(paymentTables)
        val paymentFields = filterPaymentFields(fields)

        if (fields.isEmpty() && dedupTables.isEmpty()) {
            return if (rootTextLower.contains("captcha") || rootTextLower.contains("otp")) {
                IdraPortalParseOutcome.NeedsVerification("আইডিআরএ পোর্টালে যাচাই সম্পন্ন করতে হবে।")
            } else {
                null
            }
        }

        val holderName = findFirstValue(fields, listOf("পলিসিহোল্ডারের নাম", "গ্রাহকের নাম"))
        val policyStatus = findFirstValue(fields, listOf("পলিসির অবস্থা"))
        val extractedPolicyNo = findFirstValue(fields, listOf("পলিসি নাম্বার")).ifBlank { query.policyNumber }

        // Require at least policy or holder clues unless there are >= 3 genuine fields or payment table
        val hasPolicySignature = fields.size >= 3 ||
            dedupTables.isNotEmpty() ||
            holderName.isNotBlank() ||
            policyStatus.isNotBlank() ||
            fields.any { it.label.contains("পলিসি") || it.label.contains("প্রিমিয়াম") || it.label.contains("বীমা") }

        if (!hasPolicySignature) return null

        return IdraPortalParseOutcome.Found(
            PolicySearchResult(
                companyNameBn = query.company.nameBn,
                companyNameEn = query.company.nameEn,
                policyNumber = extractedPolicyNo,
                dobIso = query.dobIso,
                holderName = holderName,
                policyStatus = policyStatus,
                fields = fields,
                paymentFields = paymentFields,
                paymentTables = dedupTables,
                rawSummary = message,
                fetchedAtBdt = fetchedAtBdt,
                fetchedAtEpochMs = fetchedAtEpochMs
            )
        )
    }

    fun parseDomSnapshot(
        domJson: String,
        query: PolicySearchQuery,
        fetchedAtBdt: String = BangladeshTime.formatNowDateTimeBn(),
        fetchedAtEpochMs: Long = BangladeshTime.nowEpochMs()
    ): IdraPortalParseOutcome? {
        val obj = runCatching { JSONObject(domJson) }.getOrNull() ?: return null

        val hasCaptcha = obj.optBoolean("hasCaptcha", false)
        val hasOtp = obj.optBoolean("hasOtpInput", false)
        val errorText = obj.optString("errorText").trim()
        val visibleText = obj.optString("visibleText").trim()
        val lowerCombined = "${errorText.lowercase()} ${visibleText.lowercase()}"

        if (hasOtp || hasCaptcha) {
            val hasResultsAlready = (obj.optJSONArray("pairs")?.length() ?: 0) >= 3
            if (!hasResultsAlready) {
                val reason = if (hasOtp) {
                    "আইডিআরএ পোর্টালে ওটিপি যাচাই প্রয়োজন। পপআপে সম্পন্ন করুন।"
                } else {
                    "আইডিআরএ পোর্টালে ক্যাপচা যাচাই প্রয়োজন। পপআপে সম্পন্ন করুন।"
                }
                return IdraPortalParseOutcome.NeedsVerification(reason)
            }
        }

        if (errorText.isNotBlank() && NOT_FOUND_KEYWORDS.any { errorText.lowercase().contains(it) }) {
            return IdraPortalParseOutcome.NotFound(
                messageBn = "আইডিআরএ পোর্টাল বার্তা: $errorText",
                rawPortalMessage = errorText
            )
        }

        val pairsArr = obj.optJSONArray("pairs") ?: JSONArray()
        val rawPairs = mutableListOf<PolicyDetailField>()
        val seenKeys = mutableSetOf<String>()
        for (i in 0 until pairsArr.length()) {
            val row = pairsArr.optJSONObject(i) ?: continue
            val k = row.optString("label").trim().trimEnd(':')
            val v = row.optString("value").trim()
            if (k.isNotBlank() && v.isNotBlank() && v != "null" && k.length <= 60 && v.length <= 240) {
                val mappedLabel = mapFieldLabel(k)
                val dedupKey = "${mappedLabel.lowercase()}|${v.lowercase()}"
                if (seenKeys.add(dedupKey)) {
                    rawPairs.add(PolicyDetailField(mappedLabel, v))
                }
            }
        }

        val domTables = extractTablesFromDomSnapshot(obj)
        val paymentFields = filterPaymentFields(rawPairs)

        if (rawPairs.isNotEmpty() || domTables.isNotEmpty()) {
            val holder = findFirstValue(rawPairs, listOf("পলিসিহোল্ডারের নাম", "গ্রাহকের নাম"))
            val status = findFirstValue(rawPairs, listOf("পলিসির অবস্থা"))
            val extractedPolicyNo = findFirstValue(rawPairs, listOf("পলিসি নাম্বার")).ifBlank { query.policyNumber }
            return IdraPortalParseOutcome.Found(
                PolicySearchResult(
                    companyNameBn = query.company.nameBn,
                    companyNameEn = query.company.nameEn,
                    policyNumber = extractedPolicyNo,
                    dobIso = query.dobIso,
                    holderName = holder,
                    policyStatus = status,
                    fields = rawPairs,
                    paymentFields = paymentFields,
                    paymentTables = domTables,
                    rawSummary = visibleText.take(280),
                    fetchedAtBdt = fetchedAtBdt,
                    fetchedAtEpochMs = fetchedAtEpochMs
                )
            )
        }

        if (NOT_FOUND_KEYWORDS.any { lowerCombined.contains(it) }) {
            return IdraPortalParseOutcome.NotFound(
                messageBn = errorText.ifBlank { "আইডিআরএ পোর্টালে এই তথ্যে কোনো পলিসি পাওয়া যায়নি।" },
                rawPortalMessage = errorText
            )
        }

        if (CAPTCHA_KEYWORDS.any { lowerCombined.contains(it) }) {
            return IdraPortalParseOutcome.NeedsVerification(
                "আইডিআরএ পোর্টালে অতিরিক্ত যাচাই (ক্যাপচা/ওটিপি) প্রয়োজন।"
            )
        }

        if (errorText.isNotBlank()) {
            return IdraPortalParseOutcome.Error("পোর্টাল বার্তা: $errorText")
        }

        return null
    }

    /**
     * Combines multiple Found results (for example, an API call for policy details +
     * an API call or DOM table for payment receipts/history) into a single complete result.
     */
    fun mergeFoundResults(results: List<PolicySearchResult>): PolicySearchResult {
        val base = results.first()
        if (results.size == 1) return base

        val mergedFields = mutableListOf<PolicyDetailField>()
        val seenFields = mutableSetOf<String>()
        results.forEach { res ->
            res.fields.forEach { f ->
                val key = "${f.label.lowercase()}|${f.value.lowercase()}"
                if (seenFields.add(key)) mergedFields.add(f)
            }
        }

        val mergedPaymentFields = mutableListOf<PolicyDetailField>()
        val seenPayFields = mutableSetOf<String>()
        (results.flatMap { it.paymentFields } + filterPaymentFields(mergedFields)).forEach { f ->
            val key = "${f.label.lowercase()}|${f.value.lowercase()}"
            if (seenPayFields.add(key)) mergedPaymentFields.add(f)
        }

        val mergedTables = deduplicateTables(results.flatMap { it.paymentTables })

        return base.copy(
            holderName = results.firstNotNullOfOrNull { it.holderName.takeIf(String::isNotBlank) }.orEmpty(),
            policyStatus = results.firstNotNullOfOrNull { it.policyStatus.takeIf(String::isNotBlank) }.orEmpty(),
            policyNumber = results.firstNotNullOfOrNull { it.policyNumber.takeIf(String::isNotBlank) } ?: base.policyNumber,
            fields = mergedFields,
            paymentFields = mergedPaymentFields,
            paymentTables = mergedTables
        )
    }

    fun parseReceiptDetailFromHtml(
        html: String,
        rowIndex: Int = 0,
        headers: List<String> = emptyList(),
        rowCells: List<String> = emptyList(),
        actionHref: String = ""
    ): PolicyReceiptDetail? {
        if (html.isBlank()) return null
        val looksLikeReceipt = html.contains("receipt-box", ignoreCase = true) ||
            html.contains("প্রিমিয়াম রসিদ") ||
            html.contains("প্রিমিয়াম রশিদ") ||
            html.contains("meta-table", ignoreCase = true) ||
            html.contains("policy-table", ignoreCase = true) ||
            html.contains("amount-table", ignoreCase = true)
        if (!looksLikeReceipt) return null

        fun decodeEntities(s: String): String = s
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")

        fun stripTagsPreserveBreaks(raw: String): String =
            decodeEntities(
                raw.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("<[^>]+>"), " ")
            ).lines()
                .map { it.replace(Regex("[ \\t\\r]+"), " ").trim() }
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .trim()

        fun stripTagsSingleLine(raw: String): String =
            decodeEntities(raw.replace(Regex("<[^>]+>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()

        fun extractTableRows(tableClass: String): List<List<String>> {
            val tblRegex = Regex(
                "<table[^>]*class=[\"'][^\"']*\\b${Regex.escape(tableClass)}\\b[^\"']*[\"'][^>]*>(.*?)</table>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            )
            val rows = mutableListOf<List<String>>()
            tblRegex.findAll(html).forEach { tblMatch ->
                val trRegex = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                val cellRegex = Regex("<(?:td|th)[^>]*>(.*?)</(?:td|th)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                trRegex.findAll(tblMatch.groupValues[1]).forEach { trMatch ->
                    val cells = cellRegex.findAll(trMatch.groupValues[1]).map {
                        stripTagsPreserveBreaks(it.groupValues[1])
                    }.toList()
                    if (cells.isNotEmpty()) rows.add(cells)
                }
            }
            return rows
        }

        // 1. Company Header (logo, name, email, web)
        val headerMatch = Regex(
            "<div[^>]*class=[\"'][^\"']*company-header[^\"']*[\"'][^>]*>(.*?)</div>\\s*<div[^>]*class=[\"'][^\"']*(?:download-row|receipt-box)",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)
        val headerBlock = headerMatch?.groupValues?.get(1) ?: html.take(3500)
        val imgTag = Regex("<img[^>]+>", RegexOption.IGNORE_CASE).find(headerBlock)?.value.orEmpty()
        val companyLogoUrl = Regex("src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(imgTag)?.groupValues?.get(1).orEmpty().trim()
        val companyName = Regex("alt=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(imgTag)?.groupValues?.get(1).orEmpty().trim()
            .ifBlank {
                Regex("<div[^>]*class=[\"'][^\"']*company-name[^\"']*[\"'][^>]*>(.*?)</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(headerBlock)?.groupValues?.get(1)?.let(::stripTagsSingleLine).orEmpty()
            }
        val companyInfoText = Regex(
            "<div[^>]*class=[\"'][^\"']*company-info[^\"']*[\"'][^>]*>(.*?)</div>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(headerBlock)?.groupValues?.get(1)?.let(::stripTagsSingleLine)
            ?: stripTagsSingleLine(headerBlock)
        val companyEmail = Regex("Email\\s*:\\s*([^\\s,;]+)", RegexOption.IGNORE_CASE)
            .find(companyInfoText)?.groupValues?.get(1).orEmpty().trim()
        val companyWeb = Regex("Web\\s*:\\s*([^\\s,;]+)", RegexOption.IGNORE_CASE)
            .find(companyInfoText)?.groupValues?.get(1).orEmpty().trim()

        // 2. Meta table (প্রিমিয়াম নং / অফিস / পলিসি নং / ও আর নং / তারিখ / কিস্তি নং)
        val metaMap = linkedMapOf<String, String>()
        extractTableRows("meta-table").forEach { cells ->
            val key = cells.firstOrNull().orEmpty().trim().trimEnd(':')
            val value = if (cells.size >= 3 && cells[1] == ":") cells[2] else cells.lastOrNull().orEmpty()
            if (key.isNotBlank()) metaMap[key] = value.trim()
        }
        fun metaMatching(vararg tokens: String): String =
            metaMap.entries.firstOrNull { (k, _) ->
                val l = k.lowercase()
                tokens.any { t -> l.contains(t) }
            }?.value.orEmpty().trim()

        val rawPremiumOrSerial = metaMatching("সিরিয়াল", "প্রিমিয়াম নং", "প্রিমিয়াম নং", "serial")
        val officeName = metaMatching("অফিস", "office")
        val policyNumber = metaMatching("পলিসি নং", "policy")
        val orNumber = metaMatching("ও আর নং", "ও. আর নং", "or no", "receipt")
        val receiptDate = metaMatching("তারিখ", "date")
        val installmentNo = metaMatching("কিস্তি", "installment")
        val serialNo = if (rawPremiumOrSerial.equals(orNumber, ignoreCase = true)) "" else rawPremiumOrSerial

        // 3. Policy table (4-col grid: Name/Address, Risk Date, Plan & Term, Due Date / Sum Assured, Mode, Premium Rate)
        val policyRows = extractTableRows("policy-table")
        var holderName = ""
        var holderAddress = ""
        var riskDate = ""
        var planAndTerm = ""
        var dueDate = ""
        var sumAssured = ""
        var paymentMode = ""
        var premiumRate = ""

        if (policyRows.size >= 2) {
            val topData = policyRows[1]
            val nameAddrLines = topData.getOrNull(0).orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }
            if (nameAddrLines.isNotEmpty()) {
                holderName = nameAddrLines.first()
                holderAddress = nameAddrLines.drop(1).joinToString(", ").replace(Regex(",\\s*,"), ",").trim()
            }
            riskDate = topData.getOrNull(1).orEmpty().trim()
            planAndTerm = topData.getOrNull(2).orEmpty().replace(Regex("\\s+"), " ").trim()
            dueDate = topData.getOrNull(3).orEmpty().trim()
        }
        if (policyRows.size >= 4) {
            val bottomData = policyRows[3]
            // Row 1 Col 0 uses rowspan="3", so Row 3 usually contains 3 cells [sumAssured, mode, premium]
            val offset = if (bottomData.size >= 4) 1 else 0
            sumAssured = bottomData.getOrNull(offset).orEmpty().trim()
            paymentMode = bottomData.getOrNull(offset + 1).orEmpty().trim()
            premiumRate = bottomData.getOrNull(offset + 2).orEmpty().trim()
        }

        // 4. Amount tables (left: বি.এস/পি.আর নং, পরবর্তী দেয় তারিখ; right: সম্পর্কিত কিস্তির সংখ্যা, মোট প্রিমিয়াম, বিলম্ব মাশুল, অন্যান্য, সর্বমোট)
        var bmPrNo = ""
        var bmPrDate = ""
        var nextDueDate = ""
        var adjustedInstallments = ""
        var totalPremium = ""
        var lateFee = ""
        var otherFee = ""
        var grandTotal = ""

        fun applyAmountPair(rawLabel: String, rawValue: String) {
            val lbl = rawLabel.trim().trimEnd(':').lowercase()
            val v = rawValue.trim()
            if (lbl.isBlank()) return
            when {
                lbl.contains("বি.এস") || lbl.contains("বি. এম") || lbl.contains("পি.আর") || lbl.contains("bm/pr") || lbl.contains("bm pr") -> bmPrNo = v
                lbl.contains("তারিখ") && bmPrNo.isNotBlank() && lbl.contains("প্রদেয়").not() && lbl.contains("দেয়").not() && lbl.contains("পরবর্তী").not() && lbl.contains("next").not() -> bmPrDate = v
                lbl.contains("পরবর্তী") || lbl.contains("next due") -> nextDueDate = v
                lbl.contains("কিস্তির সংখ্যা") || lbl.contains("সমন্বিত") || lbl.contains("adjusted installment") -> adjustedInstallments = v
                lbl.contains("মোট প্রিমি") || lbl.contains("total premium") -> totalPremium = v
                lbl.contains("বিলম্ব") || lbl.contains("late fee") -> lateFee = v
                lbl.contains("অন্যান্য") || lbl.contains("other") -> otherFee = v
                lbl.contains("সর্বমোট") || lbl.contains("grand total") -> grandTotal = v
            }
        }

        extractTableRows("amount-table").forEach { cells ->
            val cleanCells = cells.filter { it != ":" }
            var idx = 0
            while (idx + 1 < cleanCells.size) {
                val lbl = cleanCells[idx].trim()
                if (lbl.isBlank()) {
                    idx += 1
                } else {
                    val v = cleanCells[idx + 1].trim()
                    applyAmountPair(lbl, v)
                    idx += 2
                }
            }
        }

        val resolvedAmount = grandTotal.ifBlank { totalPremium.ifBlank { premiumRate } }
        val resolvedOr = orNumber.ifBlank { bmPrNo }
        val base = inferReceiptSummary(rowIndex, headers, rowCells, actionHref)

        val parsedFields = buildList {
            if (officeName.isNotBlank()) add(PolicyDetailField("অফিস", officeName))
            if (policyNumber.isNotBlank()) add(PolicyDetailField("পলিসি নাম্বার", policyNumber))
            if (resolvedOr.isNotBlank()) add(PolicyDetailField("রিসিপ্ট নাম্বার", resolvedOr))
            if (receiptDate.isNotBlank()) add(PolicyDetailField("তারিখ", receiptDate))
            if (installmentNo.isNotBlank()) add(PolicyDetailField("কিস্তির নং", installmentNo))
            if (holderName.isNotBlank()) add(PolicyDetailField("পলিসিহোল্ডারের নাম", holderName))
            if (holderAddress.isNotBlank()) add(PolicyDetailField("ঠিকানা", holderAddress))
            if (riskDate.isNotBlank()) add(PolicyDetailField("ঝুঁকির তারিখ", riskDate))
            if (planAndTerm.isNotBlank()) add(PolicyDetailField("তালিকা ও মেয়াদ", planAndTerm))
            if (dueDate.isNotBlank()) add(PolicyDetailField("প্রদেয় তারিখ", dueDate))
            if (sumAssured.isNotBlank()) add(PolicyDetailField("বীমা অঙ্ক", sumAssured))
            if (paymentMode.isNotBlank()) add(PolicyDetailField("কিস্তির পদ্ধতি", paymentMode))
            if (premiumRate.isNotBlank()) add(PolicyDetailField("প্রিমিয়াম পরিমাণ", premiumRate))
            if (nextDueDate.isNotBlank()) add(PolicyDetailField("পরবর্তী প্রদেয় তারিখ", nextDueDate))
            if (adjustedInstallments.isNotBlank()) add(PolicyDetailField("সমন্বিত কিস্তির সংখ্যা", adjustedInstallments))
            if (grandTotal.isNotBlank()) add(PolicyDetailField("সর্বমোট", grandTotal))
        }

        if (parsedFields.isEmpty()) return null

        val qrContent = actionHref.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: "IDRA Receipt|Policy:${policyNumber.ifBlank { base.receiptNumber }}|OR:$resolvedOr|Date:${receiptDate.ifBlank { base.date }}|Amount:${resolvedAmount.ifBlank { base.amount }}"

        return base.copy(
            receiptNumber = resolvedOr.ifBlank { base.receiptNumber },
            date = receiptDate.ifBlank { base.date },
            amount = resolvedAmount.ifBlank { base.amount },
            fields = parsedFields,
            serialNo = serialNo,
            officeName = officeName,
            policyNumber = policyNumber,
            orNumber = resolvedOr,
            receiptDate = receiptDate.ifBlank { base.date },
            installmentNo = installmentNo,
            holderName = holderName,
            holderAddress = holderAddress,
            riskDate = riskDate,
            planAndTerm = planAndTerm,
            dueDate = dueDate,
            sumAssured = sumAssured,
            paymentMode = paymentMode,
            premiumRate = premiumRate,
            bmPrNo = bmPrNo.ifBlank { resolvedOr },
            bmPrDate = bmPrDate.ifBlank { receiptDate },
            nextDueDate = nextDueDate,
            adjustedInstallments = adjustedInstallments,
            totalPremium = totalPremium.ifBlank { resolvedAmount },
            lateFee = lateFee,
            otherFee = otherFee,
            grandTotal = resolvedAmount,
            companyName = companyName,
            companyEmail = companyEmail,
            companyWeb = companyWeb,
            companyLogoUrl = companyLogoUrl,
            qrPayload = qrContent
        )
    }

    fun parseReceiptDetailFromJson(
        jsonText: String,
        rowIndex: Int,
        headers: List<String>,
        rowCells: List<String>,
        actionHref: String = ""
    ): PolicyReceiptDetail? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        val root = runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
                else -> null
            }
        }.getOrNull() ?: return null

        val unwrapped = unwrapDataObject(root) ?: root
        val fields = extractFieldsFromJsonObject(unwrapped)
        if (fields.isEmpty()) return null
        val base = inferReceiptSummary(rowIndex, headers, rowCells, actionHref)
        return base.copy(
            receiptNumber = findFirstValue(fields, listOf("রিসিপ্ট নাম্বার", "ও আর নং")).ifBlank { base.receiptNumber },
            date = findFirstValue(fields, listOf("তারিখ", "সর্বশেষ জমার তারিখ")).ifBlank { base.date },
            amount = findFirstValue(fields, listOf("অ্যামাউন্ট", "সর্বমোট", "প্রিমিয়াম")).ifBlank { base.amount },
            fields = fields
        )
    }

    fun parseReceiptDetailFromDomSnapshot(
        domJson: String,
        rowIndex: Int,
        headers: List<String>,
        rowCells: List<String>,
        actionHref: String = ""
    ): PolicyReceiptDetail? {
        val obj = runCatching { JSONObject(domJson) }.getOrNull() ?: return null
        val rawHtml = obj.optString("receiptHtml").trim()
        if (rawHtml.isNotBlank()) {
            parseReceiptDetailFromHtml(
                html = rawHtml,
                rowIndex = rowIndex,
                headers = headers,
                rowCells = rowCells,
                actionHref = actionHref
            )?.let { return it }
        }
        val pairsArr = obj.optJSONArray("pairs") ?: JSONArray()
        val fields = mutableListOf<PolicyDetailField>()
        val seen = mutableSetOf<String>()
        for (i in 0 until pairsArr.length()) {
            val row = pairsArr.optJSONObject(i) ?: continue
            val k = row.optString("label").trim().trimEnd(':')
            val v = row.optString("value").trim()
            if (k.isNotBlank() && v.isNotBlank() && v != "null" && k.length <= 60 && v.length <= 300) {
                val mapped = mapFieldLabel(k)
                val key = "${mapped.lowercase()}|${v.lowercase()}"
                if (seen.add(key)) fields.add(PolicyDetailField(mapped, v))
            }
        }
        val rawText = obj.optString("visibleText").trim().take(1200)
        if (fields.isEmpty() && rawText.isBlank()) return null
        val base = inferReceiptSummary(rowIndex, headers, rowCells, actionHref)
        return base.copy(
            receiptNumber = findFirstValue(fields, listOf("রিসিপ্ট নাম্বার")).ifBlank { base.receiptNumber },
            date = findFirstValue(fields, listOf("তারিখ", "সর্বশেষ জমার তারিখ")).ifBlank { base.date },
            amount = findFirstValue(fields, listOf("অ্যামাউন্ট", "প্রিমিয়াম", "মোট জমাকৃত অর্থ")).ifBlank { base.amount },
            fields = fields,
            rawText = rawText
        )
    }

    private fun inferReceiptSummary(
        rowIndex: Int,
        headers: List<String>,
        rowCells: List<String>,
        actionHref: String
    ): PolicyReceiptDetail {
        fun isSerialIndexHeader(header: String): Boolean {
            val l = header.trim().lowercase()
            return l == "#" || l == "sl" || l == "s/n" || l == "ক্রমিক" || l == "ক্রমিক নং"
        }
        fun cellMatching(tokens: List<String>): String {
            val idx = headers.indexOfFirst { h ->
                val l = h.lowercase()
                tokens.any { t -> l.contains(t) }
            }
            return if (idx >= 0) rowCells.getOrElse(idx) { "" }.trim() else ""
        }
        val nonIndexCells = rowCells.mapIndexedNotNull { idx, value ->
            val hdr = headers.getOrNull(idx).orEmpty()
            if (isSerialIndexHeader(hdr) || isViewActionCell(value)) null
            else value.takeIf { it.isNotBlank() && it != "-" }
        }
        val receipt = cellMatching(listOf("রিসিপ্ট", "receipt", "mr", "pr", "or"))
            .ifBlank { nonIndexCells.getOrNull(0).orEmpty() }
        val date = cellMatching(listOf("তারিখ", "date"))
            .ifBlank { nonIndexCells.getOrNull(1).orEmpty() }
        val amount = cellMatching(listOf("অ্যামাউন্ট", "amount", "টাকা", "পরিমাণ"))
            .ifBlank { nonIndexCells.getOrNull(2).orEmpty() }
        return PolicyReceiptDetail(
            rowIndex = rowIndex,
            receiptNumber = receipt,
            date = date,
            amount = amount,
            actionHref = actionHref
        )
    }

    fun isViewActionCell(cellText: String): Boolean {
        val clean = cellText.trim().lowercase().replace("↗", "").trim()
        return clean == "view" || clean == "ভিউ" || clean == "details" || clean == "বিস্তারিত" ||
            clean == "see" || clean == "দেখুন"
    }

    private fun isEmptyPlaceholderRow(cells: List<String>): Boolean {
        if (cells.isEmpty() || cells.all { it.isBlank() || it == "-" }) return true
        val joined = cells.joinToString(" ").trim().lowercase()
        val placeholderTokens = listOf(
            "কোনো পেমেন্ট তথ্য পাওয়া যায়নি",
            "কোনো পেমেন্ট তথ্য পাওয়া যায়নি",
            "কোন পেমেন্ট তথ্য পাওয়া যায়নি",
            "কোন পেমেন্ট তথ্য পাওয়া যায়নি",
            "কোনো তথ্য পাওয়া যায়নি",
            "কোনো রসিদ",
            "no payment",
            "no record",
            "no data found",
            "no receipt",
            "not found"
        )
        return placeholderTokens.any { joined.contains(it) }
    }

    private fun extractTablesFromDomSnapshot(obj: JSONObject): List<PolicyPaymentTable> {
        val tablesArr = obj.optJSONArray("tables") ?: return emptyList()
        val result = mutableListOf<PolicyPaymentTable>()
        for (i in 0 until tablesArr.length()) {
            val tObj = tablesArr.optJSONObject(i) ?: continue
            val rawTitle = tObj.optString("title").trim()
            val headersArr = tObj.optJSONArray("headers") ?: JSONArray()
            val rawHeaders = buildList {
                for (h in 0 until headersArr.length()) {
                    add(headersArr.optString(h).trim())
                }
            }
            val rowsArr = tObj.optJSONArray("rows") ?: JSONArray()
            val rowMetaArr = tObj.optJSONArray("rowMeta") ?: JSONArray()

            val rows = mutableListOf<List<String>>()
            val retainedMeta = mutableListOf<JSONObject?>()
            for (r in 0 until rowsArr.length()) {
                val rowArr = rowsArr.optJSONArray(r) ?: continue
                val cells = buildList {
                    for (c in 0 until rowArr.length()) {
                        add(rowArr.optString(c).trim())
                    }
                }
                if (!isEmptyPlaceholderRow(cells)) {
                    rows.add(cells)
                    retainedMeta.add(rowMetaArr.optJSONObject(r))
                }
            }
            if (rows.isEmpty()) continue

            val headers = rawHeaders.mapIndexed { hIdx, txt ->
                if (txt.isNotBlank()) {
                    mapFieldLabel(txt)
                } else {
                    val colHasView = rows.any { isViewActionCell(it.getOrElse(hIdx) { "" }) }
                    if (colHasView) "তথ্য পাস" else "তথ্য ${hIdx + 1}"
                }
            }

            val receiptDetails = buildList {
                for (rIdx in rows.indices) {
                    val cells = rows[rIdx]
                    val meta = retainedMeta.getOrNull(rIdx)
                    val hasAction = meta?.optBoolean("hasViewAction", false) == true ||
                        cells.any { isViewActionCell(it) }
                    val actionHref = meta?.optString("actionHref").orEmpty()
                    val inlineFields = mutableListOf<PolicyDetailField>()
                    val inlineArr = meta?.optJSONArray("inlineFields")
                    if (inlineArr != null) {
                        for (fIdx in 0 until inlineArr.length()) {
                            val fObj = inlineArr.optJSONObject(fIdx) ?: continue
                            val fl = mapFieldLabel(fObj.optString("label"))
                            val fv = fObj.optString("value").trim()
                            if (fl.isNotBlank() && fv.isNotBlank()) {
                                inlineFields.add(PolicyDetailField(fl, fv))
                            }
                        }
                    }
                    val base = inferReceiptSummary(rIdx, headers, cells, actionHref)
                    if (hasAction || base.receiptNumber.isNotBlank() || inlineFields.isNotEmpty()) {
                        add(
                            base.copy(
                                fields = inlineFields,
                                rawText = meta?.optString("inlineText").orEmpty()
                            )
                        )
                    }
                }
            }
            if (rows.isNotEmpty() && headers.size >= 2) {
                val combined = "${rawTitle.lowercase()} ${headers.joinToString(" ").lowercase()}"
                val isPaymentLike = rows.size > 1 ||
                    receiptDetails.any { it.actionHref.isNotBlank() || it.hasDetails || it.receiptNumber.isNotBlank() } ||
                    combined.contains("pay") || combined.contains("receipt") ||
                    combined.contains("statement") || combined.contains("installment") ||
                    combined.contains("deposit") || combined.contains("amount") ||
                    combined.contains("transaction") || combined.contains("প্রিমিয়াম") ||
                    combined.contains("পেমেন্ট") || combined.contains("জমা") ||
                    combined.contains("রসিদ") || combined.contains("রিসিপ্ট") ||
                    combined.contains("অ্যামাউন্ট") || combined.contains("তথ্য পাস")
                if (isPaymentLike) {
                    result.add(
                        PolicyPaymentTable(
                            title = rawTitle.ifBlank { "পেমেন্ট ও জমার তথ্য" },
                            headers = headers,
                            rows = rows,
                            receiptDetails = receiptDetails
                        )
                    )
                }
            }
        }
        return deduplicateTables(result)
    }

    private fun extractPaymentTablesFromJson(obj: JSONObject): List<PolicyPaymentTable> {
        val paymentArrayKeys = listOf(
            "payments", "paymentHistory", "payment_history", "paymentList",
            "receipts", "receiptList", "transactions", "installments",
            "premiumHistory", "premium_history", "ledgers", "depositHistory"
        )
        val out = mutableListOf<PolicyPaymentTable>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val value = obj.opt(k) ?: continue
            if (value is JSONArray && value.length() > 0 && value.optJSONObject(0) != null) {
                val isPaymentKey = paymentArrayKeys.any { it.equals(k, ignoreCase = true) } ||
                    k.lowercase().contains("pay") || k.lowercase().contains("receipt") ||
                    k.lowercase().contains("trans") || k.lowercase().contains("install") ||
                    k.lowercase().contains("prem")
                if (isPaymentKey) {
                    val allKeys = buildList {
                        val iter = value.optJSONObject(0)?.keys()
                        if (iter != null) {
                            while (iter.hasNext()) {
                                val fk = iter.next()
                                if (fk.lowercase() !in TECHNICAL_KEYS) add(fk)
                            }
                        }
                    }
                    val firstKeys = allKeys.take(7)
                    if (firstKeys.isNotEmpty()) {
                        val headers = firstKeys.map { mapFieldLabel(it) }
                        val receiptDetails = mutableListOf<PolicyReceiptDetail>()
                        val rows = buildList {
                            for (i in 0 until value.length()) {
                                val rowObj = value.optJSONObject(i) ?: continue
                                val rowCells = firstKeys.map { fk ->
                                    val cell = rowObj.opt(fk)
                                    if (cell == null || cell == JSONObject.NULL) "-" else cell.toString().trim()
                                }
                                if (rowCells.any { it.isNotBlank() && it != "-" }) {
                                    add(rowCells)
                                    val fullFields = extractFieldsFromJsonObject(rowObj)
                                    val base = inferReceiptSummary(rowIndex = size - 1, headers = headers, rowCells = rowCells, actionHref = rowObj.optString("url").ifBlank { rowObj.optString("receiptUrl") })
                                    receiptDetails.add(
                                        base.copy(
                                            receiptNumber = findFirstValue(fullFields, listOf("রিসিপ্ট নাম্বার")).ifBlank { base.receiptNumber },
                                            date = findFirstValue(fullFields, listOf("তারিখ")).ifBlank { base.date },
                                            amount = findFirstValue(fullFields, listOf("অ্যামাউন্ট", "প্রিমিয়াম")).ifBlank { base.amount },
                                            fields = fullFields
                                        )
                                    )
                                }
                            }
                        }
                        if (rows.isNotEmpty()) {
                            out.add(
                                PolicyPaymentTable(
                                    title = "পেমেন্ট ও জমার তথ্য",
                                    headers = headers,
                                    rows = rows,
                                    receiptDetails = receiptDetails
                                )
                            )
                        }
                    }
                }
            } else if (value is JSONObject) {
                out.addAll(extractPaymentTablesFromJson(value))
            }
        }
        return out
    }

    private fun deduplicateTables(tables: List<PolicyPaymentTable>): List<PolicyPaymentTable> {
        val grouped = linkedMapOf<String, PolicyPaymentTable>()
        tables.forEach { tbl ->
            val sig = "${tbl.headers.joinToString("|")}:${tbl.rows.size}:${tbl.rows.firstOrNull()?.joinToString("|").orEmpty()}"
            val existing = grouped[sig]
            if (existing == null) {
                grouped[sig] = tbl
            } else {
                // Merge receipt details preferring populated fields
                val mergedReceipts = (0 until maxOf(existing.rows.size, tbl.rows.size)).mapNotNull { rIdx ->
                    val a = existing.receiptDetails.firstOrNull { it.rowIndex == rIdx }
                    val b = tbl.receiptDetails.firstOrNull { it.rowIndex == rIdx }
                    when {
                        a == null -> b
                        b == null -> a
                        else -> a.copy(
                            receiptNumber = a.receiptNumber.ifBlank { b.receiptNumber },
                            date = a.date.ifBlank { b.date },
                            amount = a.amount.ifBlank { b.amount },
                            actionHref = a.actionHref.ifBlank { b.actionHref },
                            rawText = a.rawText.ifBlank { b.rawText },
                            fields = (a.fields + b.fields).distinctBy { "${it.label.lowercase()}|${it.value.lowercase()}" },
                            serialNo = a.serialNo.ifBlank { b.serialNo },
                            officeName = a.officeName.ifBlank { b.officeName },
                            policyNumber = a.policyNumber.ifBlank { b.policyNumber },
                            orNumber = a.orNumber.ifBlank { b.orNumber },
                            receiptDate = a.receiptDate.ifBlank { b.receiptDate },
                            installmentNo = a.installmentNo.ifBlank { b.installmentNo },
                            holderName = a.holderName.ifBlank { b.holderName },
                            holderAddress = a.holderAddress.ifBlank { b.holderAddress },
                            riskDate = a.riskDate.ifBlank { b.riskDate },
                            planAndTerm = a.planAndTerm.ifBlank { b.planAndTerm },
                            dueDate = a.dueDate.ifBlank { b.dueDate },
                            sumAssured = a.sumAssured.ifBlank { b.sumAssured },
                            paymentMode = a.paymentMode.ifBlank { b.paymentMode },
                            premiumRate = a.premiumRate.ifBlank { b.premiumRate },
                            bmPrNo = a.bmPrNo.ifBlank { b.bmPrNo },
                            bmPrDate = a.bmPrDate.ifBlank { b.bmPrDate },
                            nextDueDate = a.nextDueDate.ifBlank { b.nextDueDate },
                            adjustedInstallments = a.adjustedInstallments.ifBlank { b.adjustedInstallments },
                            totalPremium = a.totalPremium.ifBlank { b.totalPremium },
                            lateFee = a.lateFee.ifBlank { b.lateFee },
                            otherFee = a.otherFee.ifBlank { b.otherFee },
                            grandTotal = a.grandTotal.ifBlank { b.grandTotal },
                            companyName = a.companyName.ifBlank { b.companyName },
                            companyEmail = a.companyEmail.ifBlank { b.companyEmail },
                            companyWeb = a.companyWeb.ifBlank { b.companyWeb },
                            companyLogoUrl = a.companyLogoUrl.ifBlank { b.companyLogoUrl },
                            qrPayload = a.qrPayload.ifBlank { b.qrPayload }
                        )
                    }
                }
                grouped[sig] = existing.copy(receiptDetails = mergedReceipts)
            }
        }
        return grouped.values.toList()
    }

    private fun filterPaymentFields(fields: List<PolicyDetailField>): List<PolicyDetailField> {
        val payTokens = listOf(
            "প্রিমিয়াম", "জমা", "পেমেন্ট", "রসিদ", "কিস্তি", "বকেয়া",
            "paid", "payment", "receipt", "installment", "due", "deposit", "amount", "mode"
        )
        return fields.filter { f ->
            val l = f.label.lowercase()
            payTokens.any { l.contains(it) }
        }
    }

    private fun unwrapDataObject(root: JSONObject): JSONObject? {
        val candidateKeys = listOf("data", "policy", "policyInfo", "policyDetails", "result", "payload")
        for (k in candidateKeys) {
            if (!root.has(k)) continue
            val v = root.opt(k)
            if (v is JSONObject && v.length() > 0) {
                return unwrapDataObject(v) ?: v
            }
            if (v is JSONArray && v.length() > 0) {
                val first = v.optJSONObject(0)
                if (first != null) return first
            }
        }
        return root
    }

    private fun extractFieldsFromJsonObject(obj: JSONObject): List<PolicyDetailField> {
        val list = mutableListOf<PolicyDetailField>()
        val seen = mutableSetOf<String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val normalizedKey = key.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (key.lowercase() in TECHNICAL_KEYS || normalizedKey in TECHNICAL_KEYS) continue
            val rawVal = obj.opt(key) ?: continue
            if (rawVal == JSONObject.NULL) continue
            when (rawVal) {
                is JSONObject -> {
                    extractFieldsFromJsonObject(rawVal).forEach { nested ->
                        val dedup = "${nested.label}|${nested.value}"
                        if (seen.add(dedup)) list.add(nested)
                    }
                }
                is JSONArray -> Unit
                else -> {
                    val strVal = rawVal.toString().trim()
                    if (strVal.isNotBlank() && strVal != "null" && strVal.length <= 220) {
                        val label = mapFieldLabel(key)
                        val dedup = "$label|$strVal"
                        if (seen.add(dedup)) {
                            list.add(PolicyDetailField(label = label, value = strVal))
                        }
                    }
                }
            }
        }
        return list
    }

    private fun mapFieldLabel(rawKey: String): String {
        val clean = rawKey.trim().lowercase().replace(Regex("[^a-z0-9]"), "")
        return FIELD_LABEL_MAP[clean] ?: rawKey
            .replace('_', ' ')
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    private fun findFirstValue(fields: List<PolicyDetailField>, candidateLabels: List<String>): String {
        for (lbl in candidateLabels) {
            fields.firstOrNull { it.label.equals(lbl, ignoreCase = true) }?.let { return it.value }
        }
        return ""
    }
}
