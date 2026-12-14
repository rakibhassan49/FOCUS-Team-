package com.example.domain.inventory

import com.example.domain.time.BangladeshTime

object SerialParser {

    /**
     * Parses serial numbers entered either as a range (e.g. "1000-1010") or comma-separated (e.g. "1000, 1002, 1005")
     * or mixed (e.g. "1000-1003, 1010"). Supports Bengali and English digits.
     * Note: Filters strictly to valid numeric tokens and returns distinct ordered serials.
     */
    fun parseSerials(rawInput: String): List<String> {
        val ascii = BangladeshTime.toEnglishDigits(rawInput).trim()
        if (ascii.isEmpty()) return emptyList()

        val result = linkedSetOf<String>()
        val parts = ascii.split(",", "\n", " ")
        for (part in parts) {
            val token = part.trim()
            if (token.isEmpty()) continue
            if (token.contains("-")) {
                val bounds = token.split("-")
                if (bounds.size == 2) {
                    val startStr = bounds[0].filter { it.isDigit() }
                    val endStr = bounds[1].filter { it.isDigit() }
                    val start = startStr.toLongOrNull()
                    val end = endStr.toLongOrNull()
                    if (start != null && end != null && end >= start && (end - start) <= 500) {
                        for (num in start..end) {
                            result.add(num.toString())
                        }
                    }
                }
            } else {
                val digits = token.filter { it.isDigit() }
                if (digits.isNotEmpty()) {
                    result.add(digits)
                }
            }
        }
        return result.toList()
    }

    fun sanitizeDigitsOnlyInput(raw: String): String {
        val ascii = BangladeshTime.toEnglishDigits(raw)
        return ascii.filter { it.isDigit() || it == '-' || it == ',' || it == ' ' }
    }
}

data class DistributionBalanceItem(
    val distributionId: String,
    val itemName: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val remainingAmount: Double
)

data class PaymentAllocationResult(
    val distributionId: String,
    val itemName: String,
    val appliedAmount: Double,
    val newPaidAmount: Double,
    val newRemainingAmount: Double
)

object InventoryPaymentAllocator {

    /**
     * Allocates a payment amount across unpaid distributed files by paying the file with the
     * SMALLEST remaining balance first ("সবচাইতে কম মূল্য বাকি আছে যেই ফাইলে তা আগে পরিশোধ হবে").
     *
     * Example: Files with balances 300, 500, 200; payment 450 ->
     * 200 file paid in full (200 applied, 0 remaining),
     * 300 file partially paid (250 applied, 50 remaining).
     */
    fun allocateLowestRemainingFirst(
        unpaidFiles: List<DistributionBalanceItem>,
        paymentAmount: Double
    ): Pair<List<PaymentAllocationResult>, Double> {
        var remainingPayment = paymentAmount.coerceAtLeast(0.0)
        val sorted = unpaidFiles
            .filter { it.remainingAmount > 0.0 }
            .sortedBy { it.remainingAmount }

        val allocations = mutableListOf<PaymentAllocationResult>()
        for (file in sorted) {
            if (remainingPayment <= 0.0) break
            val applied = minOf(remainingPayment, file.remainingAmount)
            val newPaid = file.paidAmount + applied
            val newRemaining = (file.remainingAmount - applied).coerceAtLeast(0.0)
            remainingPayment -= applied
            allocations.add(
                PaymentAllocationResult(
                    distributionId = file.distributionId,
                    itemName = file.itemName,
                    appliedAmount = applied,
                    newPaidAmount = newPaid,
                    newRemainingAmount = newRemaining
                )
            )
        }
        return allocations to remainingPayment
    }
}
