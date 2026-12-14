package ly.mostanadi.app

/**
 * Offline Arabic/Libyan search normalization and intent matching.
 * No document content leaves the device; callers pass only the active person's rows.
 */
internal object ArabicSearch {
    private val intentGroups = listOf(
        listOf("الرقم الوطني", "رقم وطني", "وطني", "الرقم الشخصي", "رقم الهوية الوطنية"),
        listOf("رقم الهاتف", "رقم التلفون", "رقم التليفون", "رقم الجوال", "رقم الموبايل", "الهاتف", "التلفون", "التليفون", "الجوال", "الموبايل", "تلفون", "تليفون", "موبايل"),
        listOf("جواز السفر", "رقم الجواز", "جواز", "الباسبور", "باسبور"),
        listOf("الرقم الوظيفي", "رقم وظيفي", "الرقم الوظيفي", "رقم الموظف", "رقم العمل", "الوظيفي", "الوظيفية"),
        listOf("شهادة الميلاد", "شهادة الولادة", "تاريخ الميلاد", "مواليد", "ميلاد"),
        listOf("البطاقة الشخصية", "بطاقة شخصية", "الهوية", "اثبات شخصية", "إثبات شخصية"),
        listOf("رخصة القيادة", "رخصة سياقة", "رخصة", "سياقة"),
        listOf("عقد الزواج", "الزواج"),
        listOf("عقد الإيجار", "عقد ايجار", "الإيجار", "ايجار"),
        listOf("العنوان", "عنوان السكن", "وين ساكن", "وين تسكن", "مكان الإقامة", "مكان الاقامة", "السكن"),
        listOf("تاريخ الإصدار", "تاريخ الاصدار", "إصدار الجواز", "اصدار الجواز"),
        listOf("تاريخ الانتهاء", "تاريخ الإنتهاء", "صلاحية الجواز", "متى ينتهي"),
        listOf("العمل", "مكان العمل", "وين يخدم", "وين خدم", "وين تشتغل", "أماكن العمل", "اماكن العمل", "الخبرة العملية", "الخبرات", "السيرة الذاتية", "وظائف")
    )

    private val ignoredWords = setOf(
        "شن", "شنو", "شنهي", "شنوهو", "نبي", "نبو", "ابي", "ابغي", "نبيك",
        "هات", "هاتلي", "عطيني", "اعطيني", "اعطني", "وريني", "طلعلي", "طلع",
        "دور", "دورلي", "قولي", "قوللي", "هل", "ما", "ماذا", "كيف", "قداش",
        "وين", "علاش", "على", "في", "من", "الى", "عن", "ملف", "ملفه",
        "متاع", "تاع", "حق", "لو", "سمحت", "يا", "هو", "هي", "و", "مع",
        "لي", "هذا", "هذه", "الشخص", "الشخص", "عنده", "عندها", "رقم", "الرقم", "ارقام", "أرقام"
    )

    fun normalize(input: String): String {
        val digits = input.map { ch ->
            when (ch.code) {
                in 0x0660..0x0669 -> ('0'.code + ch.code - 0x0660).toChar()
                in 0x06F0..0x06F9 -> ('0'.code + ch.code - 0x06F0).toChar()
                else -> ch
            }
        }.joinToString("")
        val normalized = digits.lowercase()
            .replace("ـ", "")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("[أإآٱ]"), "ا")
            .replace("ى", "ي")
            .replace("ة", "ه")
            .replace("ؤ", "و")
            .replace("ئ", "ي")
            .replace("گ", "ك")
            .replace("ڤ", "ف")
        return normalized.map { ch ->
            if (ch.isLetterOrDigit() || ch.isWhitespace()) ch else ' '
        }.joinToString("").split(' ').filter { it.isNotBlank() }.joinToString(" ")
    }

    fun isSensitiveCopyField(label: String): Boolean {
        val normalized = normalize(label)
        return listOf("رقم الهاتف", "رقم التلفون", "رقم التليفون", "الرقم الوطني", "رقم وطني", "رقم الجواز")
            .any { normalize(it) in normalized }
    }

    /** Number of distinct document-field intents explicitly mentioned in a spoken or typed query. */
    fun requestedIntentCount(question: String): Int = requestedGroups(question).size

    /**
     * Speech recognizers may return several alternatives. Prefer the candidate that preserves
     * the greatest number of requested fields, rather than blindly taking the first phrase.
     */
    fun bestVoiceQuery(candidates: List<String>): String? {
        val usable = candidates.map(String::trim).filter(String::isNotBlank)
        if (usable.isEmpty()) return null
        return usable.maxWithOrNull(
            compareBy<String> { requestedIntentCount(it) }
                .thenBy { normalize(it).split(" ").count { token -> token.isNotBlank() } }
        )
    }

    private fun requestedGroups(question: String): List<List<String>> {
        val q = normalize(question)
        if (q.isBlank()) return emptyList()
        return intentGroups.filter { group -> group.any { normalize(it) in q } }
    }

    fun score(question: String, label: String, value: String): Int {
        val q = normalize(question)
        val l = normalize(label)
        val v = normalize(value)
        if (q.isBlank()) return 0

        // Explicit document-field requests are strict: a generic word such as "رقم"
        // must never pull in every other numeric field (phone, passport, employee ID, etc.).
        val requestedGroups = requestedGroups(question)
        if (requestedGroups.isNotEmpty()) {
            val labelHasIntent = requestedGroups.any { group -> group.any { normalize(it) in l } }
            if (labelHasIntent) return 100
            val extractedTextHasIntent = requestedGroups.any { group -> group.any { normalize(it) in v } }
            if (l.startsWith(normalize("النص المستخرج")) && value.length > 60 && extractedTextHasIntent) return 55
            return 0
        }

        // "رقم" by itself is too ambiguous to identify a field.
        if (q == normalize("رقم") || q == normalize("الرقم")) return 0
        if (l == q) return 120
        if (l.contains(q)) return 110

        val tokens = q.split(" ").filter { it.length > 1 && it !in ignoredWords }
        if (tokens.isEmpty()) return 0
        val labelHits = tokens.count { it in l }
        val valueHits = tokens.count { it in v }
        val total = labelHits * 12 + valueHits * 2
        return if (labelHits > 0 || valueHits > 0) total else 0
    }

    fun matches(question: String, label: String, value: String): Boolean =
        score(question, label, value) > 0
}
