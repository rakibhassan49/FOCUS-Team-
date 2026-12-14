package com.example.domain.policy

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.R
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class SavedJpegResult(
    val fileName: String,
    val displayPath: String,
    val uri: Uri?,
    val widthPx: Int,
    val heightPx: Int
)

/**
 * Renders IDRA policy summaries and exact Guardian/IDRA Premium Receipts ("প্রিমিয়াম রশিদ")
 * into crisp Landscape JPEG documents (width strictly greater than height) and saves them
 * to the device Downloads/FOCUS directory without requiring legacy storage permissions.
 */
object PolicyJpegExporter {

    private const val COLOR_INDIGO = 0xFF4F46E5.toInt()
    private const val COLOR_PURPLE = 0xFF6D28D9.toInt()
    private const val COLOR_GREEN = 0xFF16A34A.toInt()
    private const val COLOR_BG = 0xFFF6F7FB.toInt()
    private const val COLOR_SURFACE = 0xFFFFFFFF.toInt()
    private const val COLOR_SURFACE_ALT = 0xFFEEF1F8.toInt()
    private const val COLOR_BORDER = 0xFFDCE1EE.toInt()
    private const val COLOR_TEXT_PRIMARY = 0xFF141824.toInt()
    private const val COLOR_TEXT_MUTED = 0xFF5D667D.toInt()

    // Official Receipt Palette matching IDRA / Guardian প্রিমিয়াম রশিদ
    private const val RECEIPT_BORDER = 0xFF2B2B2B.toInt()
    private const val RECEIPT_TEXT = 0xFF111111.toInt()
    private const val RECEIPT_MUTED = 0xFF707070.toInt()
    private const val RECEIPT_RED = 0xFFC51D1D.toInt()
    private const val RECEIPT_BANNER_GRAY = 0xFFDDDDDD.toInt()
    private const val GUARDIAN_ORANGE = 0xFFEA6E20.toInt()

