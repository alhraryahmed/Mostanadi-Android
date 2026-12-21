package ly.mostanadi.app.data.ocr

import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.ExtractedField

/**
 * Pure Kotlin parser that classifies scanned/OCR text and extracts clean structured fields.
 * Zero Android dependencies so every rule is fast and thoroughly unit-testable.
 */
object DocumentParser {
    private val countryCodes = mapOf(
        "LBY" to "ليبيا",
        "TUN" to "تونس",
        "EGY" to "مصر",
        "MAR" to "المغرب",
        "DZA" to "الجزائر",
        "JOR" to "الأردن",
        "SDN" to "السودان",
        "TUR" to "تركيا",
        "ARE" to "الإمارات",
        "SAU" to "السعودية",
        "QAT" to "قطر",
        "GBR" to "المملكة المتحدة",
        "USA" to "الولايات المتحدة",
        "ITA" to "إيطاليا",
        "FRA" to "فرنسا",
        "DEU" to "ألمانيا",
        "MLT" to "مالطا"
    )

    fun parse(rawText: String, fileName: String = ""): Pair<DocumentCategory, List<ExtractedField>> {
        val text = latinDigits(rawText)
        val category = classify(text, fileName)
        val fields = extractFields(text)
        return category to fields
    }

    fun classify(rawText: String, fileName: String = ""): DocumentCategory {
        val combined = latinDigits("$fileName\n$rawText").lowercase()
        val hasMrzPassport = rawText.uppercase().lines()
            .map { it.replace(Regex("[^A-Z0-9<]"), "") }
            .any { it.startsWith("P<") && it.length >= 25 }

        return when {
            hasMrzPassport ||
                listOf("passport", "جواز السفر", "جواز سفر", "الباسبور", "state of libya passport").any { it in combined } ->
                DocumentCategory.PASSPORT

            listOf("رخصة قيادة", "رخصة سياقة", "driving license", "driver license", "رخصه قياده").any { it in combined } ->
                DocumentCategory.LICENSE

            listOf("شهادة ميلاد", "شهادة ولادة", "birth certificate", "سجل المواليد", "واقعة ميلاد").any { it in combined } ->
                DocumentCategory.BIRTH_CERT

            listOf("بطاقة شخصية", "الرقم الوطني", "إثبات شخصية", "هوية وطنية", "national id", "identity card").any { it in combined } ->
                DocumentCategory.IDENTITY

            listOf("عقد إيجار", "عقد ايجار", "عقد زواج", "عقد عمل", "عقد بيع", "اتفاقية", "contract", "agreement").any { it in combined } ->
                DocumentCategory.CONTRACT

            listOf("فاتورة", "إيصال", "ايصال", "المبلغ الإجمالي", "الإجمالي", "invoice", "receipt", "iban", "total amount").any { it in combined } ->
                DocumentCategory.FINANCIAL

            listOf("شهادة", "دبلوم", "بكالوريوس", "ماجستير", "تخرج", "السيرة الذاتية", "certificate", "degree", "transcript", "curriculum vitae").any { it in combined } ->
                DocumentCategory.CERTIFICATE

            else -> DocumentCategory.GENERAL
        }
    }

