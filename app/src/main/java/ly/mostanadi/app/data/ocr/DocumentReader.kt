package ly.mostanadi.app.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.ExtractedField
import ly.mostanadi.app.data.model.ScanProgress
import java.io.File
import java.io.FileOutputStream

data class LocalOcrOutput(
    val rawText: String,
    val category: DocumentCategory,
    val fields: List<ExtractedField>,
    val warning: String? = null
)

/**
 * Fully offline OCR & PDF extraction pipeline.
 * - Corrects EXIF rotation for camera photos so sideways documents read cleanly.
 * - Adds white margin padding + contrast normalization to boost Tesseract accuracy.
 * - Reuses Tesseract instances instead of re-initializing per pass.
 * - Extracts embedded PDF text first, falling back to page-by-page OCR with progress callbacks.
 * - Explicitly reports password-protected PDFs and page-cap warnings.
 */
object DocumentReader {
    private const val MAX_PDF_PAGES = 15
    private const val MAX_IMAGE_DIM = 2000
    private const val MAX_IMAGE_PIXELS = 3_600_000L

    suspend fun analyzeFile(
        context: Context,
        file: File,
        mimeType: String,
        displayName: String,
        onProgress: (ScanProgress) -> Unit = {}
    ): LocalOcrOutput = withContext(Dispatchers.IO) {
        val isPdf = mimeType.contains("pdf", ignoreCase = true) || file.name.lowercase().endsWith(".pdf")
        var warning: String? = null
        val collected = mutableListOf<String>()

        if (isPdf) {
            onProgress(ScanProgress("جارٍ فحص نص ملف PDF…"))
            val (embeddedText, isProtected) = extractPdfText(context, file)
            if (isProtected) {
                return@withContext LocalOcrOutput(
                    rawText = "",
                    category = DocumentParser.classify("", displayName),
                    fields = emptyList(),
                    warning = "هذا الملف محمي بكلمة مرور ولا يمكن قراءته تلقائياً."
                )
            }
            if (embeddedText.isNotBlank()) collected += embeddedText

            val embeddedFields = if (embeddedText.isBlank()) emptyList() else DocumentParser.extractFields(embeddedText)
            val embeddedSufficient = embeddedText.length >= 220 &&
                embeddedFields.size >= 3 &&
                embeddedFields.any { it.label == "رقم الجواز" || it.label == "الرقم الوطني" }

            if (!embeddedSufficient) {
                val (ocrText, pageWarning) = ocrPdf(context, file, onProgress)
                if (ocrText.isNotBlank()) collected += ocrText
                if (pageWarning != null) warning = pageWarning
            }
        } else {
            onProgress(ScanProgress("جارٍ تحسين الصورة وقراءة النصوص…"))
            val ocrText = ocrImageFile(context, file)
            if (ocrText.isNotBlank()) collected += ocrText
        }

        val combinedText = collected.map(String::trim).filter(String::isNotBlank).distinct().joinToString("\n\n")
        val (category, fields) = DocumentParser.parse(combinedText, displayName)
        LocalOcrOutput(
            rawText = combinedText,
            category = category,
            fields = fields,
            warning = warning
        )
    }

    /** Convenience wrapper for unit/legacy callers. */
    fun fields(text: String): List<ExtractedField> = DocumentParser.extractFields(text)

    private fun extractPdfText(context: Context, file: File): Pair<String, Boolean> {
        return try {
            PDFBoxResourceLoader.init(context)
            PDDocument.load(file).use { document ->
                if (document.isEncrypted) return "" to true
                PDFTextStripper().getText(document).orEmpty() to false
            }
        } catch (_: InvalidPasswordException) {
            "" to true
        } catch (_: Exception) {
            "" to false
        }
    }

    private fun dataPath(context: Context): String {
        val root = File(context.applicationContext.filesDir, "mostanadi-ocr")
        val directory = File(root, "tessdata").apply { mkdirs() }
        listOf("ara", "eng", "osd").forEach { language ->
            val file = File(directory, "$language.traineddata")
            if (!file.exists()) {
                context.applicationContext.assets.open("tessdata/$language.traineddata").use { input ->
                    FileOutputStream(file).use(input::copyTo)
                }
            }
        }
        return root.absolutePath
    }

    private fun withTess(context: Context, languages: String, psm: Int = TessBaseAPI.PageSegMode.PSM_AUTO, block: (TessBaseAPI) -> String): String {
        val api = TessBaseAPI()
        return try {
            if (!api.init(dataPath(context), languages)) return ""
            api.pageSegMode = psm
            block(api)
        } finally {
            api.recycle()
        }
    }

