package ly.mostanadi.app

import android.content.ContentValues
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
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

private data class ExtractedPreview(val personId: Long, val fileName: String, val documentRecordId: Long, val documentType: String, val fields: List<ExtractedField>, val warnings: List<String> = emptyList())

class MainActivity : FragmentActivity() {
    private var attachmentResult: ((Uri?) -> Unit)? = null
    private var speechResult: ((Int, Intent?) -> Unit)? = null
    private var microphonePermissionResult: ((Boolean) -> Unit)? = null
    private lateinit var secureStore: SecureStore

    fun setAttachmentResultHandler(handler: (Uri?) -> Unit) { attachmentResult = handler }
    fun setSpeechResultHandler(handler: (Int, Intent?) -> Unit) { speechResult = handler }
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

    /**
     * Launch Android's standard speech-recognition activity.
     * This restores the familiar recording screen and lets the installed system
     * recognizer handle microphone capture and Arabic language support.
     */
    fun openSpeechRecognizer(intent: Intent) {
        if (intent.resolveActivity(packageManager) == null) {
            throw android.content.ActivityNotFoundException("لا يوجد تطبيق للتعرف الصوتي على هذا الجهاز")
        }
        startActivityForResult(intent, REQUEST_SPEECH)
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

    override fun onResume() {
        super.onResume()
        if (::secureStore.isInitialized) secureStore.cleanupAttachmentPreviews()
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartedAt = android.os.SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            android.os.SystemClock.uptimeMillis() - splashStartedAt < 0L
        }
        super.onCreate(savedInstanceState)
        secureStore = SecureStore(this)
        setContent { MostanadiApp(secureStore) }
    }

