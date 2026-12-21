package ly.mostanadi.app

import ly.mostanadi.app.core.search.ArabicSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicSearchTest {
    @Test
    fun normalizesArabicLettersAndEasternDigits() {
        assertEquals("اتصال 123", ArabicSearch.normalize("إِتِّصالٌ ١٢٣"))
    }

    @Test
    fun matchesLibyanTelephoneQuestionToFormalField() {
        assertTrue(ArabicSearch.matches("شن رقم التلفون متاع أحمد؟", "رقم الهاتف", "0912345678"))
    }

    @Test
    fun matchesLibyanAddressQuestionToFormalField() {
        assertTrue(ArabicSearch.matches("نبي نعرف وين ساكن", "عنوان السكن", "طرابلس"))
    }

    @Test
    fun matchesPassportQuestionToFormalField() {
        assertTrue(ArabicSearch.matches("هاتلي الباسبور", "رقم جواز السفر", "P1234567"))
    }

    @Test
    fun matchesSuffixedDialectWords() {
        assertTrue(ArabicSearch.matches("شن تلفونه؟", "رقم الهاتف", "0912345678"))
        assertTrue(ArabicSearch.matches("وين عنوانه؟", "العنوان", "بنغازي"))
    }

    @Test
    fun searchesExtractedDocumentTextForEmploymentIntent() {
        assertTrue(
            ArabicSearch.matches(
                "وين خدم قبل؟",
                "النص المستخرج: السيرة الذاتية",
                "الخبرة العملية: عمل في شركة تقنية لمدة خمس سنوات"
            )
        )
    }

    @Test
    fun oneQuestionCanMatchMultipleRequestedFields() {
        val question = "ابعتلي الرقم الوطني ورقم التلفون"
        assertTrue(ArabicSearch.matches(question, "الرقم الوطني", "119901234567"))
        assertTrue(ArabicSearch.matches(question, "رقم الهاتف", "0912345678"))
        assertFalse(ArabicSearch.matches(question, "تاريخ الميلاد", "1990/01/01"))
    }

    @Test
    fun speechAlternativesPreferTheCandidateWithMostRequestedFields() {
        val alternatives = listOf(
            "ابعتلي الرقم الوطني",
            "ابعتلي الرقم الوطني ورقم التلفون",
            "رقم التلفون"
        )
        assertEquals("ابعتلي الرقم الوطني ورقم التلفون", ArabicSearch.bestVoiceQuery(alternatives))
        assertEquals(2, ArabicSearch.requestedIntentCount("ابعتلي الرقم الوطني ورقم التلفون"))
    }

    @Test
    fun specificNumberRequestDoesNotReturnOtherNumberFields() {
        val question = "ابعتلي رقم التليفون ورقم الجواز"
        assertTrue(ArabicSearch.matches(question, "رقم الهاتف", "0912345678"))
        assertTrue(ArabicSearch.matches(question, "رقم جواز السفر", "P1234567"))
        assertFalse(ArabicSearch.matches(question, "الرقم الوظيفي", "45821"))
        assertFalse(ArabicSearch.matches(question, "الرقم الوطني", "119901234567"))
    }

    @Test
    fun genericNumberWordDoesNotMatchEveryNumericField() {
        assertFalse(ArabicSearch.matches("رقم", "رقم الهاتف", "0912345678"))
        assertFalse(ArabicSearch.matches("الرقم", "الرقم الوطني", "119901234567"))
        assertFalse(ArabicSearch.matches("رقم", "رقم جواز السفر", "P1234567"))
    }

    @Test
    fun employeeNumberRequestMatchesOnlyEmployeeNumber() {
        val question = "شن الرقم الوظيفي؟"
        assertTrue(ArabicSearch.matches(question, "الرقم الوظيفي", "45821"))
        assertFalse(ArabicSearch.matches(question, "رقم الهاتف", "0912345678"))
        assertFalse(ArabicSearch.matches(question, "الرقم الوطني", "119901234567"))
    }

    @Test
    fun doesNotMatchUnrelatedField() {
        assertFalse(ArabicSearch.matches("شن رقم التلفون؟", "تاريخ الميلاد", "1990/01/01"))
    }

    @Test
    fun genericSearchCanFindValueTokens() {
        assertTrue(ArabicSearch.matches("طرابلس", "عنوان", "طرابلس - ليبيا"))
    }

    @Test
    fun identifiesSensitiveFieldsForClipboardProtection() {
        assertTrue(ArabicSearch.isSensitiveCopyField("الرقم الوطني"))
        assertTrue(ArabicSearch.isSensitiveCopyField("رقم الهاتف"))
        assertTrue(ArabicSearch.isSensitiveCopyField("رقم الجواز"))
        assertFalse(ArabicSearch.isSensitiveCopyField("الاسم"))
    }

    @Test
    fun matchesEmailAndIbanIntents() {
        assertTrue(ArabicSearch.matches("عطيني الايميل", "البريد الإلكتروني", "ahmed@example.ly"))
        assertTrue(ArabicSearch.matches("رقم الايبان", "رقم IBAN", "LY12000123456789012345678"))
    }
}
