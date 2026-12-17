package ly.mostanadi.app

import android.content.ContentValues
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ly.mostanadi.app.ui.design.*

internal data class PersonRow(val id: Long, val name: String, val unreadable: Boolean = false)
internal data class DataRow(val id: Long, val label: String, val value: String, val unreadable: Boolean = false, val sourceDocumentId: Long? = null, val needsReview: Boolean = false)
internal data class DocumentRow(val id: Long, val personId: Long, val personName: String, val label: String, val uri: Uri)
private data class ExtractedPreview(val personId: Long, val fileName: String, val documentRecordId: Long, val documentType: String, val fields: List<ExtractedField>)
private class VaultReadException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

class MainActivity : FragmentActivity() {
    private var attachmentResult: ((Uri?) -> Unit)? = null
    private var speechResult: ((Int, Intent?) -> Unit)? = null
    private var speechLevelHandler: ((Float) -> Unit)? = null
    private var microphonePermissionResult: ((Boolean) -> Unit)? = null
    private var speechRecognizer: SpeechRecognizer? = null

    fun setAttachmentResultHandler(handler: (Uri?) -> Unit) { attachmentResult = handler }
    fun setSpeechResultHandler(handler: (Int, Intent?) -> Unit) { speechResult = handler }
    fun setSpeechLevelHandler(handler: (Float) -> Unit) { speechLevelHandler = handler }
    fun setMicrophonePermissionHandler(handler: (Boolean) -> Unit) { microphonePermissionResult = handler }

    fun openAttachmentPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_ATTACHMENT)
    }

    fun openSpeechRecognizer(intent: Intent) {
        startActivityForResult(intent, REQUEST_SPEECH)
    }

    /** Uses Android RecognitionService directly rather than launching Google's voice UI. */
    fun startNativeSpeechRecognition(): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speechResult?.invoke(android.app.Activity.RESULT_CANCELED,
                Intent().putExtra(EXTRA_SPEECH_ERROR, "خدمة التعرف على الكلام غير متاحة على هذا الجهاز. تحقق من تفعيل خدمة التعرف على الكلام في إعدادات النظام."))
            return false
        }
        return try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    // Convert recognition-service input level to a stable 0..1 UI signal.
                    speechLevelHandler?.invoke(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { speechLevelHandler?.invoke(0f) }
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onResults(results: Bundle?) {
                    speechLevelHandler?.invoke(0f)
                    val phrases = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    speechResult?.invoke(
                        if (phrases.isNullOrEmpty()) android.app.Activity.RESULT_CANCELED else android.app.Activity.RESULT_OK,
                        Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, phrases)
                    )
                }
                override fun onError(error: Int) {
                    speechLevelHandler?.invoke(0f)
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "تعذر الوصول إلى الميكروفون. تحقق من إذن الميكروفون."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "إذن الميكروفون غير ممنوح لتطبيق مُستندي."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "تعذر الاتصال بخدمة التعرف على الكلام. تحقق من الإنترنت أو استخدم البحث الكتابي."
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم نلتقط كلاماً واضحاً. حاول مرة أخرى."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة الصوت مشغولة الآن. انتظر لحظة ثم أعد المحاولة."
                        SpeechRecognizer.ERROR_SERVER -> "خدمة التعرف على الكلام واجهت خطأ. حاول مجدداً."
                        else -> "تعذر التعرف على الكلام. يمكنك استخدام البحث الكتابي."
                    }
                    speechResult?.invoke(android.app.Activity.RESULT_CANCELED, Intent().putExtra(EXTRA_SPEECH_ERROR, message))
                }
            })
            recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-LY")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-LY")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            })
            true
        } catch (error: Exception) {
            speechResult?.invoke(android.app.Activity.RESULT_CANCELED,
                Intent().putExtra(EXTRA_SPEECH_ERROR, "تعذر تشغيل خدمة التعرف على الكلام. تحقق من إعدادات الصوت ثم أعد المحاولة."))
            false
        }
    }

    fun requestMicrophonePermission() {
        requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), REQUEST_MICROPHONE)
    }

    @Deprecated("Legacy callback retained for compatibility with FragmentActivity request codes.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_ATTACHMENT -> attachmentResult?.invoke(
                if (resultCode == android.app.Activity.RESULT_OK) data?.data else null
            )
            REQUEST_SPEECH -> speechResult?.invoke(resultCode, data)
        }
    }

    @Deprecated("Legacy callback retained for compatibility with FragmentActivity permissions.")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MICROPHONE) {
            microphonePermissionResult?.invoke(
                grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            )
        }
    }

    override fun onDestroy() {
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartedAt = android.os.SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            android.os.SystemClock.uptimeMillis() - splashStartedAt < 0L
        }
        super.onCreate(savedInstanceState)
        val store = SecureStore(this)
        setContent { MostanadiApp(store) }
    }

    companion object {
        private const val REQUEST_ATTACHMENT = 4101
        private const val REQUEST_SPEECH = 4102
        private const val REQUEST_MICROPHONE = 4103
        const val EXTRA_SPEECH_ERROR = "ly.mostanadi.app.EXTRA_SPEECH_ERROR"
    }
}

/** Encrypts personal text with an AES-GCM key protected by Android Keystore. */
internal object VaultCipher {
    private const val ALIAS = "mostanadi_local_v1"
    private fun key(createIfMissing: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!createIfMissing) {
            throw VaultReadException("مفتاح التشفير غير موجود؛ أوقفنا القراءة دون إنشاء مفتاح بديل.")
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun ensureKey() {
        key(createIfMissing = true)
    }

    fun seal(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(createIfMissing = false))
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size).put(cipher.iv).put(encrypted).array()
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }
    fun open(value: String): String {
        try {
            val bytes = Base64.decode(value, Base64.NO_WRAP)
            if (bytes.size < 4 + 12 + 16) throw IllegalArgumentException("Encrypted payload is too short")
            val buffer = ByteBuffer.wrap(bytes)
            val ivSize = buffer.int
            if (ivSize !in 12..16 || buffer.remaining() < ivSize + 16) {
                throw IllegalArgumentException("Invalid AES-GCM payload")
            }
            val iv = ByteArray(ivSize).also { buffer.get(it) }
            val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(createIfMissing = false), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            throw VaultReadException(
                "تعذر فك تشفير البيانات المحفوظة. لم يتم استبدالها أو حذفها.",
                e
            )
        }
    }
}

