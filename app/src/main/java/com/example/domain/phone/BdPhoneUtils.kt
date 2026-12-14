package com.example.domain.phone

import com.example.domain.time.BangladeshTime

object BdPhoneUtils {

    /**
     * Normalizes any Bangladeshi mobile number input (including Bengali digits, spaces, dashes, +88, +880, 880)
     * into the canonical 11-digit local number starting with "01" (e.g. "01800000000").
     */
    fun normalize(raw: String): String {
        val asciiDigits = BangladeshTime.toEnglishDigits(raw).filter { it.isDigit() }
        val withoutCountry = when {
            asciiDigits.startsWith("8801") && asciiDigits.length >= 13 -> asciiDigits.substring(2)
            asciiDigits.startsWith("880") && asciiDigits.length >= 13 -> asciiDigits.substring(2)
            asciiDigits.startsWith("88") && asciiDigits.length >= 13 -> asciiDigits.substring(2)
            asciiDigits.startsWith("1") && asciiDigits.length == 10 -> "0$asciiDigits"
            else -> asciiDigits
        }
        return withoutCountry
    }

    fun isValidBdMobile(raw: String): Boolean {
        val norm = normalize(raw)
        return norm.length == 11 && norm.startsWith("01")
    }

    /**
     * Auto-formats mobile number input as the user types:
     * - Strips non-digits (preserving optional leading '+' only if user is typing +88...)
     * - Automatically inserts '-' after the first 5 local digits once a 6th digit is typed: 01800-000000
     * - Uses Bengali digits for display when displayBengali is true.
     */
    fun formatTypingInput(raw: String, displayBengali: Boolean = true): String {
        val ascii = BangladeshTime.toEnglishDigits(raw)
        val hasPlus = ascii.trimStart().startsWith("+")
        val digitsOnly = ascii.filter { it.isDigit() }

        val formattedAscii = if (hasPlus) {
            // Preserve +88 prefix while still inserting hyphen after 5 digits of the 01xxx number
            val trimmed = digitsOnly.take(13)
            if (trimmed.startsWith("88") && trimmed.length > 7) {
                val cc = trimmed.substring(0, 2)
                val local = trimmed.substring(2)
                val localFmt = if (local.length >= 6) "${local.substring(0, 5)}-${local.substring(5)}" else local
                "+$cc$localFmt"
            } else {
                "+$trimmed"
            }
        } else {
            val local = digitsOnly.take(11)
            if (local.length >= 6) {
                "${local.substring(0, 5)}-${local.substring(5)}"
            } else {
                local
            }
        }

        return if (displayBengali) BangladeshTime.toBengaliDigits(formattedAscii) else formattedAscii
    }

    /**
     * Strict Bangladeshi mobile input formatter:
     * - First digit MUST be '0', second digit MUST be '1' (no other prefix allowed).
     * - Handles pasting +8801... / 8801... by stripping country code to 01...
     * - Caps at exactly 11 digits and inserts '-' strictly after 5th digit once 6th digit arrives: ০১XXX-XXXXXX.
     */
    fun formatStrictTypingInput(raw: String, displayBengali: Boolean = true): String {
        val ascii = BangladeshTime.toEnglishDigits(raw)
        var digits = ascii.filter { it.isDigit() }
        if (digits.startsWith("8801")) {
            digits = digits.substring(2)
        } else if (digits.startsWith("88") && digits.length >= 13 && digits[2] == '0' && digits[3] == '1') {
            digits = digits.substring(2)
        }

        val valid = StringBuilder()
        for (ch in digits) {
            when (valid.length) {
                0 -> if (ch == '0') valid.append(ch)
                1 -> if (ch == '1') valid.append(ch)
                in 2..10 -> valid.append(ch)
                else -> break
            }
        }
        val local = valid.toString()
        val hyphenated = if (local.length >= 6) {
            "${local.substring(0, 5)}-${local.substring(5)}"
        } else {
            local
        }
        return if (displayBengali) BangladeshTime.toBengaliDigits(hyphenated) else hyphenated
    }

    fun formatDisplay(raw: String, displayBengali: Boolean = true): String {
        val norm = normalize(raw)
        val fmt = if (norm.length >= 6) {
            "${norm.substring(0, 5)}-${norm.substring(5)}"
        } else {
            norm
        }
        return if (displayBengali) BangladeshTime.toBengaliDigits(fmt) else fmt
    }

    fun matchesSearch(prospectPhones: List<String>, query: String): Boolean {
        val normQuery = normalize(query)
        val digitsQuery = BangladeshTime.toEnglishDigits(query).filter { it.isDigit() }
        if (digitsQuery.isEmpty()) return false
        return prospectPhones.any { phone ->
            val normPhone = normalize(phone)
            normPhone.contains(digitsQuery) || (normQuery.isNotEmpty() && normPhone.contains(normQuery))
        }
    }

    /**
     * Checks script of a name string:
     * Returns true if it contains Bengali Unicode letters (U+0980..U+09FF).
     */
    fun containsBengaliScript(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }

    fun containsLatinScript(text: String): Boolean =
        text.any { it in 'A'..'Z' || it in 'a'..'z' }

    enum class ScriptType { BENGALI, ENGLISH, MIXED, EMPTY }

    fun detectScript(text: String): ScriptType {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ScriptType.EMPTY
        val hasBn = containsBengaliScript(trimmed)
        val hasEn = containsLatinScript(trimmed)
        return when {
            hasBn && hasEn -> ScriptType.MIXED
            hasBn -> ScriptType.BENGALI
            hasEn -> ScriptType.ENGLISH
            else -> ScriptType.EMPTY
        }
    }

    /**
     * Enforces the dual-language name field rule:
     * - Both cannot be in the same language (if field 1 is Bangla, field 2 must be English; if field 1 is English, field 2 must be Bangla).
     * - Neither field can mix Bangla and English scripts.
     * - At least one field must be non-blank.
     */
    fun validateDualNames(first: String, second: String): String? {
        val s1 = detectScript(first)
        val s2 = detectScript(second)
        if (s1 == ScriptType.MIXED || s2 == ScriptType.MIXED) {
            return "একটি ঘরে কেবল একটি ভাষা (বাংলা অথবা ইংরেজি) ব্যবহার করুন"
        }
        if (first.isBlank() && second.isBlank()) {
            return "নাম অবশ্যই লিখতে হবে"
        }
        if (first.isNotBlank() && second.isNotBlank()) {
            if (s1 == s2 && s1 != ScriptType.EMPTY) {
                return "দুটি ঘরে একই ভাষায় লেখা যাবে না; একটি বাংলা ও অন্যটি ইংরেজি হতে হবে"
            }
        }
        return null
    }
}