    suspend fun exportPolicyJpeg(
        context: Context,
        result: PolicySearchResult
    ): Result<SavedJpegResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderLandscapePolicyBitmap(result = result, paymentOnly = false, context = context)
            val safeNo = sanitizeFilePart(result.policyNumber.ifBlank { "policy" })
            val fileName = "FOCUS_Policy_${safeNo}_${System.currentTimeMillis() / 1000L}.jpg"
            saveBitmapAsJpeg(context, bitmap, fileName)
        }
    }

    suspend fun exportPaymentJpeg(
        context: Context,
        result: PolicySearchResult
    ): Result<SavedJpegResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(result.hasPaymentInfo) { "কোনো পেমেন্ট তথ্য পাওয়া যায়নি" }
            val receipt = pickPrimaryReceipt(result)
            val bitmap = renderLandscapePolicyBitmap(
                result = result,
                paymentOnly = true,
                context = context,
                specificReceipt = receipt
            )
            val safeNo = sanitizeFilePart(result.policyNumber.ifBlank { "policy" })
            val fileName = "FOCUS_Payment_${safeNo}_${System.currentTimeMillis() / 1000L}.jpg"
            saveBitmapAsJpeg(context, bitmap, fileName)
        }
    }

    suspend fun exportReceiptJpeg(
        context: Context,
        result: PolicySearchResult,
        receipt: PolicyReceiptDetail
    ): Result<SavedJpegResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderLandscapePolicyBitmap(
                result = result,
                paymentOnly = true,
                context = context,
                specificReceipt = receipt
            )
            val safeNo = sanitizeFilePart(receipt.policyNumber.ifBlank { result.policyNumber.ifBlank { "receipt" } })
            val safeOr = sanitizeFilePart(receipt.orNumber.ifBlank { receipt.receiptNumber })
            val suffix = if (safeOr.isNotBlank() && safeOr != "policy") "_$safeOr" else ""
            val fileName = "FOCUS_Receipt_${safeNo}${suffix}_${System.currentTimeMillis() / 1000L}.jpg"
            saveBitmapAsJpeg(context, bitmap, fileName)
        }
    }

    internal fun renderLandscapePolicyBitmap(
        result: PolicySearchResult,
        paymentOnly: Boolean,
        context: Context? = null,
        specificReceipt: PolicyReceiptDetail? = null
    ): Bitmap {
        if (paymentOnly) {
            val chosen = specificReceipt ?: pickPrimaryReceipt(result)
            return renderOfficialReceiptBitmap(
                result = result,
                receipt = chosen,
                context = context
            )
        }
        return renderPolicySummaryBitmap(result = result)
    }

    private fun pickPrimaryReceipt(result: PolicySearchResult): PolicyReceiptDetail? {
        val allDetails = result.paymentTables.flatMap { it.receiptDetails }
        return allDetails.firstOrNull { it.hasStructuredReceipt }
            ?: allDetails.firstOrNull { it.hasDetails }
            ?: allDetails.firstOrNull()
    }

    private fun renderOfficialReceiptBitmap(
        result: PolicySearchResult,
        receipt: PolicyReceiptDetail?,
        context: Context?
    ): Bitmap {
        val resolved = BengaliReceiptFormatter.resolveReceiptData(receipt = receipt, result = result)

        val marginH = 64f
        val marginTop = 36f
        val marginBottom = 40f
        val baseWidth = 1800
        val outerWidth = baseWidth - marginH * 2f

        val logoHeight = if (resolved.isGuardian) 128f else 54f
        val emailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val tableHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val redNoticePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_RED
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val disclaimerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_MUTED
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bannerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E1E1E.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val helplinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_RED
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val innerPad = 32f
        val innerWidth = outerWidth - innerPad * 2f

        // Pre-measure multi-line sections to determine exact height cleanly
        val holderCombined = buildString {
            if (resolved.holderName.isNotBlank()) append(resolved.holderName)
            if (resolved.holderAddress.isNotBlank()) {
                if (isNotEmpty()) append('\n')
                append(resolved.holderAddress)
            }
        }
        val col1W = innerWidth * 0.39f
        val holderLayout = createStaticLayout(
            text = holderCombined.ifBlank { "-" },
            paint = tableCellPaint,
            width = (col1W - 28f).toInt().coerceAtLeast(120)
        )

        val metaBlockHeight = maxOf(6f * 36f, 200f)
        val tableHeaderH = 54f
        val subRowH = 52f
        val bodyBlockH = maxOf(subRowH * 3f, holderLayout.height + 28f)
        val extraFooterRows = (if (resolved.lateFeeBn.isNotBlank()) 1 else 0) +
            (if (resolved.otherFeeBn.isNotBlank()) 1 else 0)
        val footerMetaH = ((3 + extraFooterRows) * 38f) +
            (if (resolved.amountInWordsBn.isNotBlank()) 44f else 10f)

        val redBoxH = 88f
        val disclaimerH = 38f
        val bannerH = 50f
        val outerBoxHeight = 28f + 44f + 12f + metaBlockHeight + 18f +
            tableHeaderH + bodyBlockH + 22f + footerMetaH + 22f +
            redBoxH + 34f + disclaimerH + 14f + bannerH + 24f

        val extraFieldsHeight = if (resolved.extraFields.isNotEmpty()) {
            20f + (resolved.extraFields.size * 34f) + 28f
        } else 0f

        val neededHeight = (marginTop + logoHeight + 14f + 32f + 18f +
            outerBoxHeight + 18f + 32f + extraFieldsHeight + marginBottom).toInt()
        val finalHeight = maxOf(neededHeight, 1120)
        // Enforce Landscape strictly (width > height matching reference screenshots)
        val finalWidth = maxOf(baseWidth, finalHeight + 360)

        val bitmap = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val centerX = finalWidth / 2f
        val scaledOuterLeft = marginH
        val scaledOuterRight = finalWidth - marginH
        val scaledInnerLeft = scaledOuterLeft + innerPad
        val scaledInnerRight = scaledOuterRight - innerPad
        val scaledInnerWidth = scaledInnerRight - scaledInnerLeft

        var y = marginTop

        // 1. Top Logo + Contact Line
        if (resolved.isGuardian) {
            val logoBmp = context?.let { ctx ->
                runCatching { BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_guardian_receipt_logo) }.getOrNull()
            }
            val logoSize = 124f
            val logoRect = RectF(centerX - logoSize / 2f, y, centerX + logoSize / 2f, y + logoSize)
            if (logoBmp != null) {
                canvas.drawBitmap(logoBmp, null, logoRect, null)
            } else {
                drawGuardianVectorLogoFallback(canvas, logoRect)
            }
            y += logoSize + 18f
        } else {
            canvas.drawText(resolved.companyName.ifBlank { "প্রিমিয়াম রশিদ" }, centerX, y + 36f, titlePaint)
            y += 54f
        }

        canvas.drawText("Email: ${resolved.companyEmail} Web: ${resolved.companyWeb}", centerX, y + 20f, emailPaint)
        y += 38f

        // 2. Main Outer Border Rectangle
        val boxTop = y
        val boxBottom = boxTop + outerBoxHeight
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        val thinRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        canvas.drawRect(scaledOuterLeft, boxTop, scaledOuterRight, boxBottom, borderPaint)

        y = boxTop + 44f
        canvas.drawText("প্রিমিয়াম রশিদ", centerX, y, titlePaint)
        y += 28f

        // 3. Top-Left 6 Metadata Lines + Top-Right QR Code
        val metaTop = y
        val metaLines = listOf(
            "সিরিয়াল নং" to resolved.serialNoBn,
            "অফিস" to resolved.officeName,
            "পলিসি নং" to resolved.policyNoBn,
            "ও. আর নং" to resolved.orNoBn,
            "তারিখ" to resolved.dateBn,
            "কিস্তির নং" to resolved.installmentNoBn
        )
        val colonX = scaledInnerLeft + 245f
        val valueX = colonX + 24f
        metaLines.forEachIndexed { idx, (lbl, v) ->
            val lineY = metaTop + 26f + idx * 36f
            canvas.drawText(lbl, scaledInnerLeft, lineY, metaPaint)
            canvas.drawText(":", colonX, lineY, metaPaint)
            if (v.isNotBlank()) {
                canvas.drawText(v, valueX, lineY, metaPaint)
            }
        }

        val qrSize = 198
        val qrBitmap = QrCodeRenderer.generateQrBitmap(resolved.qrPayload, qrSize)
        if (qrBitmap != null) {
            val qrRight = scaledInnerRight
            val qrLeft = qrRight - qrSize
            val qrTop = metaTop + 4f
            canvas.drawBitmap(
                qrBitmap,
                null,
                Rect(qrLeft.toInt(), qrTop.toInt(), qrRight.toInt(), (qrTop + qrSize).toInt()),
                null
            )
        }

        y = metaTop + metaBlockHeight + 18f

        // 4. 4-Column Structured Table with Rowspan Column 1
        val tableLeft = scaledInnerLeft
        val tableRight = scaledInnerRight
        val c1W = scaledInnerWidth * 0.39f
        val c2W = scaledInnerWidth * 0.20f
        val c3W = scaledInnerWidth * 0.20f
        val c4W = scaledInnerWidth - c1W - c2W - c3W

        val x1 = tableLeft
        val x2 = x1 + c1W
        val x3 = x2 + c2W
        val x4 = x3 + c3W
        val x5 = tableRight

        val tableTop = y
        val headerBottom = tableTop + tableHeaderH
        val subRow1Bottom = headerBottom + (bodyBlockH / 3f)
        val subRow2Bottom = headerBottom + (bodyBlockH * 2f / 3f)
        val tableBottom = headerBottom + bodyBlockH

        // Outer table rectangle & column rules
        canvas.drawRect(tableLeft, tableTop, tableRight, tableBottom, thinRulePaint)
        canvas.drawLine(x2, tableTop, x2, tableBottom, thinRulePaint)
        canvas.drawLine(x3, tableTop, x3, tableBottom, thinRulePaint)
        canvas.drawLine(x4, tableTop, x4, tableBottom, thinRulePaint)

        // Horizontal rules
        canvas.drawLine(tableLeft, headerBottom, tableRight, headerBottom, thinRulePaint)
        canvas.drawLine(x2, subRow1Bottom, tableRight, subRow1Bottom, thinRulePaint)
        canvas.drawLine(x2, subRow2Bottom, tableRight, subRow2Bottom, thinRulePaint)

        // Header labels
        drawCenteredTextInRect(canvas, "বীমা গ্রহীতার নাম ও ঠিকানা", x1, tableTop, x2, headerBottom, tableHeaderPaint)
        drawCenteredTextInRect(canvas, "ঝুঁকির তারিখ", x2, tableTop, x3, headerBottom, tableHeaderPaint)
        drawCenteredTextInRect(canvas, "তালিকা ও মেয়াদ", x3, tableTop, x4, headerBottom, tableHeaderPaint)
        drawCenteredTextInRect(canvas, "প্রদেয় তারিখ", x4, tableTop, x5, headerBottom, tableHeaderPaint)

        // Column 1 multiline Name + Address
        canvas.save()
        canvas.translate(x1 + 14f, headerBottom + 14f)
        holderLayout.draw(canvas)
        canvas.restore()

        // Subrow 1 data
        drawCenteredTextInRect(canvas, resolved.riskDateBn, x2, headerBottom, x3, subRow1Bottom, tableCellPaint)
        drawCenteredTextInRect(canvas, resolved.planAndTermBn, x3, headerBottom, x4, subRow1Bottom, tableCellPaint)
        drawCenteredTextInRect(canvas, resolved.dueDateBn, x4, headerBottom, x5, subRow1Bottom, tableCellPaint)

        // Subrow 2 sub-headers
        drawCenteredTextInRect(canvas, "বীমা অংক", x2, subRow1Bottom, x3, subRow2Bottom, tableHeaderPaint)
        drawCenteredTextInRect(canvas, "কিস্তির পদ্ধতি", x3, subRow1Bottom, x4, subRow2Bottom, tableHeaderPaint)
        drawCenteredTextInRect(canvas, "প্রিমিয়ার অংক", x4, subRow1Bottom, x5, subRow2Bottom, tableHeaderPaint)

        // Subrow 3 amounts
        drawCenteredTextInRect(canvas, resolved.sumAssuredBn, x2, subRow2Bottom, x3, tableBottom, tableCellPaint)
        drawCenteredTextInRect(canvas, resolved.paymentModeBn, x3, subRow2Bottom, x4, tableBottom, tableCellPaint)
        drawCenteredTextInRect(canvas, resolved.premiumAmountBn, x4, subRow2Bottom, x5, tableBottom, tableCellPaint)

        y = tableBottom + 22f

        // 5. 2-Column Footer Metadata
        val fLeftColonX = scaledInnerLeft + 275f
        val fLeftValX = fLeftColonX + 24f
        canvas.drawText("বি. এম/পি.আর নং", scaledInnerLeft, y + 26f, footerPaint)
        canvas.drawText(":", fLeftColonX, y + 26f, footerPaint)
        if (resolved.bmPrNoBn.isNotBlank()) {
            canvas.drawText(resolved.bmPrNoBn, fLeftValX, y + 26f, footerPaint)
        }
        canvas.drawText("পরবর্তী প্রদেয় তারিখ", scaledInnerLeft, y + 64f, footerPaint)
        canvas.drawText(":", fLeftColonX, y + 64f, footerPaint)
        if (resolved.nextDueDateBn.isNotBlank()) {
            canvas.drawText(resolved.nextDueDateBn, fLeftValX, y + 64f, footerPaint)
        }

        val rightColLabelX = scaledInnerLeft + scaledInnerWidth * 0.52f
        val rightColColonX = scaledInnerLeft + scaledInnerWidth * 0.77f
        val rightFooterPaintAlignEnd = TextPaint(footerPaint).apply { textAlign = Paint.Align.RIGHT }

        val rightItems = buildList {
            add("সমন্বিত কিস্তির সংখ্যা" to resolved.adjustedInstallmentsBn)
            add("মোট প্রিমিয়াম" to resolved.totalPremiumBn)
            if (resolved.lateFeeBn.isNotBlank()) add("বিলম্ব মাশুল" to resolved.lateFeeBn)
            if (resolved.otherFeeBn.isNotBlank()) add("অন্যান্য" to resolved.otherFeeBn)
            add("সর্বমোট" to resolved.grandTotalBn)
        }
        var ry = y + 26f
        rightItems.forEach { (lbl, v) ->
            canvas.drawText(lbl, rightColLabelX, ry, footerPaint)
            canvas.drawText(":", rightColColonX, ry, footerPaint)
            if (v.isNotBlank()) {
                canvas.drawText(v, scaledInnerRight, ry, rightFooterPaintAlignEnd)
            }
            ry += 38f
        }
        if (resolved.amountInWordsBn.isNotBlank()) {
            canvas.drawText(resolved.amountInWordsBn, scaledInnerRight, ry, rightFooterPaintAlignEnd)
            ry += 38f
        }

        y = maxOf(y + footerMetaH, ry) + 20f

        // 6. Centered Red Lapse Warning Box
        val noticeBoxW = 660f
        val noticeLeft = centerX - noticeBoxW / 2f
        val noticeRight = centerX + noticeBoxW / 2f
        val noticeTop = y
        val noticeBottom = noticeTop + redBoxH
        val noticeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RECEIPT_TEXT
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        canvas.drawRect(noticeLeft, noticeTop, noticeRight, noticeBottom, noticeBorderPaint)

        val redCenterPaint = TextPaint(redNoticePaint).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(
            "ন্যূনতম দুই (০২) বছরের প্রিমিয়াম প্রদান না করলে",
            centerX,
            noticeTop + 34f,
            redCenterPaint
        )
        canvas.drawText(
            "পলিসি তামাদি হয়ে যায়।।",
            centerX,
            noticeTop + 68f,
            redCenterPaint
        )

        y = noticeBottom + 36f

        // 7. Computer-Generated Disclaimer
        canvas.drawText(
            "This RECEIPT is computer generated, authorized signature is not required.",
            centerX,
            y + 22f,
            disclaimerPaint
        )
        y += disclaimerH + 14f

        // 8. Gray Cheque Realization Banner inside Box Bottom
        val bannerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RECEIPT_BANNER_GRAY }
        canvas.drawRect(scaledInnerLeft, y, scaledInnerRight, y + bannerH, bannerBg)
        canvas.drawText(
            "নগদ ব্যতীত অন্য কোন মাধ্যমে প্রিমিয়াম গৃহীত হলে তা নগদায়ন সাপেক্ষে এই রসিদ কার্যকর হবে।",
            centerX,
            y + 32f,
            bannerPaint
        )

        // 9. Red Helpline Notice outside bottom border
        val helplineY = boxBottom + 36f
        canvas.drawText(
            "*বিশেষ দ্রষ্টব্য: বীমা সম্পর্কিত অভিযোগ থাকলে কল করুন ১৬১৩০ নম্বরে।",
            scaledOuterLeft,
            helplineY,
            helplinePaint
        )

        // 10. Extra fields strip (only when insurer returned extra metadata like payment channel)
        if (resolved.extraFields.isNotEmpty()) {
            var ey = helplineY + 34f
            val extraPaint = TextPaint(metaPaint).apply { textSize = 21f; color = RECEIPT_MUTED }
            resolved.extraFields.forEach { ef ->
                canvas.drawText("${ef.label}: ${ef.value}", scaledOuterLeft, ey, extraPaint)
                ey += 30f
            }
        }

        return bitmap
    }

    private fun drawCenteredTextInRect(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        paint: TextPaint
    ) {
        if (text.isBlank()) return
        val maxW = (right - left - 16f).toInt().coerceAtLeast(40)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.0f)
            .setIncludePad(false)
            .build()
        val tx = left + (right - left - maxW) / 2f
        val ty = top + ((bottom - top) - layout.height) / 2f
        canvas.save()
        canvas.translate(tx, ty)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawGuardianVectorLogoFallback(canvas: Canvas, rect: RectF) {
        val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GUARDIAN_ORANGE }
        canvas.drawRect(rect, orangePaint)
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val cx = rect.centerX()
        val cy = rect.centerY() - rect.height() * 0.14f
        canvas.drawCircle(cx, cy, rect.width() * 0.22f, whitePaint)
        canvas.drawRect(
            cx - rect.width() * 0.04f,
            cy + rect.height() * 0.1f,
            cx + rect.width() * 0.04f,
            rect.bottom - rect.height() * 0.30f,
            whitePaint
        )
        val logoTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = rect.height() * 0.18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("গার্ডিয়ান", cx, rect.bottom - rect.height() * 0.10f, logoTextPaint)
    }

    private fun renderPolicySummaryBitmap(result: PolicySearchResult): Bitmap {
        val margin = 48f
        val baseWidth = 1800
        val contentWidth = baseWidth - margin * 2f

        val activeFields = result.fields
        val activeTables = if (result.hasPaymentInfo) result.paymentTables else emptyList()

        val headerHeight = 136f
        val summaryHeight = 108f
        val colGap = 28f
        val colWidth = (contentWidth - colGap) / 2f

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_PRIMARY
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val rowsCount = (activeFields.size + 1) / 2
        val fieldRowHeights = (0 until rowsCount).map { rowIdx ->
            val left = activeFields[rowIdx * 2]
            val right = activeFields.getOrNull(rowIdx * 2 + 1)
            val leftH = measureFieldCardHeight(left, colWidth, labelPaint, valuePaint)
            val rightH = right?.let { measureFieldCardHeight(it, colWidth, labelPaint, valuePaint) } ?: 0f
            maxOf(leftH, rightH, 74f)
        }
        val fieldsSectionHeight = if (activeFields.isNotEmpty()) {
            54f + fieldRowHeights.sum() + (fieldRowHeights.size * 14f)
        } else 0f

        val tablesSectionHeight = if (activeTables.isNotEmpty()) {
            activeTables.sumOf { tbl ->
                val shownRows = tbl.rows.take(18)
                (70 + 52 + (shownRows.size * 48) + 28)
            }.toFloat()
        } else 0f

        val footerHeight = 68f
        val neededHeight = (margin + headerHeight + 24f + summaryHeight + 24f +
            fieldsSectionHeight + tablesSectionHeight + footerHeight + margin).toInt()

        val finalHeight = maxOf(neededHeight, 980)
        val finalWidth = maxOf(baseWidth, finalHeight + 320)

        val bitmap = Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_BG)

        val scaleContentWidth = finalWidth - margin * 2f
        val scaledColWidth = (scaleContentWidth - colGap) / 2f

        // 1. Institution / Company Header Banner
        val headerRect = RectF(margin, margin, finalWidth - margin, margin + headerHeight)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                headerRect.left, headerRect.top, headerRect.right, headerRect.bottom,
                COLOR_INDIGO, COLOR_PURPLE, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(headerRect, 24f, 24f, headerPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 38f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8E7FF.toInt()
            textSize = 24f
        }
        canvas.drawText(
            result.companyNameBn.ifBlank { result.companyNameEn },
            headerRect.left + 32f,
            headerRect.top + 56f,
            titlePaint
        )
        canvas.drawText(
            result.companyNameEn.ifBlank { "IDRA Registered Life Insurer" },
            headerRect.left + 32f,
            headerRect.top + 96f,
            subHeaderPaint
        )

        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val badgeSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD8F6FB.toInt()
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("পলিসি তথ্য বিবরণী (Policy Info)", headerRect.right - 32f, headerRect.top + 54f, badgePaint)
        canvas.drawText("FOCUS • IDRA যাচাইকৃত", headerRect.right - 32f, headerRect.top + 94f, badgeSubPaint)

        var y = headerRect.bottom + 24f

        // 2. Policyholder Summary Card
        val summaryRect = RectF(margin, y, finalWidth - margin, y + summaryHeight)
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SURFACE }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(summaryRect, 20f, 20f, surfacePaint)
        canvas.drawRoundRect(summaryRect, 20f, 20f, borderPaint)

        val holderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_PRIMARY
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dobDisplay = if (result.dobIso.isNotBlank()) DobInputHelper.formatIsoToDobInput(result.dobIso) else "-"
        canvas.drawText(
            result.holderName.ifBlank { "পলিসি #${result.policyNumber}" },
            summaryRect.left + 28f,
            summaryRect.top + 46f,
            holderPaint
        )
        canvas.drawText(
            "পলিসি নাম্বার: ${result.policyNumber}   •   জন্ম তারিখ: $dobDisplay",
            summaryRect.left + 28f,
            summaryRect.top + 84f,
            labelPaint
        )

        if (result.policyStatus.isNotBlank()) {
            val statusPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_GREEN
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(
                "অবস্থা: ${result.policyStatus}",
                summaryRect.right - 28f,
                summaryRect.top + 64f,
                statusPaint
            )
        }

        y = summaryRect.bottom + 24f

        // 3. Landscape 2-Column Fields Section
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INDIGO
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        if (activeFields.isNotEmpty()) {
            canvas.drawText(
                "পলিসির বিস্তারিত তথ্য",
                margin,
                y + 30f,
                sectionTitlePaint
            )
            y += 48f

            val altPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SURFACE_ALT }
            for (rowIdx in 0 until rowsCount) {
                val left = activeFields[rowIdx * 2]
                val right = activeFields.getOrNull(rowIdx * 2 + 1)
                val rowH = fieldRowHeights[rowIdx]

                drawFieldBox(
                    canvas = canvas,
                    field = left,
                    rect = RectF(margin, y, margin + scaledColWidth, y + rowH),
                    bgPaint = if (rowIdx % 2 == 0) surfacePaint else altPaint,
                    borderPaint = borderPaint,
                    labelPaint = labelPaint,
                    valuePaint = valuePaint
                )
                if (right != null) {
                    val rightLeft = margin + scaledColWidth + colGap
                    drawFieldBox(
                        canvas = canvas,
                        field = right,
                        rect = RectF(rightLeft, y, rightLeft + scaledColWidth, y + rowH),
                        bgPaint = if (rowIdx % 2 == 0) surfacePaint else altPaint,
                        borderPaint = borderPaint,
                        labelPaint = labelPaint,
                        valuePaint = valuePaint
                    )
                }
                y += rowH + 14f
            }
        }

        // 4. Landscape Payment History Tables Section (only if present)
        if (activeTables.isNotEmpty()) {
            val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_INDIGO }
            val tableRowAltBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SURFACE_ALT }
            val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 23f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val tdPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 22f
            }

            activeTables.forEach { table ->
                y += 12f
                canvas.drawText(
                    table.title.ifBlank { "পেমেন্ট ও জমার তথ্য" },
                    margin,
                    y + 30f,
                    sectionTitlePaint
                )
                y += 48f

                val colCount = maxOf(table.headers.size, 1)
                val cellWidth = scaleContentWidth / colCount

                val hRect = RectF(margin, y, finalWidth - margin, y + 50f)
                canvas.drawRoundRect(hRect, 12f, 12f, tableHeaderBg)
                table.headers.forEachIndexed { idx, hText ->
                    val cx = margin + idx * cellWidth + 14f
                    canvas.drawText(
                        ellipsizeText(hText, thPaint, cellWidth - 24f),
                        cx,
                        y + 33f,
                        thPaint
                    )
                }
                y += 52f

                table.rows.take(18).forEachIndexed { rIdx, rowCells ->
                    val rRect = RectF(margin, y, finalWidth - margin, y + 46f)
                    canvas.drawRect(rRect, if (rIdx % 2 == 0) surfacePaint else tableRowAltBg)
                    canvas.drawRect(rRect, borderPaint)
                    for (cIdx in 0 until colCount) {
                        val rawCell = rowCells.getOrElse(cIdx) { "-" }
                        val cellText = if (IdraResultParser.isViewActionCell(rawCell)) {
                            val hasDet = table.receiptDetails.any { it.rowIndex == rIdx && it.hasDetails }
                            if (hasDet) "বিস্তারিত সংগৃহীত" else "ভিউ"
                        } else rawCell
                        val cx = margin + cIdx * cellWidth + 14f
                        canvas.drawText(
                            ellipsizeText(cellText, tdPaint, cellWidth - 24f),
                            cx,
                            y + 31f,
                            tdPaint
                        )
                    }
                    y += 46f
                }
                y += 16f
            }
        }

        // 5. Footer Timestamp (Bangladesh Time)
        val fetchedText = result.fetchedAtBdt.ifBlank { BangladeshTime.formatNowDateTimeBn() }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = 22f
        }
        canvas.drawText(
            "উৎস: IDRA কাস্টমার পোর্টাল (e-service.idra.org.bd)  •  তারিখ ও সময় (বাংলাদেশ): $fetchedText",
            margin,
            finalHeight - margin + 10f,
            footerPaint
        )

        return bitmap
    }

    private fun measureFieldCardHeight(
        field: PolicyDetailField,
        width: Float,
        labelPaint: TextPaint,
        valuePaint: TextPaint
    ): Float {
        val innerW = (width - 36f).toInt().coerceAtLeast(100)
        val lblLayout = createStaticLayout(field.label, labelPaint, innerW)
        val valLayout = createStaticLayout(field.value, valuePaint, innerW)
        return 24f + lblLayout.height + 6f + valLayout.height
    }

    private fun drawFieldBox(
        canvas: Canvas,
        field: PolicyDetailField,
        rect: RectF,
        bgPaint: Paint,
        borderPaint: Paint,
        labelPaint: TextPaint,
        valuePaint: TextPaint
    ) {
        canvas.drawRoundRect(rect, 14f, 14f, bgPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)
        val innerW = (rect.width() - 36f).toInt().coerceAtLeast(100)
        val lblLayout = createStaticLayout(field.label, labelPaint, innerW)
        val valLayout = createStaticLayout(field.value, valuePaint, innerW)

        canvas.save()
        canvas.translate(rect.left + 18f, rect.top + 12f)
        lblLayout.draw(canvas)
        canvas.translate(0f, lblLayout.height + 4f)
        valLayout.draw(canvas)
        canvas.restore()
    }

    private fun createStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.05f)
            .setIncludePad(false)
            .build()

    private fun ellipsizeText(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun saveBitmapAsJpeg(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): SavedJpegResult {
        val widthPx = bitmap.width
        val heightPx = bitmap.height

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FOCUS")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("ডাউনলোড ফোল্ডারে ফাইল তৈরি করা যায়নি")
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: throw IllegalStateException("JPEG সংরক্ষণ ব্যর্থ হয়েছে")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            return SavedJpegResult(
                fileName = fileName,
                displayPath = "Downloads/FOCUS/$fileName",
                uri = uri,
                widthPx = widthPx,
                heightPx = heightPx
            )
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "FOCUS"
            ).apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            return SavedJpegResult(
                fileName = fileName,
                displayPath = outFile.absolutePath,
                uri = Uri.fromFile(outFile),
                widthPx = widthPx,
                heightPx = heightPx
            )
        }
    }

    private fun sanitizeFilePart(raw: String): String =
        BangladeshTime.toEnglishDigits(raw)
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "policy" }
}