internal class SecureStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "mostanadi_secure.db", null, 2) {
    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Create the vault key only for a genuinely new database. Never replace a missing key.
        VaultCipher.ensureKey()
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY AUTOINCREMENT, person_id INTEGER NOT NULL, label TEXT NOT NULL, value TEXT NOT NULL, source_document_id INTEGER, needs_review INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE records ADD COLUMN source_document_id INTEGER")
            db.execSQL("ALTER TABLE records ADD COLUMN needs_review INTEGER NOT NULL DEFAULT 0")
        }
    }
    fun people(): List<PersonRow> {
        val out = mutableListOf<PersonRow>()
        readableDatabase.rawQuery("SELECT id,name FROM people ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val decoded = runCatching { VaultCipher.open(c.getString(1)) }
                out += decoded.fold(
                    onSuccess = { PersonRow(id, it) },
                    onFailure = { PersonRow(id, "تعذرت قراءة بيانات هذا الشخص (يمكن حذف السجل)", true) }
                )
            }
        }
        return out
    }
    fun addPerson(name: String) {
        writableDatabase.insertOrThrow("people", null, ContentValues().apply {
            put("name", VaultCipher.seal(name.trim()))
        })
    }
    fun updatePerson(id: Long, name: String) {
        writableDatabase.update("people", ContentValues().apply {
            put("name", VaultCipher.seal(name.trim()))
        }, "id=?", arrayOf(id.toString()))
    }
    fun recordCount(): Int {
        var count = 0
        readableDatabase.rawQuery("SELECT label FROM records", null).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (!label.startsWith("مرفق:")) count++
            }
        }
        return count
    }
    fun documents(): List<DocumentRow> {
        val out = mutableListOf<DocumentRow>()
        readableDatabase.rawQuery(
            "SELECT r.id,r.person_id,p.name,r.label,r.value FROM records r INNER JOIN people p ON p.id=r.person_id ORDER BY r.id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(3)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) {
                    val personName = runCatching { VaultCipher.open(c.getString(2)) }.getOrDefault("شخص")
                    val uri = runCatching { Uri.parse(VaultCipher.open(c.getString(4))) }.getOrNull()
                    if (uri != null) out += DocumentRow(c.getLong(0), c.getLong(1), personName, label, uri)
                }
            }
        }
        return out
    }
    private fun attachmentUris(personId: Long? = null): Set<Uri> {
        val out = linkedSetOf<Uri>()
        val sql = if (personId == null) "SELECT label,value FROM records" else "SELECT label,value FROM records WHERE person_id=?"
        val args = if (personId == null) null else arrayOf(personId.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) {
                    runCatching { Uri.parse(VaultCipher.open(c.getString(1))) }.getOrNull()?.let(out::add)
                }
            }
        }
        return out
    }

    private fun releaseUnusedAttachmentPermissions(candidates: Set<Uri>) {
        if (candidates.isEmpty()) return
        val stillUsed = attachmentUris()
        candidates.filterNot { it in stillUsed }.forEach { uri ->
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun deletePerson(id: Long) {
        val attachments = attachmentUris(id)
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("records", "person_id=?", arrayOf(id.toString()))
            writableDatabase.delete("people", "id=?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
        releaseUnusedAttachmentPermissions(attachments)
    }

    fun records(personId: Long): List<DataRow> {
        val out = mutableListOf<DataRow>()
        readableDatabase.rawQuery("SELECT id,label,value,source_document_id,needs_review FROM records WHERE person_id=? ORDER BY id DESC", arrayOf(personId.toString())).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val label = runCatching { VaultCipher.open(c.getString(1)) }
                val value = runCatching { VaultCipher.open(c.getString(2)) }
                out += if (label.isSuccess && value.isSuccess) {
                    DataRow(id, label.getOrThrow(), value.getOrThrow(), sourceDocumentId = if (c.isNull(3)) null else c.getLong(3), needsReview = c.getInt(4) != 0)
                } else {
                    DataRow(id, "تعذر فك تشفير هذا السجل", "البيانات الأصلية لم تُحذف.", true, if (c.isNull(3)) null else c.getLong(3), c.getInt(4) != 0)
                }
            }
        }
        return out
    }
    fun addRecord(personId: Long, label: String, value: String): Long =
        writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId); put("label", VaultCipher.seal(label.trim())); put("value", VaultCipher.seal(value.trim()))
        })

    fun addExtractedRecord(personId: Long, label: String, value: String, sourceDocumentId: Long): Boolean {
        val cleanLabel = label.trim()
        val cleanValue = value.trim()
        if (cleanLabel.isBlank() || cleanValue.isBlank()) return false
        val duplicateId = readableDatabase.rawQuery("SELECT id,label,value FROM records WHERE person_id=?", arrayOf(personId.toString())).use { c ->
            var foundId: Long? = null
            while (c.moveToNext() && foundId == null) {
                val existingLabel = runCatching { VaultCipher.open(c.getString(1)) }.getOrNull()
                val existingValue = runCatching { VaultCipher.open(c.getString(2)) }.getOrNull()
                if (existingLabel == cleanLabel && existingValue == cleanValue) foundId = c.getLong(0)
            }
            foundId
        }
        if (duplicateId != null) {
            writableDatabase.update("records", ContentValues().apply { put("source_document_id", sourceDocumentId) },
                "id=? AND source_document_id IS NULL", arrayOf(duplicateId.toString()))
            return false
        }
        writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId); put("label", VaultCipher.seal(cleanLabel)); put("value", VaultCipher.seal(cleanValue))
            put("source_document_id", sourceDocumentId); put("needs_review", 0)
        })
        return true
    }

    fun documentUri(documentRecordId: Long): Uri? = readableDatabase.rawQuery(
        "SELECT value FROM records WHERE id=?", arrayOf(documentRecordId.toString())
    ).use { c -> if (c.moveToFirst()) runCatching { Uri.parse(VaultCipher.open(c.getString(0))) }.getOrNull() else null }
    fun updateRecord(id: Long, label: String, value: String) {
        writableDatabase.update("records", ContentValues().apply {
            put("label", VaultCipher.seal(label.trim()))
            put("value", VaultCipher.seal(value.trim()))
        }, "id=?", arrayOf(id.toString()))
    }
    fun renameDocument(id: Long, name: String) {
        val cleanName = name.trim().removePrefix("مرفق:").trim()
        require(cleanName.isNotBlank()) { "Document name cannot be blank" }
        writableDatabase.update("records", ContentValues().apply {
            put("label", VaultCipher.seal("مرفق: $cleanName"))
        }, "id=?", arrayOf(id.toString()))
    }
    fun deleteRecord(id: Long) {
        val attachment = readableDatabase.rawQuery(
            "SELECT label,value FROM records WHERE id=?", arrayOf(id.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) runCatching { Uri.parse(VaultCipher.open(c.getString(1))) }.getOrNull() else null
            } else null
        }
        writableDatabase.update("records", ContentValues().apply { putNull("source_document_id") },
            "source_document_id=?", arrayOf(id.toString()))
        writableDatabase.delete("records", "id=?", arrayOf(id.toString()))
        if (attachment != null) releaseUnusedAttachmentPermissions(setOf(attachment))
    }
}

