package com.example.domain.policy

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.time.BangladeshTime
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ResolvedReceiptData(
    val companyName: String,
    val companyEmail: String,
    val companyWeb: String,
    val companyLogoUrl: String,
    val isGuardian: Boolean,
    val serialNoBn: String,
    val officeName: String,
    val policyNoBn: String,
    val orNoBn: String,
    val dateBn: String,
    val installmentNoBn: String,
    val holderName: String,
    val holderAddress: String,
    val riskDateBn: String,
    val planAndTermBn: String,
    val dueDateBn: String,
    val sumAssuredBn: String,
    val paymentModeBn: String,
    val premiumAmountBn: String,
    val bmPrNoBn: String,
    val nextDueDateBn: String,
    val adjustedInstallmentsBn: String,
    val totalPremiumBn: String,
    val lateFeeBn: String,
    val otherFeeBn: String,
    val grandTotalBn: String,
    val amountInWordsBn: String,
    val qrPayload: String,
    val extraFields: List<PolicyDetailField>
)

object BengaliReceiptFormatter {

    private val UNITS_0_TO_99 = arrayOf(
        "শূন্য", "এক", "দুই", "তিন", "চার", "পাঁচ", "ছয়", "সাত", "আট", "নয়",
        "দশ", "এগারো", "বারো", "তেরো", "চৌদ্দ", "পনেরো", "ষোল", "সতেরো", "আঠারো", "উনিশ",
        "বিশ", "একুশ", "বাইশ", "তেইশ", "চব্বিশ", "পঁচিশ", "ছাব্বিশ", "সাতাশ", "আটাশ", "ঊনত্রিশ",
        "ত্রিশ", "একত্রিশ", "বত্রিশ", "তেত্রিশ", "চৌত্রিশ", "পঁয়ত্রিশ", "ছত্রিশ", "সাঁইত্রিশ", "আটত্রিশ", "ঊনচল্লিশ",
        "চল্লিশ", "একচল্লিশ", "বিয়াল্লিশ", "তেতাল্লিশ", "চুয়াল্লিশ", "পঁয়তাল্লিশ", "ছেচল্লিশ", "সাতচল্লিশ", "আটচল্লিশ", "ঊনপঞ্চাশ",
        "পঞ্চাশ", "একান্ন", "বাহান্ন", "তিপ্পান্ন", "চুয়ান্ন", "পঞ্চান্ন", "ছাপ্পান্ন", "সাতান্ন", "আটান্ন", "ঊনষাট",
        "ষাট", "একষট্টি", "বাষট্টি", "তেষট্টি", "চৌষট্টি", "পঁয়ষট্টি", "ছেষট্টি", "সাতষট্টি", "আটষট্টি", "ঊনসত্তর",
        "সত্তর", "একাত্তর", "বাহাত্তর", "তিয়াত্তর", "চুয়াত্তর", "পঁচাত্তর", "ছিয়াত্তর", "সাতাত্তর", "আটাত্তর", "ঊনআশি",
        "আশি", "একাশি", "বিরাশি", "তিরাশি", "চুরাশি", "পঁচাশি", "ছিয়াশি", "সাতাশি", "আটাশি", "ঊননব্বই",
        "নব্বই", "একানব্বই", "বিরানব্বই", "তিরানব্বই", "চুরানব্বই", "পঁচানব্বই", "ছিয়ানব্বই", "সাতানব্বই", "আটানব্বই", "নিরানব্বই"
    )

    private val DATE_PARSE_PATTERNS = listOf(
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-M-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d/M/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    )

