package ly.mostanadi.app.core.search

/**
 * Offline Arabic & Libyan-dialect search normalization and intent matching.
 * All processing runs locally on the active person's rows with strict owner isolation.
 */
object ArabicSearch {
    private val intentGroups = listOf(
        listOf("الرقم الوطني", "رقم وطني", "وطني", "الرقم الشخصي", "رقم الهوية الوطنية", "وطنيه"),
        listOf(
            "رقم الهاتف", "رقم التلفون", "رقم التليفون", "رقم الجوال", "رقم الموبايل",
            "الهاتف", "التلفون", "التليفون", "الجوال", "الموبايل", "تلفون", "تليفون", "موبايل", "هاتف", "نقال"
        ),
        listOf("جواز السفر", "رقم الجواز", "جواز", "الباسبور", "باسبور", "passport"),
        listOf("الرقم الوظيفي", "رقم وظيفي", "رقم الموظف", "رقم العمل", "الوظيفي", "الوظيفية"),
        listOf("شهادة الميلاد", "شهادة الولادة", "تاريخ الميلاد", "مواليد", "ميلاد"),
        listOf("البطاقة الشخصية", "بطاقة شخصية", "الهوية", "اثبات شخصية", "إثبات شخصية", "رقم القيد", "القيد"),
        listOf("رخصة القيادة", "رخصة سياقة", "رخصة", "سياقة", "رقم الرخصة"),
        listOf("عقد الزواج", "الزواج"),
        listOf("عقد الإيجار", "عقد ايجار", "الإيجار", "ايجار"),
        listOf("العنوان", "عنوان السكن", "وين ساكن", "وين تسكن", "مكان الإقامة", "مكان الاقامة", "السكن"),
        listOf("تاريخ الإصدار", "تاريخ الاصدار", "إصدار الجواز", "اصدار الجواز"),
        listOf("تاريخ الانتهاء", "تاريخ الإنتهاء", "صلاحية الجواز", "متى ينتهي", "ينتهي"),
        listOf("البريد الالكتروني", "البريد الإلكتروني", "ايميل", "إيميل", "email"),
        listOf("الحساب البنكي", "رقم الحساب", "الايبان", "iban", "ايبان", "حساب"),
        listOf("الجنسية", "nationality"),
        listOf("مكان الميلاد", "محل الميلاد"),
        listOf(
            "مكان العمل", "وين يخدم", "وين خدم", "وين تشتغل", "أماكن العمل", "اماكن العمل",
            "الخبرة العملية", "الخبرات", "السيرة الذاتية", "وظائف", "جهة العمل"
        )
    )

    private val ignoredWords = setOf(
        "شن", "شنو", "شنهي", "شنوهو", "نبي", "نبو", "ابي", "ابغي", "نبيك",
        "هات", "هاتلي", "عطيني", "اعطيني", "اعطني", "وريني", "طلعلي", "طلع",
        "ابعتلي", "ارسلي", "دور", "دورلي", "قولي", "قوللي", "هل", "ما", "ماذا", "كيف", "قداش",
        "وين", "علاش", "على", "في", "من", "الى", "عن", "ملف", "ملفه",
        "متاع", "تاع", "حق", "لو", "سمحت", "يا", "هو", "هي", "و", "مع",
        "لي", "هذا", "هذه", "الشخص", "عنده", "عندها", "رقم", "الرقم", "ارقام", "أرقام"
    )

    private val sensitiveKeywords = listOf(
        "رقم الهاتف", "رقم التلفون", "رقم التليفون", "الهاتف", "الجوال",
        "الرقم الوطني", "رقم وطني", "رقم الجواز", "جواز السفر", "iban", "رقم الحساب"
    )

    fun normalize(input: String): String {
        val digits = buildString(input.length) {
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
        val n = normalize(label)
        return sensitiveKeywords.any { containsPhraseOrStem(n, normalize(it)) }
    }

    /** Number of distinct document-field intents explicitly mentioned in a query. */
    fun requestedIntentCount(question: String): Int = requestedGroups(question).size

    /**
     * Picks the speech recognition alternative preserving the highest number of requested intents.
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
        return intentGroups.filter { group ->
            group.any { phrase -> containsPhraseOrStem(q, normalize(phrase)) }
        }
    }

    /**
     * Word-boundary aware phrase matcher tolerant of common Arabic attached clitics (ال, و, ب, ل, ه).
     */
    private fun containsPhraseOrStem(haystack: String, needle: String): Boolean {
        if (needle.isBlank() || haystack.isBlank()) return false
        if (needle.contains(' ')) {
            val pattern = "(?:^|\\s)(?:و|ب|ل)?${Regex.escape(needle)}(?:ها|هم|ه|ك|ي)?(?:\\s|$)"
            return Regex(pattern).containsMatchIn(haystack)
        }
        val tokens = haystack.split(' ')
        val cleanNeedle = stripArabicPrefix(needle)
        return tokens.any { rawToken ->
            val token = stripArabicPrefix(rawToken)
            token == cleanNeedle ||
                (cleanNeedle.length >= 4 && token == "${cleanNeedle}ه") ||
                (cleanNeedle.length >= 4 && token == "${cleanNeedle}ها") ||
                (cleanNeedle.length >= 4 && token == "${cleanNeedle}ي") ||
                (cleanNeedle.length >= 4 && token == "${cleanNeedle}ك")
        }
    }

    private fun stripArabicPrefix(word: String): String {
        var w = word
        if (w.length > 4 && (w.startsWith("وال") || w.startsWith("بال") || w.startsWith("لال") || w.startsWith("فال"))) {
            w = w.substring(3)
        } else if (w.length > 3 && w.startsWith("ال")) {
            w = w.substring(2)
        } else if (w.length > 4 && (w.startsWith("و") || w.startsWith("ب") || w.startsWith("ل"))) {
            w = w.substring(1)
        }
        return w
    }

    fun score(question: String, label: String, value: String): Int {
        val q = normalize(question)
        val l = normalize(label)
        val v = normalize(value)
        if (q.isBlank()) return 0

        val requestedGroups = requestedGroups(question)
        if (requestedGroups.isNotEmpty()) {
            val labelHasIntent = requestedGroups.any { group ->
                group.any { phrase -> containsPhraseOrStem(l, normalize(phrase)) }
            }
            if (labelHasIntent) return 100
            val extractedTextHasIntent = requestedGroups.any { group ->
                group.any { phrase -> containsPhraseOrStem(v, normalize(phrase)) }
            }
            if (l.startsWith(normalize("النص المستخرج")) && value.length > 40 && extractedTextHasIntent) return 55
            return 0
        }

        if (q == normalize("رقم") || q == normalize("الرقم")) return 0
        if (l == q) return 120
        if (l.contains(q)) return 110

        val tokens = q.split(" ").filter { it.length > 1 && it !in ignoredWords }
        if (tokens.isEmpty()) return 0
        val labelHits = tokens.count { tok -> containsPhraseOrStem(l, tok) || l.contains(tok) }
        val valueHits = tokens.count { tok -> containsPhraseOrStem(v, tok) || v.contains(tok) }
        val total = labelHits * 14 + valueHits * 3
        return if (labelHits > 0 || valueHits > 0) total else 0
    }

    fun matches(question: String, label: String, value: String): Boolean =
        score(question, label, value) > 0
}
