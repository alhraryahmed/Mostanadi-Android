package ly.mostanadi.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

data class ExtractedField(val label: String, val value: String)
data class DocumentExtractionResult(
    val text: String,
    val totalPages: Int? = null,
    val processedPages: Int? = null,
    val warnings: List<String> = emptyList(),
)
private data class PdfOcrResult(
    val text: String,
    val totalPages: Int,
    val processedPages: Int,
    val warnings: List<String>,
)

object DocumentReader {
    private const val MAX_PDF_OCR_PAGES = 100

    suspend fun extract(context: Context, uri: Uri): String =
        extractDetailed(context, uri).text

    suspend fun extractDetailed(context: Context, uri: Uri): DocumentExtractionResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val isPdf = context.contentResolver.getType(uri).orEmpty().contains("pdf", true) ||
                uri.toString().lowercase().endsWith(".pdf")
            val embeddedText = if (isPdf) extractPdfText(context, uri) else ""
            val embeddedFields = if (embeddedText.isBlank()) emptyList() else fields(embeddedText)
            val embeddedIsSufficient = embeddedText.length >= 250 &&
                embeddedFields.size >= 4 &&
                embeddedFields.any { it.label == "رقم الجواز" }
            val pdfResult = if (isPdf && !embeddedIsSufficient) ocrPdf(context, uri) else null
            val imageText = if (!isPdf) ocrImage(context, uri) else ""
            val combined = listOf(embeddedText, pdfResult?.text.orEmpty(), imageText)
                .map(String::trim)
                .filter(String::isNotBlank)
                .distinct()
                .joinToString("\n\n")
            DocumentExtractionResult(
                text = combined,
                totalPages = pdfResult?.totalPages,
                processedPages = pdfResult?.processedPages,
                warnings = pdfResult?.warnings.orEmpty(),
            )
        }

    private fun extractPdfText(context: Context, uri: Uri): String = try {
        PDFBoxResourceLoader.init(context)
        context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { document ->
                PDFTextStripper().getText(document).orEmpty()
            }
        }.orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun dataPath(context: Context): String {
        val root = File(context.filesDir, "mostanadi-ocr")
        val directory = File(root, "tessdata")
        directory.mkdirs()
        listOf("ara", "eng", "osd").forEach { language ->
            val file = File(directory, "$language.traineddata")
            if (!file.exists()) {
                context.assets.open("tessdata/$language.traineddata").use { input ->
                    FileOutputStream(file).use(input::copyTo)
                }
            }
        }
        return root.absolutePath
    }

    private fun recognize(context: Context, bitmap: Bitmap, languages: String): String {
        val api = TessBaseAPI()
        return try {
            if (!api.init(dataPath(context), languages)) return ""
            api.setImage(bitmap)
            api.utF8Text.orEmpty()
        } finally {
            api.recycle()
        }
    }

    private fun enhanceForOcr(source: Bitmap): Bitmap {
        val maxDimension = maxOf(source.width, source.height)
        val scale = minOf(1.35f, 1800f / maxDimension.coerceAtLeast(1))
        val scaled = if (scale > 1.05f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else source
        val gray = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val matrix = ColorMatrix().apply {
            setSaturation(0f)
            val contrast = 1.22f
            val offset = 128f * (1f - contrast)
            set(floatArrayOf(
                contrast, 0f, 0f, 0f, offset,
                0f, contrast, 0f, 0f, offset,
                0f, 0f, contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            ))
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        Canvas(gray).drawBitmap(scaled, 0f, 0f, paint)
        if (scaled !== source) scaled.recycle()
        return gray
    }

    private fun binarizeForOcr(source: Bitmap, threshold: Int = 172): Bitmap {
        val pixels = IntArray(source.width * source.height)
        source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val luminance = (
                android.graphics.Color.red(pixel) * 0.299f +
                android.graphics.Color.green(pixel) * 0.587f +
                android.graphics.Color.blue(pixel) * 0.114f
            ).toInt()
            val color = if (luminance < threshold) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            pixels[index] = color
        }
        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
        }
    }

    private fun ocrBitmap(context: Context, bitmap: Bitmap): String {
        val results = mutableListOf<String>()
        runCatching { recognize(context, bitmap, "ara+eng") }
            .getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)

        val enhanced = runCatching { enhanceForOcr(bitmap) }.getOrNull()
        if (enhanced != null) {
            try {
                runCatching { recognize(context, enhanced, "ara+eng") }
                    .getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)
                // A high-contrast binary pass helps faded photocopies and low-contrast
                // scans while keeping the original and grayscale passes as fallbacks.
                val binary = runCatching { binarizeForOcr(enhanced) }.getOrNull()
                if (binary != null) {
                    try {
                        runCatching { recognize(context, binary, "ara+eng") }
                            .getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)
                    } finally {
                        binary.recycle()
                    }
                }
                // Passport MRZ uses Latin capital letters and digits. OCRing the lower
                // strip with English only avoids Arabic-model interference.
                val top = (enhanced.height * 0.58f).toInt().coerceIn(0, enhanced.height - 1)
                val mrzHeight = enhanced.height - top
                if (mrzHeight > 20) {
                    val mrz = Bitmap.createBitmap(enhanced, 0, top, enhanced.width, mrzHeight)
                    try {
                        runCatching { recognize(context, mrz, "eng") }
                            .getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)
                    } finally {
                        mrz.recycle()
                    }
                }
            } finally {
                enhanced.recycle()
            }
        }
        return results.distinct().joinToString("\n")
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800 || (bounds.outWidth.toLong() * bounds.outHeight.toLong()) / (sample.toLong() * sample.toLong()) > 3_200_000L) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }

    private fun ocrImage(context: Context, uri: Uri): String {
        val bitmap = decodeSampledBitmap(context, uri) ?: return ""
        return try {
            ocrBitmap(context, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun ocrPdf(context: Context, uri: Uri): PdfOcrResult {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return PdfOcrResult("", 0, 0, listOf("تعذر فتح ملف PDF لمعالجة صفحاته."))
        val pages = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var totalPages = 0
        var processedPages = 0
        descriptor.use { fd ->
            PdfRenderer(fd).use { renderer ->
                totalPages = renderer.pageCount
                val pageLimit = minOf(totalPages, MAX_PDF_OCR_PAGES)
                for (index in 0 until pageLimit) {
                    try {
                        renderer.openPage(index).use { page ->
                            val maxDimensionScale = 2200f / maxOf(page.width, page.height).coerceAtLeast(1)
                            val pixelBudgetScale = kotlin.math.sqrt(4_000_000f / (page.width.toFloat() * page.height.toFloat()).coerceAtLeast(1f))
                            val scale = minOf(2.0f, maxDimensionScale, pixelBudgetScale).coerceAtLeast(0.25f)
                            val bitmap = Bitmap.createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val pageText = ocrBitmap(context, bitmap)
                                if (pageText.isNotBlank()) pages += "صفحة ${index + 1}\n$pageText"
                                else warnings += "لم يتم التعرف على نص في الصفحة ${index + 1}."
                                processedPages++
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    } catch (error: Exception) {
                        warnings += "تعذرت معالجة الصفحة ${index + 1}: ${error.localizedMessage ?: "خطأ غير معروف"}."
                    }
                }
                if (totalPages > MAX_PDF_OCR_PAGES) {
                    warnings += "تمت معالجة أول $MAX_PDF_OCR_PAGES صفحة من أصل $totalPages صفحة لتجنب استهلاك موارد الجهاز بشكل مفرط."
                }
            }
        }
        return PdfOcrResult(pages.joinToString("\n\n"), totalPages, processedPages, warnings)
    }

    private fun latinDigits(input: String): String = input.map { character ->
        when (character.code) {
            in 0x0660..0x0669 -> ('0'.code + character.code - 0x0660).toChar()
            in 0x06F0..0x06F9 -> ('0'.code + character.code - 0x06F0).toChar()
            else -> character
        }
    }.joinToString("")

    private fun passportNumberFromMrz(text: String): String? {
        val lines = text.uppercase()
            .lineSequence()
            .map { it.replace(Regex("[^A-Z0-9<]"), "") }
            .filter { it.length >= 25 }
            .toList()

        fun mrzValue(character: Char): Int = when (character) {
            in '0'..'9' -> character - '0'
            in 'A'..'Z' -> character - 'A' + 10
            '<' -> 0
            else -> -1
        }

        fun hasValidCheckDigit(value: String, check: Char): Boolean {
            val expected = check.digitToIntOrNull() ?: return false
            val weights = intArrayOf(7, 3, 1)
            val sum = value.mapIndexed { index, character ->
                val number = mrzValue(character)
                if (number < 0) return false
                number * weights[index % weights.size]
            }.sum()
            return sum % 10 == expected
        }

        for (index in lines.indices) {
            val line = lines[index]
            val isPassportLine = line.startsWith("P<") || line.startsWith("P") && line.contains("LBY")
            val next = if (isPassportLine && index + 1 < lines.size) lines[index + 1] else line
            if (isPassportLine || next.contains("LBY") && next.length >= 30) {
                // TD3 line 2 starts with the 9-character document number followed
                // by its mandatory check digit. Reject a plausible-looking number
                // when the check digit proves that OCR likely misread a character.
                val documentNumber = next.take(9)
                val checkDigit = next.getOrNull(9) ?: continue
                val candidate = documentNumber.replace("<", "")
                    .filter { it.isLetterOrDigit() }
                if (candidate.length in 6..9 && candidate.any(Char::isDigit) &&
                    hasValidCheckDigit(documentNumber, checkDigit)) return candidate
            }
        }
        return null
    }

    fun documentType(text: String): String {
        val normalized = text.lowercase()
        return when {
            normalized.contains("birth certificate") || normalized.contains("شهادة الميلاد") || normalized.contains("شهادة ولادة") -> "شهادة ميلاد"
            normalized.contains("passport") || normalized.contains("جواز السفر") || normalized.contains("رقم الجواز") || normalized.contains("p<") -> "جواز سفر"
            normalized.contains("national id") || normalized.contains("الرقم الوطني") || normalized.contains("بطاقة شخصية") || normalized.contains("هوية") -> "هوية"
            else -> "مستند عام"
        }
    }

    fun fields(text: String): List<ExtractedField> {
        val source = latinDigits(text)
        val output = mutableListOf<ExtractedField>()

        fun add(label: String, value: String?) {
            val clean = value?.trim()?.trim(':', '-', ' ', '<')
                ?.replace(Regex("\\s+"), " ")
                ?.replace(Regex("\\s*([,،-])\\s*"), "$1")
            if (!clean.isNullOrBlank() && clean.length in 2..80 &&
                output.none { it.label == label }) {
                output += ExtractedField(label, clean)
            }
        }

        // Parse the passport MRZ before other numeric fields. A TD3 passport's
        // document number occupies the first nine characters of MRZ line two.
        add("رقم الجواز", passportNumberFromMrz(source))

        val passportMatch = Regex(
            "(?i)(?:passport\\s*(?:no\\.?|number|#)?|رقم\\s*(?:جواز\\s*السفر|الجواز)|جواز\\s*السفر|الباسبور)\\s*[:：#-]?\\s*([A-Z0-9][A-Z0-9 -]{4,12})"
        ).find(source)?.groupValues?.getOrNull(1)?.replace(Regex("[^A-Za-z0-9]"), "")
        if (output.none { it.label == "رقم الجواز" }) {
            add("رقم الجواز", passportMatch?.takeIf { it.length in 6..9 })
        }

        fun capture(label: String, regex: Regex) {
            add(label, regex.find(source)?.groupValues?.getOrNull(1))
        }

        capture(
            "الاسم",
            Regex("(?i)(?:full\\s*name|name|الاسم\\s*الكامل|الاسم)\\s*[:：-]\\s*([^\\n]{3,70})")
        )
        capture(
            "رقم الهاتف",
            Regex("(?i)(?:phone|mobile|telephone|رقم\\s*(?:الهاتف|التلفون|التليفون)|الهاتف|التلفون)\\s*[:：#-]?\\s*([+0-9][0-9 ()-]{6,18})")
        )
        capture(
            "العنوان",
            Regex("(?i)(?:address|عنوان\\s*السكن|العنوان)\\s*[:：-]\\s*([^\\n]{3,80})")
        )
        capture(
            "تاريخ الإصدار",
            Regex("(?i)(?:date\\s*of\\s*issue|issue\\s*date|تاريخ\\s*الإصدار|تاريخ\\s*الاصدار)\\s*[:：-]\\s*([^\\n]{4,30})")
        )
        capture(
            "تاريخ الانتهاء",
            Regex("(?i)(?:date\\s*of\\s*expiry|expiry\\s*date|تاريخ\\s*الانتهاء|تاريخ\\s*الإنتهاء)\\s*[:：-]\\s*([^\\n]{4,30})")
        )
        capture(
            "تاريخ الميلاد",
            Regex("(?i)(?:date\\s*of\\s*birth|birth\\s*date|تاريخ\\s*الميلاد)\\s*[:：-]\\s*([^\\n]{4,30})")
        )
        capture(
            "الرقم الوطني",
            Regex("(?i)(?:national\\s*(?:id|number)|الرقم\\s*الوطني|رقم\\s*وطني)\\s*[:：-]\\s*([0-9]{8,14})")
        )
        capture(
            "مكان الإصدار",
            Regex("(?i)(?:place\\s*of\\s*issue|issuing\\s*place|مكان\\s*الإصدار|مكان\\s*الاصدار)\\s*[:：-]\\s*([^\\n]{2,50})")
        )
        capture(
            "مكان الميلاد",
            Regex("(?i)(?:place\\s*of\\s*birth|birthplace|مكان\\s*الميلاد)\\s*[:：-]\\s*([^\\n]{2,50})")
        )
        capture(
            "اسم الأب",
            Regex("(?i)(?:father(?:'s)?\\s*name|اسم\\s*الأب|اسم\\s*الاب)\\s*[:：-]\\s*([^\\n]{2,60})")
        )
        capture(
            "اسم الأم",
            Regex("(?i)(?:mother(?:'s)?\\s*name|اسم\\s*الأم)\\s*[:：-]\\s*([^\\n]{2,60})")
        )
        // Fallback line parser: OCR commonly inserts spaces or punctuation inside
        // labels and numeric values. Normalize each line independently so a value
        // cannot accidentally consume the following field.
        val normalizedLines = source.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        fun lineValue(pattern: Regex): String? = normalizedLines.firstNotNullOfOrNull { line ->
            pattern.find(line)?.groupValues?.getOrNull(1)?.trim()
        }

        if (output.none { it.label == "الرقم الوطني" }) {
            val nationalId = lineValue(Regex(
                "(?i)(?:national\\s*(?:id|number)|الرقم\\s*الوطني|رقم\\s*وطني)\\s*[:：#-]?\\s*([0-9][0-9\\s-]{7,20})"
            ))?.filter(Char::isDigit)
            add("الرقم الوطني", nationalId)
        }
        if (output.none { it.label == "رقم الهاتف" }) {
            val phone = lineValue(Regex(
                "(?i)(?:phone|mobile|telephone|رقم\\s*(?:الهاتف|التلفون|التليفون)|الهاتف|التلفون)\\s*[:：#-]?\\s*(\\+?[0-9][0-9 ()-]{6,22})"
            ))
            add("رقم الهاتف", phone)
        }
        if (output.none { it.label == "العنوان" }) {
            add("العنوان", lineValue(Regex(
                "(?i)(?:address|عنوان\\s*السكن|العنوان)\\s*[:：-]\\s*(.+)$"
            )))
        }
        if (output.none { it.label == "رقم الجواز" }) {
            val printedPassport = lineValue(Regex(
                "(?i)(?:passport\\s*(?:no\\.?|number|#)|رقم\\s*(?:جواز\\s*السفر|الجواز))\\s*[:：#-]?\\s*([A-Z0-9][A-Z0-9-]{5,11})"
            ))
            add("رقم الجواز", printedPassport)
        }
        // Keep universally useful identity/contact fields even when the document
        // is classified as a passport or birth certificate. Classification narrows
        // document-specific fields; it must not discard a clearly labelled national ID.
        val common = setOf("الاسم", "الرقم الوطني", "رقم الهاتف", "العنوان")
        val documentSpecific = when (documentType(source)) {
            "جواز سفر" -> setOf("رقم الجواز", "تاريخ الإصدار", "تاريخ الانتهاء", "مكان الإصدار", "تاريخ الميلاد")
            "شهادة ميلاد" -> setOf("تاريخ الميلاد", "مكان الميلاد", "اسم الأب", "اسم الأم")
            "هوية" -> setOf("تاريخ الميلاد")
            else -> setOf("رقم الجواز", "تاريخ الميلاد", "تاريخ الإصدار", "تاريخ الانتهاء", "مكان الإصدار", "مكان الميلاد", "اسم الأب", "اسم الأم")
        }
        return output.filter { it.label in common || it.label in documentSpecific }
    }
}