    private val DD_MM_YYYY_DASH = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)

    fun toBengaliDigits(raw: String): String =
        BangladeshTime.toBengaliDigits(raw)

    fun formatDateDdMmYyyyBn(raw: String): String {
        val trimmed = BangladeshTime.toEnglishDigits(raw).trim()
        if (trimmed.isBlank()) return ""
        for (fmt in DATE_PARSE_PATTERNS) {
            val parsed = runCatching { LocalDate.parse(trimmed, fmt) }.getOrNull()
            if (parsed != null) {
                return toBengaliDigits(parsed.format(DD_MM_YYYY_DASH))
            }
        }
        return toBengaliDigits(raw.trim())
    }

    fun parseNumericAmount(raw: String): Double? {
        val clean = BangladeshTime.toEnglishDigits(raw)
            .replace(Regex("[^0-9.]"), "")
            .trim()
        return clean.toDoubleOrNull()
    }

    fun formatAmountBn(raw: String): String {
        val num = parseNumericAmount(raw) ?: return toBengaliDigits(raw.trim())
        val symbols = DecimalFormatSymbols(Locale.ENGLISH)
        val formatted = DecimalFormat("#,##0.00", symbols).format(num)
        return toBengaliDigits(formatted)
    }

    fun formatModeBn(raw: String): String {
        val clean = raw.trim().lowercase()
        return when {
            clean == "yly" || clean.contains("year") || clean.contains("annual") || clean.contains("বাৎসরিক") -> "বাৎসরিক"
            clean == "hly" || clean.contains("half") || clean.contains("ষান্মাসিক") || clean.contains("ষান্মাষিক") -> "ষান্মাসিক"
            clean == "qly" || clean.contains("quarter") || clean.contains("ত্রৈমাসিক") -> "ত্রৈমাসিক"
            clean == "mly" || clean.contains("month") || clean.contains("মাসিক") -> "মাসিক"
            clean.contains("single") || clean.contains("one") || clean.contains("এককালীন") -> "এককালীন"
            else -> toBengaliDigits(raw.trim())
        }
    }

    fun amountToBengaliWords(rawAmount: String): String {
        val num = parseNumericAmount(rawAmount) ?: return ""
        val totalPoisha = kotlin.math.round(num * 100.0).toLong()
        val taka = totalPoisha / 100L
        val poisha = (totalPoisha % 100L).toInt()
        val takaWords = integerToBengaliWords(taka)
        return if (poisha > 0) {
            "$takaWords টাকা ${integerToBengaliWords(poisha.toLong())} পয়সা মাত্র"
        } else {
            "$takaWords টাকা মাত্র"
        }
    }

    fun integerToBengaliWords(n: Long): String {
        if (n <= 0L) return UNITS_0_TO_99[0]
        val parts = mutableListOf<String>()
        var rem = n
        if (rem >= 10_000_000L) {
            val crore = rem / 10_000_000L
            parts.add("${integerToBengaliWords(crore)} কোটি")
            rem %= 10_000_000L
        }
        if (rem >= 100_000L) {
            val lakh = (rem / 100_000L).toInt()
            parts.add("${twoDigitOrMoreBn(lakh)} লক্ষ")
            rem %= 100_000L
        }
        if (rem >= 1_000L) {
            val thousand = (rem / 1_000L).toInt()
            parts.add("${twoDigitOrMoreBn(thousand)} হাজার")
            rem %= 1_000L
        }
        if (rem >= 100L) {
            val hundred = (rem / 100L).toInt()
            parts.add("${UNITS_0_TO_99[hundred]} শত")
            rem %= 100L
        }
        if (rem > 0L) {
            parts.add(UNITS_0_TO_99[rem.toInt()])
        }
        return parts.joinToString(" ")
    }

    private fun twoDigitOrMoreBn(v: Int): String =
        if (v < 100) UNITS_0_TO_99[v] else integerToBengaliWords(v.toLong())

    fun isGuardianCompany(companyNameEn: String, companyNameBn: String): Boolean {
        val combined = "${companyNameEn.lowercase()} ${companyNameBn.lowercase()}"
        return combined.contains("guardian") || combined.contains("গার্ডিয়ান") || combined.contains("গার্ডিয়ান")
    }

    fun resolveReceiptData(
        receipt: PolicyReceiptDetail?,
        result: PolicySearchResult
    ): ResolvedReceiptData {
        val recFields = receipt?.fields.orEmpty()
        val polFields = result.fields

        fun firstVal(vararg labels: String): String {
            for (lbl in labels) {
                recFields.firstOrNull { it.label.equals(lbl, ignoreCase = true) || it.label.contains(lbl, ignoreCase = true) }
                    ?.value?.takeIf { it.isNotBlank() }?.let { return it }
            }
            for (lbl in labels) {
                polFields.firstOrNull { it.label.equals(lbl, ignoreCase = true) || it.label.contains(lbl, ignoreCase = true) }
                    ?.value?.takeIf { it.isNotBlank() }?.let { return it }
            }
            return ""
        }

        val resolvedCompanyName = receipt?.companyName?.takeIf { it.isNotBlank() }
            ?: result.companyNameEn.ifBlank { result.companyNameBn }
        val isGuardian = isGuardianCompany(resolvedCompanyName, result.companyNameBn)
        val email = receipt?.companyEmail?.takeIf { it.isNotBlank() }
            ?: if (isGuardian) "guardian@idra.org.bd" else "info@idra.org.bd"
        val web = receipt?.companyWeb?.takeIf { it.isNotBlank() }
            ?: if (isGuardian) "www.guardianlife.com.bd" else "e-service.idra.org.bd"

        val rawPolicyNo = receipt?.policyNumber?.takeIf { it.isNotBlank() }
            ?: result.policyNumber.ifBlank { firstVal("পলিসি নাম্বার", "Policy Number") }
        val rawOrNo = receipt?.orNumber?.takeIf { it.isNotBlank() }
            ?: receipt?.receiptNumber?.takeIf { it.isNotBlank() }
            ?: firstVal("রিসিপ্ট নাম্বার", "ও আর নং")
        val rawDate = receipt?.receiptDate?.takeIf { it.isNotBlank() }
            ?: receipt?.date?.takeIf { it.isNotBlank() }
            ?: firstVal("তারিখ")
        val rawSerial = receipt?.serialNo?.takeIf { it.isNotBlank() && !it.equals(rawOrNo, ignoreCase = true) }.orEmpty()
        val office = receipt?.officeName?.takeIf { it.isNotBlank() }
            ?: firstVal("অফিস", "শাখার নাম", "শাখা")
        val installment = receipt?.installmentNo?.takeIf { it.isNotBlank() }
            ?: firstVal("কিস্তির নং", "কিস্তি নাম্বার")
        val holder = receipt?.holderName?.takeIf { it.isNotBlank() }
            ?: result.holderName.ifBlank { firstVal("পলিসিহোল্ডারের নাম", "গ্রাহকের নাম") }
        val address = receipt?.holderAddress?.takeIf { it.isNotBlank() }
            ?: firstVal("ঠিকানা", "Address")
        val riskDate = receipt?.riskDate?.takeIf { it.isNotBlank() }
            ?: firstVal("ঝুঁকির তারিখ", "শুরুর তারিখ")
        val planTerm = receipt?.planAndTerm?.takeIf { it.isNotBlank() }
            ?: firstVal("তালিকা ও মেয়াদ")
        val dueDate = receipt?.dueDate?.takeIf { it.isNotBlank() }.orEmpty()
        val sumAssured = receipt?.sumAssured?.takeIf { it.isNotBlank() }
            ?: firstVal("বীমা অঙ্ক", "Sum Assured")
        val mode = receipt?.paymentMode?.takeIf { it.isNotBlank() }
            ?: firstVal("কিস্তির পদ্ধতি", "প্রিমিয়াম মোড")
        val premRate = receipt?.premiumRate?.takeIf { it.isNotBlank() }
            ?: receipt?.amount?.takeIf { it.isNotBlank() }
            ?: firstVal("প্রিমিয়াম পরিমাণ", "প্রিমিয়াম", "অ্যামাউন্ট")
        val bmPr = receipt?.bmPrNo?.takeIf { it.isNotBlank() } ?: rawOrNo
        val nextDue = receipt?.nextDueDate?.takeIf { it.isNotBlank() }
            ?: firstVal("পরবর্তী প্রদেয় তারিখ", "পরবর্তী জমার তারিখ", "পরবর্তী প্রিমিয়াম জমার তারিখ")
        val adjInst = receipt?.adjustedInstallments?.takeIf { it.isNotBlank() }
            ?: firstVal("সমন্বিত কিস্তির সংখ্যা", "পরিশোধিত কিস্তি সংখ্যা").ifBlank { if (rawOrNo.isNotBlank()) "1" else "" }
        val totPrem = receipt?.totalPremium?.takeIf { it.isNotBlank() } ?: premRate
        val lateFee = receipt?.lateFee?.takeIf { it.isNotBlank() }.orEmpty()
        val otherFee = receipt?.otherFee?.takeIf { it.isNotBlank() }.orEmpty()
        val grandTot = receipt?.grandTotal?.takeIf { it.isNotBlank() } ?: receipt?.amount?.takeIf { it.isNotBlank() } ?: totPrem

        val words = amountToBengaliWords(grandTot).let { if (it.isNotBlank()) "($it)" else "" }
        val qrContent = receipt?.qrPayload?.takeIf { it.isNotBlank() }
            ?: receipt?.actionHref?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: "Policy:$rawPolicyNo|OR:$rawOrNo|Date:$rawDate|Amount:$grandTot"

        // Preserve any non-standard receipt fields (e.g., "পেমেন্ট মাধ্যম: bKash", bank/cheque info)
        val standardReceiptLabels = setOf(
            "অফিস", "পলিসি নাম্বার", "রিসিপ্ট নাম্বার", "তারিখ", "কিস্তির নং",
            "পলিসিহোল্ডারের নাম", "ঠিকানা", "ঝুঁকির তারিখ", "তালিকা ও মেয়াদ", "প্রদেয় তারিখ",
            "বীমা অঙ্ক", "কিস্তির পদ্ধতি", "প্রিমিয়াম পরিমাণ", "পরবর্তী প্রদেয় তারিখ",
            "সমন্বিত কিস্তির সংখ্যা", "সর্বমোট"
        )
        val extraFields = recFields.filter { f ->
            standardReceiptLabels.none { std -> f.label.equals(std, ignoreCase = true) }
        }

        return ResolvedReceiptData(
            companyName = resolvedCompanyName,
            companyEmail = email,
            companyWeb = web,
            companyLogoUrl = receipt?.companyLogoUrl.orEmpty(),
            isGuardian = isGuardian,
            serialNoBn = toBengaliDigits(rawSerial),
            officeName = office,
            policyNoBn = toBengaliDigits(rawPolicyNo),
            orNoBn = toBengaliDigits(rawOrNo),
            dateBn = formatDateDdMmYyyyBn(rawDate),
            installmentNoBn = toBengaliDigits(installment),
            holderName = holder,
            holderAddress = address,
            riskDateBn = formatDateDdMmYyyyBn(riskDate),
            planAndTermBn = toBengaliDigits(planTerm),
            dueDateBn = formatDateDdMmYyyyBn(dueDate),
            sumAssuredBn = if (sumAssured.isNotBlank()) formatAmountBn(sumAssured) else "",
            paymentModeBn = if (mode.isNotBlank()) formatModeBn(mode) else "",
            premiumAmountBn = if (premRate.isNotBlank()) formatAmountBn(premRate) else "",
            bmPrNoBn = toBengaliDigits(bmPr),
            nextDueDateBn = formatDateDdMmYyyyBn(nextDue),
            adjustedInstallmentsBn = toBengaliDigits(adjInst),
            totalPremiumBn = if (totPrem.isNotBlank()) formatAmountBn(totPrem) else "",
            lateFeeBn = if ((parseNumericAmount(lateFee) ?: 0.0) > 0.0) formatAmountBn(lateFee) else "",
            otherFeeBn = if ((parseNumericAmount(otherFee) ?: 0.0) > 0.0) formatAmountBn(otherFee) else "",
            grandTotalBn = if (grandTot.isNotBlank()) formatAmountBn(grandTot) else "",
            amountInWordsBn = words,
            qrPayload = qrContent,
            extraFields = extraFields
        )
    }
}

object QrCodeRenderer {
    fun generateQrBitmap(payload: String, sizePx: Int = 260): Bitmap? {
        if (payload.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 0,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }.getOrNull()
    }
}