    fun extractFields(rawText: String): List<ExtractedField> {
        val source = latinDigits(rawText)
        val output = mutableListOf<ExtractedField>()

        fun add(
            label: String,
            value: String?,
            verified: Boolean = false,
            needsReview: Boolean = false,
            collapseAllSpaces: Boolean = false
        ) {
            val cleaned = cleanFieldValue(value, collapseAllSpaces) ?: return
            if (isNoise(cleaned)) return
            val existingIdx = output.indexOfFirst { it.label == label }
            if (existingIdx >= 0) {
                // Allow a verified MRZ value to upgrade an unverified one.
                if (verified && !output[existingIdx].verified) {
                    output[existingIdx] = ExtractedField(
                        label = label,
                        value = cleaned,
                        verified = true,
                        needsReview = false
                    )
                }
                return
            }
            output += ExtractedField(
                label = label,
                value = cleaned,
                verified = verified,
                needsReview = needsReview
            )
        }

        // 1. Parse TD3 Passport MRZ first (highest reliability with ICAO 9303 check digits).
        parseMrz(source)?.let { mrz ->
            add("رقم الجواز", mrz.passportNumber, verified = mrz.passportValid, needsReview = !mrz.passportValid, collapseAllSpaces = true)
            add("الاسم بالإنجليزية", mrz.fullName, verified = mrz.namesValid)
            add("الجنسية", mrz.nationality, verified = mrz.nationality != null)
            add("تاريخ الميلاد", mrz.birthDate, verified = mrz.birthDateValid, needsReview = !mrz.birthDateValid, collapseAllSpaces = true)
            add("الجنس", mrz.sex, verified = mrz.sex != null)
            add("تاريخ الانتهاء", mrz.expiryDate, verified = mrz.expiryDateValid, needsReview = !mrz.expiryDateValid, collapseAllSpaces = true)
            if (!mrz.nationalId.isNullOrBlank()) {
                add("الرقم الوطني", mrz.nationalId, verified = isValidLibyanNationalId(mrz.nationalId), collapseAllSpaces = true)
            }
        }

        // 2. Printed passport number fallback (never misclassify a 12-digit national ID).
        val passportMatch = Regex(
            "(?i)(?:passport\\s*(?:no\\.?|number|#)?|رقم\\s*(?:جواز\\s*السفر|الجواز)|جواز\\s*السفر|الباسبور)\\s*[:：#-]?\\s*([A-Z0-9][A-Z0-9 -]{4,12})"
        ).find(source)?.groupValues?.getOrNull(1)?.replace(Regex("[^A-Za-z0-9]"), "")
        if (passportMatch != null && passportMatch.length in 6..9 && passportMatch.any(Char::isDigit)) {
            add("رقم الجواز", passportMatch, verified = false, needsReview = true, collapseAllSpaces = true)
        }

        // 3. Explicit National ID label.
        val nidLabelMatch = Regex(
            "(?i)(?:national\\s*(?:id|number|no\\.?)|الرقم\\s*الوطني|رقم\\s*وطني|الرقم\\s*الشخصي)\\s*[:：#-]?\\s*([0-9][0-9 -]{7,16})"
        ).find(source)?.groupValues?.getOrNull(1)?.replace(Regex("[^0-9]"), "")
        if (nidLabelMatch != null && nidLabelMatch.length in 8..14) {
            val validLibyan = isValidLibyanNationalId(nidLabelMatch)
            add("الرقم الوطني", nidLabelMatch, verified = validLibyan, needsReview = !validLibyan, collapseAllSpaces = true)
        } else {
            // Standalone 12-digit Libyan National ID fallback when format strongly matches.
            Regex("\\b([12](?:19[2-9]\\d|20[0-2]\\d)\\d{7})\\b").find(source)?.groupValues?.getOrNull(1)?.let { nid ->
                if (isValidLibyanNationalId(nid)) {
                    add("الرقم الوطني", nid, verified = false, needsReview = true, collapseAllSpaces = true)
                }
            }
        }

        // 4. Names (keep spaces intact!).
        Regex("(?i)(?:full\\s*name|name|الاسم\\s*(?:الكامل|الرباعي|الثلاثي)?|الاسم)\\s*[:：-]\\s*([^\\n\\r]{3,70})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("الاسم", it) }

        // 5. Phone numbers (preserve +218 / local spacing neatly).
        val phoneRaw = Regex(
            "(?i)(?:phone|mobile|tel(?:ephone)?|رقم\\s*(?:الهاتف|التلفون|التليفون|الجوال|الموبايل)|الهاتف|التلفون|التليفون|الجوال|الموبايل)\\s*[:：#-]?\\s*([+0-9][0-9 ()-]{6,20})"
        ).find(source)?.groupValues?.getOrNull(1)
        if (phoneRaw != null) {
            add("رقم الهاتف", normalizePhone(phoneRaw), needsReview = false, collapseAllSpaces = true)
        } else {
            // Standalone Libyan mobile fallback (091/092/093/094/095 or +2189x).
            Regex("(?:\\+218|00218|0)\\s*9[1-5][0-9\\s-]{7,9}").find(source)?.value?.let { found ->
                add("رقم الهاتف", normalizePhone(found), needsReview = true, collapseAllSpaces = true)
            }
        }

        // 6. Email.
        Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").find(source)?.value?.let {
            add("البريد الإلكتروني", it, verified = true, collapseAllSpaces = true)
        }

        // 7. Address (preserve spaces and readable punctuation!).
        Regex("(?i)(?:address|عنوان\\s*السكن|مكان\\s*الإقامة|مكان\\s*الاقامة|العنوان)\\s*[:：-]\\s*([^\\n\\r]{3,90})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("العنوان", it) }

        // 8. Dates.
        Regex("(?i)(?:date\\s*of\\s*issue|issue\\s*date|تاريخ\\s*الإصدار|تاريخ\\s*الاصدار)\\s*[:：-]\\s*([^\\n\\r]{4,30})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("تاريخ الإصدار", normalizeDateText(it)) }

        Regex("(?i)(?:date\\s*of\\s*expiry|expiry\\s*date|valid\\s*until|تاريخ\\s*الانتهاء|تاريخ\\s*الإنتهاء|تاريخ\\s*الصلاحية)\\s*[:：-]\\s*([^\\n\\r]{4,30})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("تاريخ الانتهاء", normalizeDateText(it)) }

        Regex("(?i)(?:date\\s*of\\s*birth|birth\\s*date|d\\.?o\\.?b\\.?|تاريخ\\s*الميلاد)\\s*[:：-]\\s*([^\\n\\r]{4,30})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("تاريخ الميلاد", normalizeDateText(it)) }

        // 9. Libyan civil/work/license/financial fields.
        Regex("(?i)(?:place\\s*of\\s*birth|مكان\\s*الميلاد|محل\\s*الميلاد)\\s*[:：-]\\s*([^\\n\\r]{2,50})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("مكان الميلاد", it) }

        Regex("(?i)(?:nationality|الجنسية)\\s*[:：-]\\s*([^\\n\\r]{2,35})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("الجنسية", it) }

        Regex("(?i)(?:employee\\s*(?:id|no\\.?|number)|الرقم\\s*الوظيفي|رقم\\s*وظيفي|رقم\\s*الموظف)\\s*[:：#-]?\\s*([A-Za-z0-9-]{3,20})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("الرقم الوظيفي", it, collapseAllSpaces = true) }

        Regex("(?i)(?:رقم\\s*القيد|رقم\\s*كتيب\\s*العائلة|family\\s*book\\s*(?:no\\.?)?)\\s*[:：#-]?\\s*([0-9/-]{3,20})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("رقم القيد", it, collapseAllSpaces = true) }

        Regex("(?i)(?:license\\s*(?:no\\.?|number)|رقم\\s*الرخصة)\\s*[:：#-]?\\s*([A-Za-z0-9-]{4,20})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("رقم الرخصة", it, collapseAllSpaces = true) }

        Regex("(?i)(?:invoice\\s*(?:no\\.?|number|#)|رقم\\s*الفاتورة|رقم\\s*الإيصال)\\s*[:：#-]?\\s*([A-Za-z0-9/-]{3,25})")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("رقم الفاتورة", it, collapseAllSpaces = true) }

        Regex("(?i)(?:total\\s*amount|grand\\s*total|المبلغ\\s*الإجمالي|الإجمالي|الاجمالي|المبلغ)\\s*[:：-]\\s*([0-9.,]+\\s*(?:د\\.ل|LYD|دينار|USD|\\$|EUR|€)?)")
            .find(source)?.groupValues?.getOrNull(1)?.let { add("المبلغ الإجمالي", it, needsReview = true) }

        Regex("(?i)\\b([A-Z]{2}[0-9]{2}[A-Z0-9]{11,30})\\b").find(source.replace(" ", ""))?.value?.let { iban ->
            if (iban.startsWith("LY") && iban.length == 25 || iban.length in 18..34 && iban.take(2).all { it.isLetter() }) {
                add("رقم IBAN", iban, needsReview = true, collapseAllSpaces = true)
            }
        }

        return output
    }

    /** Returns true if input is a plausible 12-digit Libyan National ID. */
    fun isValidLibyanNationalId(raw: String): Boolean {
        val digits = raw.filter(Char::isDigit)
        if (digits.length != 12) return false
        val genderDigit = digits[0]
        if (genderDigit != '1' && genderDigit != '2') return false
        val year = digits.substring(1, 5).toIntOrNull() ?: return false
        return year in 1920..2030
    }

    fun latinDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            append(
                when (ch.code) {
                    in 0x0660..0x0669 -> ('0'.code + ch.code - 0x0660).toChar()
                    in 0x06F0..0x06F9 -> ('0'.code + ch.code - 0x06F0).toChar()
                    else -> ch
                }
            )
        }
    }

    private data class MrzResult(
        val passportNumber: String?,
        val passportValid: Boolean,
        val fullName: String?,
        val namesValid: Boolean,
        val nationality: String?,
        val birthDate: String?,
        val birthDateValid: Boolean,
        val sex: String?,
        val expiryDate: String?,
        val expiryDateValid: Boolean,
        val nationalId: String?
    )

    private fun parseMrz(text: String): MrzResult? {
        val lines = text.uppercase()
            .lineSequence()
            .map { it.replace(Regex("[^A-Z0-9<]"), "") }
            .filter { it.length >= 25 }
            .toList()

        for (i in lines.indices) {
            val line1 = lines[i]
            val isPassportHeader = line1.startsWith("P<") || (line1.startsWith("P") && line1.length >= 30 && line1.contains("<<"))
            val line2 = if (isPassportHeader && i + 1 < lines.size) lines[i + 1] else if (!isPassportHeader && line1.length >= 36 && line1.contains("LBY")) line1 else continue
            if (line2.length < 28) continue

            // Parse name from line 1 if available (positions 5..43)
            var fullName: String? = null
            var namesValid = false
            if (isPassportHeader && line1.length >= 12) {
                val nameSegment = line1.drop(5).trim('<')
                val parts = nameSegment.split("<<", limit = 2)
                if (parts.size == 2) {
                    val surname = parts[0].replace('<', ' ').replace(Regex("\\s+"), " ").trim()
                    val given = parts[1].replace('<', ' ').replace(Regex("\\s+"), " ").trim()
                    if (surname.isNotBlank() && given.isNotBlank()) {
                        fullName = "$given $surname"
                        namesValid = true
                    }
                }
            }

            // Passport number (pos 0..8) + check digit (pos 9)
            val rawPass = line2.substring(0, 9)
            val passCheck = fixDigitOcr(line2[9])
            val passportNumber = rawPass.replace("<", "").filter { it.isLetterOrDigit() }
                .takeIf { it.length in 6..9 && it.any(Char::isDigit) }
            val passportValid = passCheck.isDigit() && mrzCheckDigit(rawPass) == (passCheck - '0')

            // Nationality (pos 10..12)
            val natCode = if (line2.length >= 13) line2.substring(10, 13).replace("<", "") else ""
            val nationality = countryCodes[natCode] ?: natCode.takeIf { it.length == 3 }

            // Birth date YYMMDD (pos 13..18) + check digit (pos 19)
            val rawDob = if (line2.length >= 20) line2.substring(13, 19).map(::fixDigitOcr).joinToString("") else ""
            val dobCheck = if (line2.length >= 20) fixDigitOcr(line2[19]) else '?'
            val dobValid = rawDob.length == 6 && rawDob.all(Char::isDigit) && dobCheck.isDigit() && mrzCheckDigit(rawDob) == (dobCheck - '0')
            val birthDate = if (rawDob.length == 6 && rawDob.all(Char::isDigit)) formatMrzDate(rawDob, isExpiry = false) else null

            // Sex (pos 20)
            val sex = when (line2.getOrNull(20)) {
                'M' -> "ذكر"
                'F' -> "أنثى"
                else -> null
            }

            // Expiry date YYMMDD (pos 21..26) + check digit (pos 27)
            val rawExp = if (line2.length >= 28) line2.substring(21, 27).map(::fixDigitOcr).joinToString("") else ""
            val expCheck = if (line2.length >= 28) fixDigitOcr(line2[27]) else '?'
            val expValid = rawExp.length == 6 && rawExp.all(Char::isDigit) && expCheck.isDigit() && mrzCheckDigit(rawExp) == (expCheck - '0')
            val expiryDate = if (rawExp.length == 6 && rawExp.all(Char::isDigit)) formatMrzDate(rawExp, isExpiry = true) else null

            // Optional personal number (pos 28..41) - on Libyan passports often contains the 12-digit National ID.
            var nationalId: String? = null
            if (line2.length >= 40) {
                val optional = line2.substring(28, minOf(42, line2.length))
                    .replace("<", "")
                    .map(::fixDigitOcr)
                    .joinToString("")
                if (optional.length >= 12) {
                    val candidate = optional.take(12)
                    if (isValidLibyanNationalId(candidate)) {
                        nationalId = candidate
                    }
                }
            }

            if (passportNumber != null || birthDate != null || expiryDate != null) {
                return MrzResult(
                    passportNumber = passportNumber,
                    passportValid = passportValid,
                    fullName = fullName,
                    namesValid = namesValid,
                    nationality = nationality,
                    birthDate = birthDate,
                    birthDateValid = dobValid,
                    sex = sex,
                    expiryDate = expiryDate,
                    expiryDateValid = expValid,
                    nationalId = nationalId
                )
            }
        }
        return null
    }

    internal fun mrzCheckDigit(field: String): Int {
        val weights = intArrayOf(7, 3, 1)
        var sum = 0
        field.uppercase().forEachIndexed { index, ch ->
            val value = when {
                ch in '0'..'9' -> ch - '0'
                ch in 'A'..'Z' -> ch - 'A' + 10
                ch == '<' -> 0
                else -> 0
            }
            sum += value * weights[index % 3]
        }
        return sum % 10
    }

    private fun fixDigitOcr(ch: Char): Char = when (ch) {
        'O', 'Q', 'D' -> '0'
        'I', 'L' -> '1'
        'Z' -> '2'
        'S' -> '5'
        'G' -> '6'
        'B' -> '8'
        else -> ch
    }

    private fun formatMrzDate(yymmdd: String, isExpiry: Boolean): String? {
        val yy = yymmdd.substring(0, 2).toIntOrNull() ?: return null
        val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return null
        val dd = yymmdd.substring(4, 6).toIntOrNull() ?: return null
        if (mm !in 1..12 || dd !in 1..31) return null
        val year = if (isExpiry) 2000 + yy else if (yy > 30) 1900 + yy else 2000 + yy
        return "%04d/%02d/%02d".format(year, mm, dd)
    }

    private fun normalizePhone(raw: String): String {
        val stripped = raw.replace(Regex("[^+0-9]"), "")
        return when {
            stripped.startsWith("00218") -> "+218" + stripped.removePrefix("00218")
            else -> stripped
        }
    }

    private fun normalizeDateText(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").trimEnd('.', ',', ';', ':')

    private fun cleanFieldValue(raw: String?, collapseAllSpaces: Boolean): String? {
        val trimmed = raw?.trim()?.trim(':', '：', '-', ' ', '<', '>', ';', ',') ?: return null
        val spaced = if (collapseAllSpaces) {
            trimmed.replace(Regex("\\s+"), "")
        } else {
            trimmed.replace(Regex("\\s+"), " ")
        }
        return spaced.takeIf { it.length in 2..120 }
    }

    private fun isNoise(value: String): Boolean {
        val alnumCount = value.count { it.isLetterOrDigit() }
        if (alnumCount < 2) return true
        if (alnumCount.toFloat() / value.length < 0.45f) return true
        return false
    }
}