private val Green = MsColors.Primary
private val GreenSoft = MsColors.PrimaryContainer
private val Ink = MsColors.TextPrimary
private val Muted = MsColors.TextSecondary
private val Page = MsColors.Background
private val Border = MsColors.Border

@Composable
private fun MostanadiApp(store: SecureStore) {
    var showSplash by remember { mutableStateOf(true) }
    var people by remember { mutableStateOf(store.people()) }
    var active by remember { mutableStateOf<PersonRow?>(null) }
    var records by remember { mutableStateOf(emptyList<DataRow>()) }
    var addPerson by remember { mutableStateOf(false) }
    var addRecord by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf("home") }
    var editingPersonId by remember { mutableStateOf<Long?>(null) }
    var editingRecordId by remember { mutableStateOf<Long?>(null) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var personName by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var peopleSearch by remember { mutableStateOf("") }
    var documentSearch by remember { mutableStateOf("") }
    var manageRecords by remember { mutableStateOf(false) }
    var editingDocumentId by remember { mutableStateOf<Long?>(null) }
    var documentName by remember { mutableStateOf("") }
    var voiceResultIds by remember { mutableStateOf<Set<Long>?>(null) }
    var voiceStatus by remember { mutableStateOf("") }
    var showMicPermissionDialog by remember { mutableStateOf(false) }
    var voiceListening by remember { mutableStateOf(false) }
    var voicePartialText by remember { mutableStateOf("") }
    var voiceInputLevel by remember { mutableFloatStateOf(0f) }
    var attachmentStatus by remember { mutableStateOf("") }
    var extractionPreview by remember { mutableStateOf<ExtractedPreview?>(null) }
    var pendingDeleteRecordId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as MainActivity
    val settingsPrefs = remember { context.getSharedPreferences("mostanadi_settings", Context.MODE_PRIVATE) }
    val initiallyBiometricEnabled = remember { settingsPrefs.getBoolean("biometric_enabled", false) }
    var biometricEnabled by remember { mutableStateOf(initiallyBiometricEnabled) }
    var appUnlocked by remember { mutableStateOf(!initiallyBiometricEnabled) }
    var biometricMessage by remember { mutableStateOf("") }
    var biometricAction by remember { mutableStateOf<String?>(null) }
    val biometricPrompt = remember(activity) {
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                when (biometricAction) {
                    "enable" -> {
                        settingsPrefs.edit().putBoolean("biometric_enabled", true).apply()
                        biometricEnabled = true
                        appUnlocked = true
                        biometricMessage = "تم تفعيل قفل البصمة بنجاح."
                    }
                    "disable" -> {
                        settingsPrefs.edit().putBoolean("biometric_enabled", false).apply()
                        biometricEnabled = false
                        appUnlocked = true
                        biometricMessage = "تم إيقاف قفل البصمة."
                    }
                    else -> appUnlocked = true
                }
                biometricAction = null
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                biometricAction = null
                biometricMessage = "لم يكتمل التحقق: $errString"
            }
            override fun onAuthenticationFailed() {
                biometricMessage = "لم يتم التعرف على البصمة. حاول مرة أخرى."
            }
        })
    }
    val biometricAvailable = BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    val biometricPromptInfo = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("فتح مُستندي")
            .setSubtitle("استخدم بصمة الإصبع للتحقق من هويتك")
            .setDeviceCredentialAllowed(true)
            .build()
    }
    val requestBiometric = {
        if (biometricAvailable) biometricPrompt.authenticate(biometricPromptInfo)
        else biometricMessage = "لا توجد بصمة قوية مسجلة على الجهاز. سجّل بصمتك من إعدادات الهاتف أولاً."
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, biometricEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (biometricEnabled) appUnlocked = false
                }
                Lifecycle.Event.ON_START -> {
                    if (biometricEnabled && !appUnlocked) requestBiometric()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    activity.setAttachmentResultHandler { uri ->
        if (uri != null && active != null) {
            try {
                val ownerId = active!!.id
                val permissionGranted = runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }.isSuccess
                if (!permissionGranted) {
                    attachmentStatus = "تعذر الاحتفاظ بصلاحية قراءة هذا الملف. اختر الملف من تطبيق الملفات مرة أخرى."
                    return@setAttachmentResultHandler
                }
                val displayName = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "مرفق"
                context.contentResolver.openFileDescriptor(uri, "r")?.use { }
                    ?: throw IllegalStateException("تعذر الوصول إلى الملف المختار")
                val sourceDocumentId = store.addRecord(ownerId, "مرفق: $displayName", uri.toString())
                records = store.records(ownerId)
                attachmentStatus = "حُفظ المرفق. جارٍ استخراج النص محلياً…"
                scope.launch {
                    val extraction = withContext(Dispatchers.IO) {
                        runCatching { DocumentReader.extract(context.applicationContext, uri) }
                    }
                    if (active?.id != ownerId) {
                        attachmentStatus = "اكتملت معالجة المستند السابق. افتح ملف صاحبه لمراجعة النتيجة."
                    } else if (extraction.isFailure) {
                        extractionPreview = null
                        attachmentStatus = "حُفظ المرفق، لكن تعذر استخراج النص. يمكنك فتح الملف دون فقدانه."
                    } else {
                        val extracted = extraction.getOrThrow()
                        if (extracted.isBlank()) {
                            attachmentStatus = "حُفظ المرفق، لكن لم يُعثر على نص قابل للاستخراج. قد يكون ممسوحاً ضوئياً أو محمياً."
                        } else {
                            val extractedFields = DocumentReader.fields(extracted)
                            extractionPreview = ExtractedPreview(ownerId, displayName, sourceDocumentId, DocumentReader.documentType(extracted), extractedFields)
                            attachmentStatus = if (extractedFields.isEmpty()) "تمت قراءة الملف، لكن لم نتعرف على حقول مفيدة. لم يُحفظ النص الخام كبيان."
                                else "تم التعرف على ${extractedFields.size} حقلاً. راجعها قبل إضافتها إلى بيانات الملف."
                        }
                    }
                }
            } catch (error: Exception) {
                android.util.Log.e("MostanadiAttachment", "Attachment import failed", error)
                attachmentStatus = "تعذر إضافة المرفق: ${error.localizedMessage ?: "خطأ غير معروف"}. لم يتم إغلاق التطبيق."
            }
        }
    }
    activity.setSpeechLevelHandler { level -> voiceInputLevel = level }
    activity.setSpeechResultHandler { resultCode, resultData ->
        voiceListening = false
        voiceInputLevel = 0f
        voicePartialText = ""
        try {
            val speechError = resultData?.getStringExtra(MainActivity.EXTRA_SPEECH_ERROR)
            if (resultCode != android.app.Activity.RESULT_OK && !speechError.isNullOrBlank()) {
                voiceStatus = speechError
                return@setSpeechResultHandler
            }
            val alternatives = resultData
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                .orEmpty()
            if (resultCode == android.app.Activity.RESULT_OK && alternatives.isNotEmpty()) {
                val spokenQuery = alternatives.first().trim()
                search = spokenQuery
                voicePartialText = spokenQuery
                val matchedIds = records
                    .filter { row -> alternatives.any { phrase -> matchesVoiceRequest(phrase, row) } }
                    .map { it.id }
                    .toSet()
                voiceResultIds = matchedIds
                voiceStatus = if (matchedIds.isEmpty()) {
                    "لم أعثر على بيانات تطابق طلبك. جرّب صياغة أخرى أو البحث الكتابي."
                } else {
                    "تم التعرف على طلبك والعثور على ${matchedIds.size} نتيجة."
                }
            } else {
                voiceStatus = "لم يتم التقاط كلام. حاول مرة أخرى أو استخدم البحث الكتابي."
            }
        } catch (error: Exception) {
            android.util.Log.e("MostanadiVoice", "Speech result processing failed", error)
            voiceStatus = "تعذر معالجة نتيجة الصوت. يمكنك استخدام البحث الكتابي."
        }
    }
    val startVoiceRecognition = {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث باللهجة الليبية واذكر البيانات المطلوبة")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            voicePartialText = ""
            voiceInputLevel = 0f
            voiceListening = true
            voiceStatus = "جارٍ الاستماع إلى طلبك…"
            activity.startNativeSpeechRecognition()
        } catch (error: SecurityException) {
            voiceListening = false
            voiceStatus = "يلزم السماح باستخدام الميكروفون. راجع أذونات تطبيق مُستندي."
            showMicPermissionDialog = true
            android.util.Log.e("MostanadiVoice", "Microphone permission denied", error)
        } catch (error: android.content.ActivityNotFoundException) {
            voiceListening = false
            voiceStatus = "لا توجد خدمة للتعرف على الكلام. فعّل خدمة Google للكتابة بالصوت أو استخدم البحث الكتابي."
        } catch (error: Exception) {
            voiceListening = false
            android.util.Log.e("MostanadiVoice", "Unable to launch system speech recognizer", error)
            voiceStatus = "تعذر فتح التسجيل الصوتي. يمكنك استخدام البحث الكتابي."
        }
    }
    activity.setMicrophonePermissionHandler { granted ->
        if (granted) {
            showMicPermissionDialog = false
            startVoiceRecognition()
        } else {
            voiceListening = false
            voiceStatus = "لم يتم منح إذن الميكروفون. افتح إعدادات الأذونات للسماح بالتسجيل."
            showMicPermissionDialog = true
        }
    }

    val colors = lightColorScheme(
        primary = MsColors.Primary, onPrimary = Color.White,
        secondary = MsColors.Primary, onSecondary = Color.White,
        secondaryContainer = MsColors.PrimaryContainer,
        onSecondaryContainer = MsColors.Title,
        tertiary = MsColors.LogoGold,
        background = MsColors.Background, surface = MsColors.Surface,
        onSurface = MsColors.TextPrimary,
        onSurfaceVariant = MsColors.TextSecondary, outline = MsColors.Border
    )
    MaterialTheme(colorScheme = colors, typography = MsTypography) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.fillMaxSize().background(Page)) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().background(Color.White).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showMenu = !showMenu }, modifier = Modifier.size(48.dp).background(MsColors.Background, CircleShape)) {
                            Text("☰", color = MsColors.Primary, style = MaterialTheme.typography.titleLarge)
                        }
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("مُستندي", color = MsColors.Title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                            Box(Modifier.padding(top = 3.dp).width(42.dp).height(3.dp).background(MsColors.LogoGold, RoundedCornerShape(4.dp)))
                            Text("إدارة وثائقك بكل سهولة", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.width(14.dp))
                        IconButton(onClick = { if (active == null) { section = "people"; peopleSearch = "" } else { search = ""; voiceResultIds = null } },
                            modifier = Modifier.size(48.dp).background(MsColors.Background, CircleShape)) {
                            Icon(Icons.Default.Search, "بحث", tint = MsColors.Primary)
                        }
                    }
                    if (active == null) {
                        if (section == "documents") {
                            val documents = store.documents()
                            val visibleDocuments = documents.filter { doc ->
                                documentSearch.isBlank() ||
                                    normalizeArabic(doc.label).contains(normalizeArabic(documentSearch)) ||
                                    normalizeArabic(doc.personName).contains(normalizeArabic(documentSearch))
                            }
                            LazyColumn(
                                Modifier.weight(1f).padding(horizontal = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(top = 20.dp, bottom = 18.dp)
                            ) {
                                item {
                                    MsCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("إدارة الوثائق", style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Bold, color = MsColors.Title)
                                                Box(Modifier.padding(top = 6.dp).width(40.dp).height(3.dp)
                                                    .background(MsColors.LogoGold, RoundedCornerShape(4.dp)))
                                                Text("مرفقات ملفات الأشخاص في مكان واحد", color = Muted,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.padding(top = 7.dp))
                                            }
                                            Box(Modifier.size(54.dp).background(MsColors.PrimaryContainer, RoundedCornerShape(17.dp)),
                                                contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Description, null, tint = MsColors.Primary, modifier = Modifier.size(30.dp))
                                            }
                                        }
                                    }
                                }
                                item {
                                    OutlinedTextField(
                                        value = documentSearch,
                                        onValueChange = { documentSearch = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        label = { Text("ابحث باسم الوثيقة أو صاحبها") },
                                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Green) },
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                }
                                if (visibleDocuments.isEmpty()) {
                                    item {
                                        EmptyTile(
                                            if (documents.isEmpty()) "لا توجد وثائق مرفقة" else "لا توجد نتائج مطابقة",
                                            if (documents.isEmpty()) "افتح ملف الشخص ثم أضف صورة أو ملف PDF." else "جرّب اسماً آخر للوثيقة أو الشخص."
                                        )
                                    }
                                } else {
                                    items(visibleDocuments, key = { it.id }) { doc ->
                                        MsCard(modifier = Modifier.fillMaxWidth()) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Description, null, tint = Green, modifier = Modifier.size(30.dp))
                                                Spacer(Modifier.width(10.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(doc.label.removePrefix("مرفق: "), fontWeight = FontWeight.SemiBold, color = Ink)
                                                    Text("ملف " + doc.personName, color = Muted, style = MaterialTheme.typography.bodySmall)
                                                }
                                                IconButton(onClick = {
                                                    documentName = doc.label.removePrefix("مرفق:").trim()
                                                    editingDocumentId = doc.id
                                                }) { Icon(Icons.Default.Edit, "إعادة تسمية الوثيقة", tint = Green) }
                                                IconButton(onClick = {
                                                    try {
                                                        val type = context.contentResolver.getType(doc.uri) ?: "*/*"
                                                        context.contentResolver.openFileDescriptor(doc.uri, "r")?.use { }
                                                            ?: throw IllegalStateException("لم يعد الملف متاحاً في موقعه الأصلي")
                                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(doc.uri, type)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            clipData = ClipData.newUri(context.contentResolver, "مرفق مُستندي", doc.uri)
                                                        }
                                                        context.startActivity(viewIntent)
                                                    } catch (error: Exception) {
                                                        android.util.Log.e("MostanadiAttachment", "Attachment open failed", error)
                                                        attachmentStatus = "تعذر فتح المرفق. قد يكون الملف نُقل أو حُذف، أو لا يوجد تطبيق مناسب لفتحه."
                                                    }
                                                }) { Icon(Icons.Default.FolderOpen, "فتح الوثيقة", tint = Green) }
                                                IconButton(onClick = { pendingDeleteRecordId = doc.id }) {
                                                    Icon(Icons.Default.Delete, "حذف مرجع الوثيقة", tint = Muted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                        if (section == "home") {
                            HomeDashboard(
                                peopleCount = people.size,
                                recordCount = store.recordCount(),
                                documentCount = store.documents().size,
                                recentPeople = people.take(3),
                                recentDocuments = store.documents().take(3),
                                onDocuments = { section = "documents" },
                                onAddPerson = { personName = ""; editingPersonId = null; addPerson = true },
                                onOpenPerson = { person ->
                                    active = person
                                    records = store.records(person.id)
                                    search = ""
                                    manageRecords = false
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                        val visiblePeople = people.filter { person ->
                            peopleSearch.isBlank() || normalizeArabic(person.name).contains(normalizeArabic(peopleSearch))
                        }
                        LazyColumn(
                            Modifier.weight(1f).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(top = 20.dp, bottom = 18.dp)
                        ) {
                            item {
                                Column(
                                    Modifier.fillMaxWidth()
                                        .background(Color.White, RoundedCornerShape(22.dp))
                                        .border(1.dp, Border, RoundedCornerShape(22.dp))
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier.size(38.dp).background(GreenSoft, RoundedCornerShape(17.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Groups, null, tint = Green, modifier = Modifier.size(21.dp))
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("دليل الأشخاص", color = Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text("إدارة مستقلة لكل ملف وبياناته", color = Muted, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        Modifier.fillMaxWidth().background(Page, RoundedCornerShape(12.dp)).padding(horizontal = 9.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("إجمالي الملفات", color = Muted, style = MaterialTheme.typography.labelSmall)
                                            Text(people.size.toString(), color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("البيانات المسجلة", color = Muted, style = MaterialTheme.typography.labelSmall)
                                            Text(store.recordCount().toString(), color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("الأشخاص المسجلون", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
                                        Text("افتح الملف لإدارة بياناته ووثائقه", color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    FilledTonalButton(
                                        onClick = { personName = ""; editingPersonId = null; addPerson = true },
                                        shape = RoundedCornerShape(13.dp)
                                    ) {
                                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("شخص جديد")
                                    }
                                }
                            }
                            item {
                                OutlinedTextField(
                                    value = peopleSearch,
                                    onValueChange = { peopleSearch = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text("ابحث عن شخص بالاسم") },
                                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Green) },
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                            if (visiblePeople.isEmpty()) {
                                item {
                                    EmptyTile(
                                        if (people.isEmpty()) "لا توجد ملفات بعد" else "لم نعثر على هذا الشخص",
                                        if (people.isEmpty()) "ابدأ بإضافة أول شخص." else "تحقق من الاسم أو امسح البحث."
                                    )
                                }
                            } else {
                                items(visiblePeople, key = { it.id }) { p ->
                                    PersonTile(p, onOpen = { active = p; records = store.records(p.id); search = ""; manageRecords = false }, onEdit = {
                                        personName = p.name; editingPersonId = p.id; addPerson = true
                                    }, onDelete = {
                                        store.deletePerson(p.id); people = store.people()
                                    })
                                }
                            }
                            item {
                                Row(Modifier.fillMaxWidth().background(GreenSoft, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, null, tint = Green)
                                    Spacer(Modifier.width(9.dp))
                                    Text("بياناتك تُحفظ محلياً وتُشفّر على الجهاز.", color = Green, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        }
                        }
                    } else {
                        Column(Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 14.dp)) {
                            MsCard(modifier = Modifier.fillMaxWidth(), contentPadding = 9.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(active!!.name, color = MsColors.Title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Box(Modifier.padding(top = 3.dp).width(32.dp).height(2.dp).background(MsColors.LogoGold, RoundedCornerShape(4.dp)))
                                        Text("الملف الشخصي والبيانات المحفوظة", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 3.dp))
                                    }
                                    Box(Modifier.size(38.dp).background(MsColors.PrimaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, null, tint = MsColors.Primary, modifier = Modifier.size(21.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { active = null; search = "" }) { Icon(Icons.Default.ArrowBack, "رجوع", tint = Green) }
                                Column(Modifier.weight(1f)) {
                                    Text("إجراءات الملف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MsColors.Title)
                                    Text("إضافة بيان أو إرفاق مستند", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                                FilledTonalButton(onClick = { addRecord = true }) {
                                    Icon(Icons.Default.Add, null); Text("بيان")
                                }
                                IconButton(onClick = { activity.openAttachmentPicker() }) {
                                    Icon(Icons.Default.Folder, contentDescription = "إرفاق مستند", tint = Green)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (manageRecords) "إدارة بيانات الملف" else "البحث الذكي",
                                    Modifier.weight(1f),
                                    color = Ink,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = {
                                    manageRecords = !manageRecords
                                    search = ""
                                    voiceResultIds = null
                                    voiceStatus = ""
                                }) {
                                    Text(if (manageRecords) "العودة للبحث" else "عرض كل البيانات", color = Green)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = search, onValueChange = { search = it; voiceResultIds = null; voiceStatus = "" },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("ابحث في ملف ${active!!.name}") },
                                placeholder = { Text("مثلاً: رقم الهاتف") },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            try {
                                                if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                                    startVoiceRecognition()
                                                } else {
                                                    activity.requestMicrophonePermission()
                                                }
                                            } catch (error: Exception) {
                                                voiceStatus = "تعذر طلب إذن الميكروفون. افتح إعدادات التطبيق واسمح باستخدام الميكروفون."
                                            }
                                        }) { Icon(Icons.Default.Mic, "بحث صوتي باللهجة الليبية", tint = Green) }
                                        Icon(Icons.Default.Search, null, tint = Green)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp)
                            )
                            if (attachmentStatus.isNotBlank()) {
                                Text(attachmentStatus, color = Green, style = MaterialTheme.typography.bodySmall)
                            }
                            // Keep voice feedback compact: the former waveform panel consumed
                            // valuable vertical space and pushed search results out of view.
                            if (voiceListening || voiceStatus.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (voiceListening) {
                                        MsVoiceWaveform(
                                            isListening = true,
                                            description = "مؤشر بصري لمستوى الصوت أثناء الاستماع",
                                            modifier = Modifier.height(18.dp),
                                            barCount = 9,
                                            maxBarHeight = 16.dp,
                                            barWidth = 2.dp,
                                            level = voiceInputLevel
                                        )
                                    }
                                    Text(
                                        voicePartialText.ifBlank { if (voiceListening) "جارٍ الاستماع إلى صوتك…" else voiceStatus },
                                        color = if (voiceListening) Green else Muted,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when {
                                    manageRecords && search.isBlank() -> "كل البيانات المحفوظة"
                                    search.isBlank() -> "اسأل عن معلومة"
                                    else -> "نتائج البحث"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(10.dp))
                            val shown = if (search.isBlank() && manageRecords) records
                                else if (search.isBlank()) emptyList()
                                else if (voiceResultIds != null) records.filter { it.id in voiceResultIds!! }
                                else records.filter { it.unreadable || itemMatchesQuestion(search, it) }
                                    .sortedByDescending { ArabicSearch.score(search, it.label, it.value) }
                            if (search.isBlank() && !manageRecords) {
                                EmptyTile("بيانات هذا الملف خاصة", "اكتب سؤالك أو اختر «عرض كل البيانات» لإدارة الحقول المحفوظة.")
                            } else if (shown.isEmpty()) {
                                EmptyTile(
                                    if (search.isBlank()) "لا توجد بيانات محفوظة" else "لم نعثر على إجابة",
                                    if (search.isBlank()) "أضف بياناً جديداً باستخدام زر «بيان» أعلى الملف." else "جرّب صياغة أخرى أو تحقق من الحقول المحفوظة."
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentPadding = PaddingValues(bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(shown, key = { it.id }) { item ->
                                        MsCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(item.label, color = if (item.unreadable) MaterialTheme.colorScheme.error else Green, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(item.value, color = Ink, style = MaterialTheme.typography.bodyLarge)
                                                    if (item.needsReview) Text("يحتاج مراجعة", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                                                    if (item.sourceDocumentId != null) {
                                                        TextButton(onClick = {
                                                            val sourceUri = store.documentUri(item.sourceDocumentId)
                                                            if (sourceUri != null) runCatching {
                                                                val mime = context.contentResolver.getType(sourceUri) ?: "*/*"
                                                                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                                                    setDataAndType(sourceUri, mime)
                                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                })
                                                            }.onFailure { attachmentStatus = "تعذر فتح المستند المصدر." }
                                                        }, contentPadding = PaddingValues(0.dp)) {
                                                            Text("فتح المستند المصدر", color = Green, style = MaterialTheme.typography.labelSmall)
                                                        }
                                                    }
                                                }
                                                if (!item.unreadable) {
                                                    TextButton(onClick = {
                                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        clipboard.setPrimaryClip(ClipData.newPlainText(item.label, item.value))
                                                    }) {
                                                        Icon(Icons.Default.ContentCopy, null, tint = Green)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("نسخ", color = Green)
                                                    }
                                                }
                                                if (!item.unreadable) {
                                                    IconButton(onClick = {
                                                        label = item.label; value = item.value
                                                        editingRecordId = item.id; addRecord = true
                                                    }) { Icon(Icons.Default.Edit, "تعديل البيان", tint = Green) }
                                                }
                                                IconButton(onClick = { pendingDeleteRecordId = item.id }) {
                                                    Icon(Icons.Default.Delete, "حذف البيان", tint = Muted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(26.dp))
                            .border(1.dp, MsColors.Border, RoundedCornerShape(26.dp)).padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            val navItems = listOf(Triple("home", "الرئيسية", Icons.Default.Home),
                                Triple("people", "إدارة الأشخاص", Icons.Default.Person),
                                Triple("documents", "إدارة الوثائق", Icons.Default.Description))
                            navItems.forEach { item ->
                                val selected = active == null && section == item.first
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) MsColors.PrimaryContainer else Color.Transparent)
                                    .clickable { active = null; section = item.first; showMenu = false }
                                    .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(item.third, item.second, tint = if (selected) MsColors.Title else MsColors.TextSecondary,
                                        modifier = Modifier.size(23.dp))
                                    Text(item.second, color = if (selected) MsColors.Title else MsColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
                if (showMenu) {
                    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { showMenu = false }) {
                        Column(
                            Modifier.align(Alignment.TopStart).fillMaxHeight().widthIn(max = 360.dp).fillMaxWidth(0.86f)
                                .background(Color.White).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)
                                .clickable(enabled = false) {},
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().background(GreenSoft, RoundedCornerShape(18.dp)).padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("مُستندي", color = Green, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                                    Text("إدارة وثائقك وبياناتك", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { showMenu = false }) {
                                    Text("×", color = Green, style = MaterialTheme.typography.headlineMedium)
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            DrawerOption("الرئيسية", selected = active == null && section == "home") { showMenu = false; active = null; section = "home" }
                            DrawerOption("إدارة الأشخاص", selected = active == null && section == "people") { showMenu = false; active = null; section = "people" }
                            DrawerOption("إدارة الوثائق", selected = active == null && section == "documents") { showMenu = false; active = null; section = "documents" }
                            HorizontalDivider(color = Border, modifier = Modifier.padding(vertical = 10.dp))
                            DrawerOption("الأمان والخصوصية") {
                                showMenu = false
                                infoDialog = "الأمان والخصوصية" to "تُحفظ بيانات الأشخاص والحقول داخل قاعدة بيانات محلية مشفّرة بمفتاح Android Keystore. لا يتضمن التطبيق رفعاً سحابياً أو تحليلات. مرفقات PDF والصور تبقى في موقعها الأصلي الذي اخترته من الجهاز؛ التطبيق يحتفظ بمرجع وصول إليها."
                            }
                            DrawerOption("الإعدادات") {
                                showMenu = false
                                showSettings = true
                                biometricMessage = ""
                            }
                            Spacer(Modifier.weight(1f))
                            HorizontalDivider(color = Border)
                            DrawerOption("حول مُستندي") {
                                showMenu = false
                                infoDialog = "حول مُستندي" to "مُستندي تطبيق محلي لتنظيم ملفات الأشخاص وبياناتهم ومرفقاتهم، مع البحث العربي واستخراج النصوص من المستندات على الجهاز."
                            }
                        }
                    }
                }
            }
        }
        if (biometricEnabled && !appUnlocked) {
            Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(28.dp)) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Green, modifier = Modifier.size(46.dp))
                    Text("مُستندي محمي", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
                    Text("تحقق بالبصمة لعرض ملفاتك وبياناتك.", color = Muted)
                    Button(onClick = { requestBiometric() }) { Text("فتح بالبصمة") }
                    if (biometricMessage.isNotBlank()) Text(biometricMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (showSplash) MostanadiSplash { showSplash = false }
        if (showSettings) AlertDialog(
            onDismissRequest = { showSettings = false; biometricMessage = "" },
            title = { Text("الإعدادات") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("الحماية", color = Ink, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("قفل التطبيق بالبصمة", color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(if (biometricEnabled) "سيُطلب التحقق عند فتح التطبيق." else "فعّل الخيار لحماية ملفاتك بالبصمة.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = biometricEnabled, onCheckedChange = { enable ->
                            biometricMessage = ""
                            if (!biometricAvailable) {
                                biometricMessage = "جهازك لا يحتوي على بصمة قوية مسجلة. أضف بصمة من إعدادات الهاتف أولاً."
                            } else {
                                biometricAction = if (enable) "enable" else "disable"
                                biometricPrompt.authenticate(
                                    BiometricPrompt.PromptInfo.Builder()
                                        .setTitle(if (enable) "تفعيل قفل البصمة" else "إيقاف قفل البصمة")
                                        .setSubtitle("أكد هويتك بالبصمة للمتابعة")
                                        .setDeviceCredentialAllowed(true)
                                        .build()
                                )
                            }
                        })
                    }
                    if (biometricMessage.isNotBlank()) Text(biometricMessage, color = if (biometricMessage.startsWith("تم")) Green else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = Border)
                    Text("إصدار التطبيق 1.0.6", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false; biometricMessage = "" }) { Text("تم", color = Green) } }
        )
        if (showMicPermissionDialog) AlertDialog(
            onDismissRequest = { showMicPermissionDialog = false },
            title = { Text("السماح باستخدام الميكروفون") },
            text = {
                Text("لتفعيل البحث الصوتي، افتح أذونات تطبيق مُستندي واسمح باستخدام الميكروفون. بعد الرجوع إلى التطبيق اضغط على أيقونة الميكروفون مرة أخرى.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showMicPermissionDialog = false
                    val settingsIntent = Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    runCatching { context.startActivity(settingsIntent) }
                }) { Text("فتح إعدادات الأذونات", color = Green) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMicPermissionDialog = false
                    if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        activity.requestMicrophonePermission()
                    }
                }) { Text("إعادة طلب الإذن", color = Green) }
            }
        )
        if (infoDialog != null) AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text(infoDialog!!.first) },
            text = { Text(infoDialog!!.second) },
            confirmButton = { TextButton(onClick = { infoDialog = null }) { Text("حسناً", color = Green) } }
        )
        if (addPerson) AlertDialog(
            onDismissRequest = { addPerson = false; personName = ""; editingPersonId = null },
            title = { Text(if (editingPersonId == null) "إضافة شخص" else "تعديل بيانات الشخص") },
            text = { OutlinedTextField(personName, { personName = it }, label = { Text("اسم الشخص") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                if (personName.isNotBlank()) {
                    val editId = editingPersonId
                    if (editId == null) store.addPerson(personName) else store.updatePerson(editId, personName)
                    people = store.people()
                    active?.let { current -> if (current.id == editId) active = people.firstOrNull { it.id == editId } }
                    personName = ""; editingPersonId = null; addPerson = false
                }
            }) { Text("حفظ", color = Green) } },
            dismissButton = { TextButton(onClick = { addPerson = false; personName = ""; editingPersonId = null }) { Text("إلغاء") } }
        )
        if (editingDocumentId != null) AlertDialog(
            onDismissRequest = { editingDocumentId = null; documentName = "" },
            title = { Text("إعادة تسمية الوثيقة") },
            text = {
                OutlinedTextField(
                    value = documentName,
                    onValueChange = { documentName = it },
                    singleLine = true,
                    label = { Text("اسم الوثيقة") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (documentName.isNotBlank()) {
                        store.renameDocument(editingDocumentId!!, documentName)
                        editingDocumentId = null
                        documentName = ""
                    }
                }) { Text("حفظ", color = Green) }
            },
            dismissButton = {
                TextButton(onClick = { editingDocumentId = null; documentName = "" }) { Text("إلغاء") }
            }
        )
        if (pendingDeleteRecordId != null) AlertDialog(
            onDismissRequest = { pendingDeleteRecordId = null },
            title = { Text("تأكيد حذف البيان") },
            text = { Text("سيُحذف هذا البيان من ملف الشخص. إذا كان مرفقاً فلن تُحذف النسخة الأصلية من تطبيق الملفات.") },
            confirmButton = {
                TextButton(onClick = {
                    val recordId = pendingDeleteRecordId!!
                    store.deleteRecord(recordId)
                    active?.let { records = store.records(it.id) }
                    people = store.people()
                    pendingDeleteRecordId = null
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteRecordId = null }) { Text("إلغاء") } }
        )
        if (addRecord && active != null) AlertDialog(
            onDismissRequest = { addRecord = false; label = ""; value = ""; editingRecordId = null },
            title = { Text(if (editingRecordId == null) "إضافة بيان إلى ${active!!.name}" else "تعديل البيان") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(label, { label = it }, label = { Text("نوع البيان: رقم هاتف، عنوان...") })
                    OutlinedTextField(value, { value = it }, label = { Text("القيمة") })
                }
            },
            confirmButton = { TextButton(onClick = {
                if (label.isNotBlank() && value.isNotBlank()) {
                    val editId = editingRecordId
                    if (editId == null) store.addRecord(active!!.id, label, value) else store.updateRecord(editId, label, value)
                    records = store.records(active!!.id)
                    label = ""; value = ""; editingRecordId = null; addRecord = false
                }
            }) { Text("حفظ مشفّر", color = Green) } },
            dismissButton = { TextButton(onClick = { addRecord = false; label = ""; value = ""; editingRecordId = null }) { Text("إلغاء") } }
        )
    }
    if (extractionPreview != null && active?.id == extractionPreview!!.personId) {
        val preview = extractionPreview!!
        val reviewedFields = remember(preview) { preview.fields.toMutableStateList() }
        AlertDialog(
            onDismissRequest = { extractionPreview = null },
            title = { Text("مراجعة البيانات المستخرجة") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(preview.fileName, color = Green, fontWeight = FontWeight.SemiBold)
                    Text("نوع المستند المتوقع: ${preview.documentType}")
                    if (reviewedFields.isEmpty()) {
                        Text("لم يتم التعرف على حقول يمكن حفظها. لم يُحفظ النص الخام كبيان.")
                    } else {
                        Text("راجع أسماء الحقول وقيمها، ثم احفظها. ستُربط كل قيمة بالمستند المصدر.")
                        reviewedFields.forEachIndexed { index, field ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                OutlinedTextField(value = field.label,
                                    onValueChange = { reviewedFields[index] = reviewedFields[index].copy(label = it) },
                                    label = { Text("اسم الحقل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = field.value,
                                    onValueChange = { reviewedFields[index] = reviewedFields[index].copy(value = it) },
                                    label = { Text("القيمة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = reviewedFields.any { it.label.isNotBlank() && it.value.isNotBlank() }, onClick = {
                    var saved = 0
                    var duplicates = 0
                    reviewedFields.forEach { field ->
                        if (field.label.isNotBlank() && field.value.isNotBlank()) {
                            if (store.addExtractedRecord(preview.personId, field.label, field.value, preview.documentRecordId)) saved++ else duplicates++
                        }
                    }
                    records = store.records(preview.personId)
                    people = store.people()
                    extractionPreview = null
                    attachmentStatus = "أُضيف $saved بياناً مرتبطاً بالمستند، وتم تجاوز $duplicates بيان مكرر."
                }) { Text("حفظ البيانات", color = Green) }
            },
            dismissButton = { TextButton(onClick = { extractionPreview = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun HomeDashboard(
    peopleCount: Int,
    recordCount: Int,
    documentCount: Int,
    recentPeople: List<PersonRow>,
    recentDocuments: List<DocumentRow>,
    onDocuments: () -> Unit,
    onAddPerson: () -> Unit,
    onOpenPerson: (PersonRow) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF12365F), Color(0xFF2459A6))),
                        RoundedCornerShape(22.dp)
                    )
                    .padding(horizontal = 17.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("مُستندي", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("كل وثائقك في مكان واحد", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("نظّم ملفات الأشخاص وابحث في بياناتك بسهولة.", color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodySmall)
                    Text("Powered by Alhrary", color = Color(0xFFFFD75E), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier.padding(start = 8.dp).size(34.dp).background(Color.White.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Description, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                HomeStatCard("الوثائق", documentCount.toString(), Modifier.weight(1f))
                HomeStatCard("الأشخاص", peopleCount.toString(), Modifier.weight(1f))
                HomeStatCard("البيانات", recordCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            Button(onClick = onAddPerson, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = MsColors.Primary)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("إضافة شخص جديد", fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            MsSectionHeader("أحدث الأشخاص")
        }
        if (recentPeople.isEmpty()) {
            item { EmptyTile("ابدأ بتنظيم ملفاتك", "انتقل إلى إدارة الأشخاص لإضافة أول ملف.") }
        } else {
            items(recentPeople, key = { "home-person-${it.id}" }) { person ->
                MsCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenPerson(person) }
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Color(0xFFEAF1FB), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, null, tint = Color(0xFF235DA8))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(person.name, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text("فتح الملف الشخصي", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ArrowBack, null, tint = Green)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أحدث الوثائق", color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDocuments) { Text("عرض الكل", color = Green) }
            }
        }
        if (recentDocuments.isEmpty()) {
            item { EmptyTile("لا توجد وثائق بعد", "أضف وثيقة من قسم إدارة الوثائق لتظهر هنا.") }
        } else {
            items(recentDocuments, key = { "home-document-${it.id}" }) { document ->
                MsCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDocuments
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Description, null, tint = Color(0xFF2459A6), modifier = Modifier.size(27.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(document.label, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(document.personName, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ArrowBack, null, tint = Muted)
                    }
                }
            }
        }
        item {
            Text("Powered by Ahmed Alhrary", modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                color = MsColors.TextSecondary, style = MaterialTheme.typography.labelSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun HomeStatCard(title: String, value: String, modifier: Modifier) {
    MsStatCard(label = title, value = value, modifier = modifier)
}

@Composable
private fun HomeActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(GreenSoft, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Green)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(subtitle, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun SummaryTile(title: String, value: String, modifier: Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Green)
            Text(title, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PersonTile(person: PersonRow, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    MsCard(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(GreenSoft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Person, null, tint = Green)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(person.name, color = if (person.unreadable) MaterialTheme.colorScheme.error else Ink, fontWeight = FontWeight.SemiBold)
                Text(if (person.unreadable) "تعذر فك التشفير؛ لا تحذف إلا إذا أردت إزالة هذا السجل" else "ملف شخصي مستقل", color = if (person.unreadable) MaterialTheme.colorScheme.error else Muted, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpen) { Text("فتح", color = Green) }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "تعديل بيانات الشخص", tint = Green) }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "حذف", tint = Muted) }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("حذف ملف ${person.name}؟") },
        text = { Text("سيُحذف الشخص وجميع بياناته ومراجع مرفقاته من مُستندي. لا يمكن التراجع عن ذلك.") },
        confirmButton = {
            TextButton(onClick = { onDelete(); confirmDelete = false }) {
                Text("حذف نهائي", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } }
    )
}

@Composable
private fun DrawerOption(label: String, selected: Boolean = false, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun EmptyTile(title: String, subtitle: String) {
    MsEmptyState(
        title = title,
        message = subtitle,
        modifier = Modifier
            .fillMaxWidth()
            .background(MsColors.Surface, RoundedCornerShape(MsDimens.CardRadius)),
        icon = Icons.Default.FolderOpen
    )
}


/** Search implementation is isolated so its Arabic normalization can be unit-tested. */
private fun normalizeArabic(input: String): String = ArabicSearch.normalize(input)

private fun isCopyField(label: String): Boolean = ArabicSearch.isSensitiveCopyField(label)

private fun itemMatchesQuestion(question: String, row: DataRow): Boolean =
    ArabicSearch.matches(question, row.label, row.value)

private fun matchesVoiceRequest(spoken: String, row: DataRow): Boolean =
    ArabicSearch.matches(spoken, row.label, row.value)

@Composable
private fun MostanadiSplash(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(2000)
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_mostanadi),
                contentDescription = "شعار مُستندي",
                modifier = Modifier.size(210.dp)
            )
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp),
                color = Color(0xFFC6A533),
                strokeWidth = 3.dp
            )
        }
    }
}