    private fun enhanceForOcr(source: Bitmap): Bitmap {
        val maxDimension = maxOf(source.width, source.height)
        val scale = if (maxDimension < 1400) minOf(1.6f, 1600f / maxDimension.coerceAtLeast(1)) else 1f
        val scaled = if (scale > 1.05f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else source

        // Add subtle white quiet-zone padding; Tesseract loses edge characters on tight crops.
        val pad = 28
        val padded = Bitmap.createBitmap(
            scaled.width + pad * 2,
            scaled.height + pad * 2,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(padded)
        canvas.drawColor(Color.WHITE)

        val matrix = ColorMatrix().apply {
            setSaturation(0f)
            val contrast = 1.32f
            val offset = 128f * (1f - contrast) + 6f
            val contrastMatrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            postConcat(contrastMatrix)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(scaled, pad.toFloat(), pad.toFloat(), paint)
        if (scaled !== source) scaled.recycle()
        return padded
    }

    private fun ocrBitmap(context: Context, bitmap: Bitmap): String {
        val results = mutableListOf<String>()
        val enhanced = runCatching { enhanceForOcr(bitmap) }.getOrNull() ?: bitmap
        try {
            // Pass 1: Enhanced bilingual Arabic + English pass.
            runCatching {
                withTess(context, "ara+eng", TessBaseAPI.PageSegMode.PSM_AUTO) { api ->
                    api.setImage(enhanced)
                    api.utF8Text.orEmpty()
                }
            }.getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)

            // Pass 2: If enhanced output is sparse, also inspect the original bitmap.
            if (results.joinToString("").length < 80 && enhanced !== bitmap) {
                runCatching {
                    withTess(context, "ara+eng", TessBaseAPI.PageSegMode.PSM_AUTO) { api ->
                        api.setImage(bitmap)
                        api.utF8Text.orEmpty()
                    }
                }.getOrNull()?.takeIf(String::isNotBlank)?.let(results::add)
            }

            // Pass 3: Dedicated English MRZ strip pass on lower region with strict whitelist.
            val top = (enhanced.height * 0.56f).toInt().coerceIn(0, enhanced.height - 1)
            val mrzHeight = enhanced.height - top
            if (mrzHeight > 30) {
                val mrzStrip = Bitmap.createBitmap(enhanced, 0, top, enhanced.width, mrzHeight)
                try {
                    runCatching {
                        withTess(context, "eng", TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK) { api ->
                            api.setVariable("tessedit_char_whitelist", "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789< ")
                            api.setImage(mrzStrip)
                            api.utF8Text.orEmpty()
                        }
                    }.getOrNull()?.takeIf { it.contains("<<") || it.contains("P<") || it.contains("LBY") }?.let(results::add)
                } finally {
                    mrzStrip.recycle()
                }
            }
        } finally {
            if (enhanced !== bitmap) enhanced.recycle()
        }
        return results.distinct().joinToString("\n")
    }

    private fun decodeAndOrientBitmap(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (
            bounds.outWidth / sample > MAX_IMAGE_DIM ||
            bounds.outHeight / sample > MAX_IMAGE_DIM ||
            (bounds.outWidth.toLong() * bounds.outHeight.toLong()) / (sample.toLong() * sample.toLong()) > MAX_IMAGE_PIXELS
        ) {
            sample *= 2
        }

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val rotation = runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        if (rotation == 0f) return decoded
        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun ocrImageFile(context: Context, file: File): String {
        val bitmap = decodeAndOrientBitmap(file) ?: return ""
        return try {
            ocrBitmap(context, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun ocrPdf(context: Context, file: File, onProgress: (ScanProgress) -> Unit): Pair<String, String?> {
        val descriptor = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        val pages = mutableListOf<String>()
        var warning: String? = null
        descriptor.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val total = renderer.pageCount
                val limit = minOf(total, MAX_PDF_PAGES)
                if (total > MAX_PDF_PAGES) {
                    warning = "تم فحص أول $MAX_PDF_PAGES صفحة فقط من أصل $total صفحة للحفاظ على الأداء والذاكرة."
                }
                for (index in 0 until limit) {
                    onProgress(ScanProgress("جارٍ قراءة الصفحة ${index + 1} من $limit…", index + 1, limit))
                    runCatching {
                        renderer.openPage(index).use { page ->
                            val maxDimScale = 1800f / maxOf(page.width, page.height).coerceAtLeast(1)
                            val budgetScale = kotlin.math.sqrt(
                                2_600_000f / (page.width.toFloat() * page.height.toFloat()).coerceAtLeast(1f)
                            )
                            val scale = minOf(1.9f, maxDimScale, budgetScale).coerceAtLeast(0.3f)
                            val bitmap = Bitmap.createBitmap(
                                (page.width * scale).toInt().coerceAtLeast(1),
                                (page.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                ocrBitmap(context, bitmap).takeIf(String::isNotBlank)?.let {
                                    pages += it
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
        }
        return pages.joinToString("\n\n") to warning
    }
}
