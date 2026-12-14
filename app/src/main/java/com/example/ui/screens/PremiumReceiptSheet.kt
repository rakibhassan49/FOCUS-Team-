package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.policy.BengaliReceiptFormatter
import com.example.domain.policy.PolicyReceiptDetail
import com.example.domain.policy.PolicySearchResult
import com.example.domain.policy.QrCodeRenderer

private val ReceiptBorderColor = Color(0xFF2B2B2B)
private val ReceiptRedNotice = Color(0xFFC51D1D)
private val ReceiptBannerGray = Color(0xFFDDDDDD)
private val ReceiptMutedGray = Color(0xFF707070)

@Composable
fun PremiumReceiptSheet(
    receipt: PolicyReceiptDetail,
    policyResult: PolicySearchResult?,
    modifier: Modifier = Modifier
) {
    val resolved = remember(receipt, policyResult) {
        val baseResult = policyResult ?: PolicySearchResult(
            companyNameBn = receipt.companyName.ifBlank { "গার্ডিয়ান লাইফ ইন্স্যুরেন্স লিমিটেড" },
            companyNameEn = receipt.companyName.ifBlank { "Guardian Life Insurance Limited" },
            policyNumber = receipt.policyNumber,
            dobIso = "",
            holderName = receipt.holderName,
            policyStatus = "",
            fields = emptyList()
        )
        BengaliReceiptFormatter.resolveReceiptData(receipt = receipt, result = baseResult)
    }

    val qrBitmap = remember(resolved.qrPayload) {
        QrCodeRenderer.generateQrBitmap(resolved.qrPayload, sizePx = 220)?.asImageBitmap()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("premium_receipt_sheet"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Company Header Logo & Email/Web
        if (resolved.isGuardian) {
            Image(
                painter = painterResource(id = R.drawable.ic_guardian_receipt_logo),
                contentDescription = resolved.companyName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(44.dp)
            )
        } else if (resolved.companyLogoUrl.startsWith("https://", ignoreCase = true)) {
            AsyncImage(
                model = resolved.companyLogoUrl,
                contentDescription = resolved.companyName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(44.dp)
            )
        } else {
            Text(
                text = resolved.companyName,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Email: ${resolved.companyEmail} Web: ${resolved.companyWeb}",
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            color = Color(0xFF1A1A1A),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        // 2. Main Outer Border Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.1.dp, ReceiptBorderColor)
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Text(
                text = "প্রিমিয়াম রশিদ",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF111111),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Metadata Block + Top-Right QR Code
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    ReceiptMetaLine(label = "সিরিয়াল নং", value = resolved.serialNoBn)
                    ReceiptMetaLine(label = "অফিস", value = resolved.officeName)
                    ReceiptMetaLine(label = "পলিসি নং", value = resolved.policyNoBn)
                    ReceiptMetaLine(label = "ও. আর নং", value = resolved.orNoBn)
                    ReceiptMetaLine(label = "তারিখ", value = resolved.dateBn)
                    ReceiptMetaLine(label = "কিস্তির নং", value = resolved.installmentNoBn)
                }

                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "রশিদ QR কোড",
                        modifier = Modifier
                            .size(56.dp)
                            .padding(top = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. 4-Column Structured Table (Name & Address spans 3 inner rows vertically)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.8.dp, ReceiptBorderColor)
            ) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    ReceiptTableCell(
                        text = "বীমা গ্রহীতার নাম ও ঠিকানা",
                        fontWeight = FontWeight.Medium,
                        align = TextAlign.Center,
                        modifier = Modifier.weight(0.39f)
                    )
                    VerticalRule()
                    ReceiptTableCell(
                        text = "ঝুঁকির তারিখ",
                        fontWeight = FontWeight.Medium,
                        align = TextAlign.Center,
                        modifier = Modifier.weight(0.20f)
                    )
                    VerticalRule()
                    ReceiptTableCell(
                        text = "তালিকা ও মেয়াদ",
                        fontWeight = FontWeight.Medium,
                        align = TextAlign.Center,
                        modifier = Modifier.weight(0.20f)
                    )
                    VerticalRule()
                    ReceiptTableCell(
                        text = "প্রদেয় তারিখ",
                        fontWeight = FontWeight.Medium,
                        align = TextAlign.Center,
                        modifier = Modifier.weight(0.21f)
                    )
                }

                HorizontalDivider(thickness = 0.8.dp, color = ReceiptBorderColor)

                // Body Area (Left Name+Address spans 3 right rows)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    val holderCombined = buildString {
                        if (resolved.holderName.isNotBlank()) append(resolved.holderName)
                        if (resolved.holderAddress.isNotBlank()) {
                            if (isNotEmpty()) append('\n')
                            append(resolved.holderAddress)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.39f)
                            .fillMaxHeight()
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Text(
                            text = holderCombined,
                            fontSize = 8.5.sp,
                            lineHeight = 11.5.sp,
                            color = Color(0xFF111111)
                        )
                    }

                    VerticalRule()

                    // Right 3 columns x 3 stacked rows
                    Column(modifier = Modifier.weight(0.61f)) {
                        // Top Data Row: Risk Date | Plan & Term | Due Date
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            ReceiptTableCell(
                                text = resolved.riskDateBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = resolved.planAndTermBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = resolved.dueDateBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.21f)
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = ReceiptBorderColor)

                        // Sub-Header Row: বীমা অংক | কিস্তির পদ্ধতি | প্রিমিয়ার অংক
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            ReceiptTableCell(
                                text = "বীমা অংক",
                                fontWeight = FontWeight.Medium,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = "কিস্তির পদ্ধতি",
                                fontWeight = FontWeight.Medium,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = "প্রিমিয়ার অংক",
                                fontWeight = FontWeight.Medium,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.21f)
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = ReceiptBorderColor)

                        // Bottom Data Row: Sum Assured | Mode | Premium Amount
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            ReceiptTableCell(
                                text = resolved.sumAssuredBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = resolved.paymentModeBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.20f)
                            )
                            VerticalRule()
                            ReceiptTableCell(
                                text = resolved.premiumAmountBn,
                                align = TextAlign.Center,
                                modifier = Modifier.weight(0.21f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 4. 2-Column Footer Metadata
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(0.49f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ReceiptFooterRow(
                        label = "বি. এম/পি.আর নং",
                        value = resolved.bmPrNoBn,
                        alignValueEnd = false
                    )
                    ReceiptFooterRow(
                        label = "পরবর্তী প্রদেয় তারিখ",
                        value = resolved.nextDueDateBn,
                        alignValueEnd = false
                    )
                }

                Column(
                    modifier = Modifier.weight(0.51f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ReceiptFooterRow(
                        label = "সমন্বিত কিস্তির সংখ্যা",
                        value = resolved.adjustedInstallmentsBn,
                        alignValueEnd = true
                    )
                    ReceiptFooterRow(
                        label = "মোট প্রিমিয়াম",
                        value = resolved.totalPremiumBn,
                        alignValueEnd = true
                    )
                    if (resolved.lateFeeBn.isNotBlank()) {
                        ReceiptFooterRow(
                            label = "বিলম্ব মাশুল",
                            value = resolved.lateFeeBn,
                            alignValueEnd = true
                        )
                    }
                    if (resolved.otherFeeBn.isNotBlank()) {
                        ReceiptFooterRow(
                            label = "অন্যান্য",
                            value = resolved.otherFeeBn,
                            alignValueEnd = true
                        )
                    }
                    ReceiptFooterRow(
                        label = "সর্বমোট",
                        value = resolved.grandTotalBn,
                        alignValueEnd = true
                    )
                    if (resolved.amountInWordsBn.isNotBlank()) {
                        Text(
                            text = resolved.amountInWordsBn,
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp,
                            color = Color(0xFF111111),
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 5. Centered Red Lapse Warning Box
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .border(1.dp, Color(0xFF111111))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "ন্যূনতম দুই (০২) বছরের প্রিমিয়াম প্রদান না করলে\nপলিসি তামাদি হয়ে যায়।।",
                    fontSize = 8.5.sp,
                    lineHeight = 12.sp,
                    color = ReceiptRedNotice,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 6. Computer-generated disclaimer
            Text(
                text = "This RECEIPT is computer generated, authorized signature is not required.",
                fontSize = 8.sp,
                lineHeight = 10.sp,
                color = ReceiptMutedGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 7. Full-width gray cheque realization banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ReceiptBannerGray)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "নগদ ব্যতীত অন্য কোন মাধ্যমে প্রিমিয়াম গৃহীত হলে তা নগদায়ন সাপেক্ষে এই রসিদ কার্যকর হবে।",
                    fontSize = 7.8.sp,
                    lineHeight = 10.5.sp,
                    color = Color(0xFF1E1E1E),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 8. Bottom Red Helpline Notice outside main border
        Text(
            text = "*বিশেষ দ্রষ্টব্য: বীমা সম্পর্কিত অভিযোগ থাকলে কল করুন ১৬১৩০ নম্বরে।",
            fontSize = 8.sp,
            lineHeight = 11.sp,
            color = ReceiptRedNotice,
            modifier = Modifier.fillMaxWidth()
        )

        // 9. Extra non-standard receipt fields (if insurer returns e.g. Payment Method: bKash)
        if (resolved.extraFields.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFF5F7FA),
                border = BorderStroke(0.8.dp, Color(0xFFD5DCE6)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    resolved.extraFields.forEach { ef ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = ef.label,
                                fontSize = 10.sp,
                                color = Color(0xFF555E6B)
                            )
                            Text(
                                text = ef.value,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF141824)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptMetaLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            color = Color(0xFF111111),
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = ": ",
            fontSize = 9.sp,
            lineHeight = 12.sp,
            color = Color(0xFF111111)
        )
        Text(
            text = value,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            color = Color(0xFF111111),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReceiptFooterRow(
    label: String,
    value: String,
    alignValueEnd: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 8.5.sp,
            lineHeight = 11.5.sp,
            color = Color(0xFF111111),
            modifier = Modifier.weight(0.52f)
        )
        Text(
            text = " : ",
            fontSize = 8.5.sp,
            lineHeight = 11.5.sp,
            color = Color(0xFF111111)
        )
        Text(
            text = value,
            fontSize = 8.5.sp,
            lineHeight = 11.5.sp,
            color = Color(0xFF111111),
            textAlign = if (alignValueEnd) TextAlign.End else TextAlign.Start,
            modifier = Modifier.weight(0.42f)
        )
    }
}

@Composable
private fun ReceiptTableCell(
    text: String,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Center
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 3.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 8.5.sp,
            lineHeight = 11.sp,
            fontWeight = fontWeight,
            color = Color(0xFF111111),
            textAlign = align
        )
    }
}

@Composable
private fun VerticalRule() {
    Box(
        modifier = Modifier
            .width(0.8.dp)
            .fillMaxHeight()
            .background(ReceiptBorderColor)
    )
}