    companion object {
        private const val REQUEST_ATTACHMENT = 4101
        private const val REQUEST_SPEECH = 4102
        private const val REQUEST_MICROPHONE = 4103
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
            val ownerId = active!!.id
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "مرفق"
            attachmentStatus = "جارٍ حفظ المرفق بتشفير محلي…"
            scope.launch {
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { }
                        ?: throw IllegalStateException("تعذر الوصول إلى الملف المختار")
                    val sourceDocumentId = withContext(Dispatchers.IO) {
                        store.addEncryptedAttachment(ownerId, displayName, uri)
                    }
                    records = store.records(ownerId)
                    attachmentStatus = "حُفظ المرفق مشفراً على الجهاز. جارٍ استخراج النص محلياً…"
                    val extraction = withContext(Dispatchers.IO) {
                        runCatching { DocumentReader.extractDetailed(context.applicationContext, uri) }
                    }
                    if (active?.id != ownerId) {
                        attachmentStatus = "اكتملت معالجة المستند السابق. افتح ملف صاحبه لمراجعة النتيجة."
                    } else if (extraction.isFailure) {
                        extractionPreview = null
                        attachmentStatus = "حُفظ المرفق مشفراً، لكن تعذر استخراج النص. يمكنك فتح الملف دون فقدانه."
                    } else {
                        val result = extraction.getOrThrow()
                        if (result.text.isBlank()) {
                            attachmentStatus = "حُفظ المرفق مشفراً، لكن لم يُعثر على نص قابل للاستخراج. قد يكون ممسوحاً ضوئياً أو محمياً."
                        } else {
                            val extractedFields = DocumentReader.fields(result.text)
                            extractionPreview = ExtractedPreview(
                                ownerId, displayName, sourceDocumentId,
                                DocumentReader.documentType(result.text), extractedFields, result.warnings
                            )
                            attachmentStatus = if (extractedFields.isEmpty()) {
                                "تمت قراءة الملف، لكن لم نتعرف على حقول مفيدة. لم يُحفظ النص الخام كبيان."
                            } else {
                                "تم التعرف على ${extractedFields.size} حقلاً. راجعها قبل إضافتها إلى بيانات الملف."
                            }
                        }
                    }
                } catch (error: Exception) {
                    android.util.Log.e("MostanadiAttachment", "Encrypted attachment import failed", error)
                    attachmentStatus = "تعذر حفظ المرفق: ${error.localizedMessage ?: "خطأ غير معروف"}."
                }
            }
        }
    }
    activity.setSpeechResultHandler { resultCode, resultData ->
        voiceListening = false
        voicePartialText = ""
        try {
            val alternatives = resultData
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                .orEmpty()
            if (resultCode == android.app.Activity.RESULT_OK && alternatives.isNotEmpty()) {
                val spokenQuery = (ArabicSearch.bestVoiceQuery(alternatives) ?: alternatives.first()).trim()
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
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث باللهجة الليبية واذكر البيانات المطلوبة")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            voicePartialText = ""
            voiceListening = true
            voiceStatus = "جارٍ الاستماع إلى طلبك…"
            activity.openSpeechRecognizer(intent)
        } catch (error: SecurityException) {
            voiceListening = false
            voiceStatus = "يلزم السماح باستخدام الميكروفون. راجع أذونات تطبيق مُستندي."
            showMicPermissionDialog = true
            android.util.Log.e("MostanadiVoice", "Microphone permission denied", error)
        } catch (error: android.content.ActivityNotFoundException) {
            voiceListening = false
            voiceStatus = "لا يوجد تطبيق للتعرف الصوتي مثبت أو متاح على هذا الجهاز."
        } catch (error: Exception) {
            voiceListening = false
            android.util.Log.e("MostanadiVoice", "Unable to launch system speech recognizer", error)
            voiceStatus = error.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "تعذر فتح التسجيل الصوتي. يمكنك استخدام البحث الكتابي."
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
                        Modifier.fillMaxWidth().statusBarsPadding().background(Brush.linearGradient(listOf(Color(0xFF102B4E), Color(0xFF2459A6)))).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showMenu = !showMenu }, modifier = Modifier.size(48.dp).background(Color.White.copy(alpha = 0.14f), CircleShape)) {
                            Text("☰", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        }
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("مُستندي", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                            Box(Modifier.padding(top = 3.dp).width(42.dp).height(3.dp).background(MsColors.LogoGold, RoundedCornerShape(4.dp)))
                            Text("إدارة وثائقك بكل سهولة", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.width(14.dp))
                        IconButton(onClick = { if (active == null) { section = "people"; peopleSearch = "" } else { search = ""; voiceResultIds = null } },
                            modifier = Modifier.size(48.dp).background(Color.White.copy(alpha = 0.14f), CircleShape)) {
                            Icon(Icons.Default.Search, "بحث", tint = Color.White)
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
                                                        val openedUri = store.openAttachmentUri(doc.uri)
                                                        val type = store.attachmentMimeType(doc.uri, doc.label.removePrefix("مرفق:").trim())
                                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            setDataAndType(openedUri, type)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                            clipData = ClipData.newUri(context.contentResolver, "مرفق مُستندي", openedUri)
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
                            if (voiceListening || voiceStatus.isNotBlank()) {
                                MsCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        MsVoiceWaveform(
                                            isListening = voiceListening,
                                            description = if (voiceListening) "جارٍ الاستماع" else "انتهى التسجيل",
                                            color = if (voiceListening) MsColors.Primary else MsColors.LogoGold
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(if (voiceListening) "التسجيل الصوتي نشط" else "نتيجة التسجيل",
                                                color = MsColors.Title, fontWeight = FontWeight.SemiBold)
                                            Text(voicePartialText.ifBlank { voiceStatus },
                                                color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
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
                                                                val openedUri = store.openAttachmentUri(sourceUri)
                                                                val mime = store.attachmentMimeType(sourceUri, sourceUri.lastPathSegment.orEmpty())
                                                                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                                                    setDataAndType(openedUri, mime)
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
                        Row(Modifier.fillMaxWidth().background(Color(0xFF102B4E), RoundedCornerShape(26.dp))
                            .border(1.dp, Color(0xFF365578), RoundedCornerShape(26.dp)).padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            val navItems = listOf(Triple("home", "الرئيسية", Icons.Default.Home),
                                Triple("people", "إدارة الأشخاص", Icons.Default.Person),
                                Triple("documents", "إدارة الوثائق", Icons.Default.Description))
                            navItems.forEach { item ->
                                val selected = active == null && section == item.first
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) Color(0xFF315B89) else Color.Transparent)
                                    .clickable { active = null; section = item.first; showMenu = false }
                                    .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(item.third, item.second, tint = if (selected) MsColors.LogoGold else Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(23.dp))
                                    Text(item.second, color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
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
                                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF102B4E), Color(0xFF2459A6))), RoundedCornerShape(18.dp)).padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("مُستندي", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                                    Text("إدارة وثائقك وبياناتك", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { showMenu = false }) {
                                    Text("×", color = MsColors.LogoGold, style = MaterialTheme.typography.headlineMedium)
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
                     if (preview.warnings.isNotEmpty()) {
                         Text("ملاحظات المعالجة:", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                         preview.warnings.take(5).forEach { warning ->
                             Text("• $warning", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                         }
                         if (preview.warnings.size > 5) Text("وملاحظات أخرى: ${preview.warnings.size - 5}", style = MaterialTheme.typography.labelSmall)
                     }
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
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 190.dp)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF102B4E), Color(0xFF2459A6))),
                        RoundedCornerShape(28.dp)
                    )
                    .padding(22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                "مساحة خاصة وآمنة",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Default.Lock, contentDescription = null,
                            tint = MsColors.LogoGold, modifier = Modifier.size(25.dp))
                    }
                    Text(
                        "كل وثائقك في مكان واحد",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "نظّم ملفات الأشخاص، واربط كل مستند بصاحبه، وابحث في بياناتك بسهولة.",
                        color = Color.White.copy(alpha = 0.84f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp).height(3.dp)
                            .background(MsColors.LogoGold, RoundedCornerShape(3.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text("مُستندي — بياناتك تبقى على جهازك",
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item {
            Text("ملخص ملفاتك", color = MsColors.Title, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                HomeStatCard("الأشخاص", peopleCount.toString(), Modifier.weight(1f))
                HomeStatCard("الوثائق", documentCount.toString(), Modifier.weight(1f))
                HomeStatCard("البيانات", recordCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            Text("الوصول السريع", color = MsColors.Title, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeActionCard("إضافة شخص", "إنشاء ملف جديد", Icons.Default.Add,
                    Modifier.weight(1f), onAddPerson)
                HomeActionCard("الوثائق", "استعراض المرفقات", Icons.Default.Description,
                    Modifier.weight(1f), onDocuments)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أحدث الأشخاص", color = MsColors.Title, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onAddPerson) { Text("إضافة", color = MsColors.Primary) }
            }
        }
        if (recentPeople.isEmpty()) {
            item { EmptyTile("ابدأ بتنظيم ملفاتك", "أضف أول شخص لإنشاء ملف مستقل لوثائقه وبياناته.") }
        } else {
            items(recentPeople, key = { "home-person-" + it.id }) { person ->
                MsCard(modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenPerson(person) }, contentPadding = 16.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).background(MsColors.PrimaryContainer,
                            RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, null, tint = MsColors.Primary,
                                modifier = Modifier.size(25.dp))
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(person.name, color = Ink, fontWeight = FontWeight.Bold)
                            Text("ملف شخصي · اضغط لعرض التفاصيل", color = Muted,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ArrowBack, null, tint = MsColors.LogoGold)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("أحدث الوثائق", color = MsColors.Title, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDocuments) { Text("عرض الكل", color = MsColors.Primary) }
            }
        }
        if (recentDocuments.isEmpty()) {
            item { EmptyTile("لا توجد وثائق بعد", "أرفق صورة أو ملف PDF من داخل ملف الشخص.") }
        } else {
            items(recentDocuments, key = { "home-document-" + it.id }) { document ->
                MsCard(modifier = Modifier.fillMaxWidth(), onClick = onDocuments,
                    contentPadding = 16.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).background(Color(0xFFFFF6DF),
                            RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Description, null, tint = Color(0xFF9A7416),
                                modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(document.label, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(document.personName, color = Muted,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ArrowBack, null, tint = Muted)
                    }
                }
            }
        }
        item {
            Text("مُستندي · خصوصيتك أولاً",
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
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
