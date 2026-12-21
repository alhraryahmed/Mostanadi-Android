package ly.mostanadi.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.mostanadi.app.core.search.ArabicSearch
import ly.mostanadi.app.data.files.DocumentVaultManager
import ly.mostanadi.app.data.model.AutoLockTimeout
import ly.mostanadi.app.data.model.DataRow
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.data.model.ThemeMode
import ly.mostanadi.app.ui.components.MsFloatingNavBar
import ly.mostanadi.app.ui.components.MsPersonAvatar
import ly.mostanadi.app.ui.components.NavTab
import ly.mostanadi.app.ui.components.copyToClipboard
import ly.mostanadi.app.ui.screens.BiometricLockScreen
import ly.mostanadi.app.ui.screens.DocumentsScreen
import ly.mostanadi.app.ui.screens.ExtractionReviewSheet
import ly.mostanadi.app.ui.screens.FastBrandSplash
import ly.mostanadi.app.ui.screens.HomeScreen
import ly.mostanadi.app.ui.screens.PeopleScreen
import ly.mostanadi.app.ui.screens.PersonDetailScreen
import ly.mostanadi.app.ui.screens.SettingsSheet
import ly.mostanadi.app.ui.state.MostanadiViewModel
import ly.mostanadi.app.ui.theme.MostanadiTheme
import ly.mostanadi.app.ui.theme.MsTheme
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MostanadiApp(
    onSecureScreenChanged: (Boolean) -> Unit,
    vm: MostanadiViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val prefs = remember { context.getSharedPreferences("mostanadi_settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val state by vm.state.collectAsStateWithLifecycle()

    // Preferences
    var themeMode by remember { mutableStateOf(ThemeMode.fromKey(prefs.getString("theme_mode", null))) }
    var biometricEnabled by remember { mutableStateOf(prefs.getBoolean("biometric_enabled", false)) }
    var autoLockTimeout by remember { mutableStateOf(AutoLockTimeout.fromKey(prefs.getString("auto_lock_timeout", null))) }
    var secureScreenEnabled by remember { mutableStateOf(prefs.getBoolean("secure_screen", true)) }

    // App lock lifecycle
    var showSplash by remember { mutableStateOf(true) }
    var appUnlocked by remember { mutableStateOf(!biometricEnabled) }
    var biometricMessage by remember { mutableStateOf("") }
    var pendingBiometricAction by remember { mutableStateOf<String?>(null) }
    var stoppedAtMillis by remember { mutableLongStateOf(0L) }
    var suppressNextAutoLock by remember { mutableStateOf(false) }

    // Navigation & modals
    var selectedTab by remember { mutableStateOf(NavTab.HOME) }
    var docFilterCategory by remember { mutableStateOf<DocumentCategory?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showMicPermissionDialog by remember { mutableStateOf(false) }

    // Add/Edit Person dialog
    var personDialogOpen by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<PersonRow?>(null) }
    var personNameInput by remember { mutableStateOf("") }

    // Add/Edit Record dialog
    var recordDialogOpen by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<DataRow?>(null) }
    var recordLabelInput by remember { mutableStateOf("") }
    var recordValueInput by remember { mutableStateOf("") }

    // Scan source sheet
    var showScanSheet by remember { mutableStateOf(false) }
    var scanTargetPersonId by remember { mutableStateOf<Long?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraPersonId by remember { mutableStateOf<Long?>(null) }

    // Search & voice state for active person
    var personSearchQuery by remember { mutableStateOf("") }
    var voiceResultIds by remember { mutableStateOf<Set<Long>?>(null) }
    var voiceListening by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("") }

    // Apply FLAG_SECURE immediately
    LaunchedEffect(secureScreenEnabled) {
        onSecureScreenChanged(secureScreenEnabled)
    }

    // Collect ViewModel feedback messages with Undo support
    LaunchedEffect(Unit) {
        vm.feedback.collect { fb ->
            val result = snackbarHostState.showSnackbar(
                message = fb.message,
                actionLabel = if (fb.undoRecord != null) "تراجع" else null,
                duration = if (fb.undoRecord != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && fb.undoRecord != null) {
                vm.undoDeleteRecord(fb.undoRecord)
            }
        }
    }

    // Modern Biometric API (supports BIOMETRIC_STRONG or DEVICE_CREDENTIAL cleanly)
    val allowedAuthenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(allowedAuthenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
    val biometricPrompt = remember(activity) {
        activity?.let { act ->
            BiometricPrompt(
                act,
                ContextCompat.getMainExecutor(act),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        when (pendingBiometricAction) {
                            "enable" -> {
                                prefs.edit().putBoolean("biometric_enabled", true).apply()
                                biometricEnabled = true
                                appUnlocked = true
                                biometricMessage = "تم تفعيل قفل التطبيق."
                            }
                            "disable" -> {
                                prefs.edit().putBoolean("biometric_enabled", false).apply()
                                biometricEnabled = false
                                appUnlocked = true
                                biometricMessage = "تم إيقاف قفل التطبيق."
                            }
                            else -> {
                                appUnlocked = true
                                biometricMessage = ""
                            }
                        }
                        pendingBiometricAction = null
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        pendingBiometricAction = null
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            biometricMessage = "لم يكتمل التحقق: $errString"
                        }
                    }

                    override fun onAuthenticationFailed() {
                        biometricMessage = "لم يتم التعرف على البصمة. حاول مرة أخرى."
                    }
                }
            )
        }
    }

    fun authenticate(title: String = "فتح مُستندي", subtitle: String = "تحقق من هويتك للمتابعة") {
        val prompt = biometricPrompt ?: return
        if (!biometricAvailable) {
            biometricMessage = "لا توجد بصمة أو رمز قفل مفعّل على الجهاز."
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        prompt.authenticate(info)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, biometricEnabled, autoLockTimeout) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (biometricEnabled) {
                        if (suppressNextAutoLock) {
                            // Returning from camera, file picker, speech, or preview viewer.
                            stoppedAtMillis = 0L
                        } else {
                            stoppedAtMillis = System.currentTimeMillis()
                            if (autoLockTimeout == AutoLockTimeout.IMMEDIATE) {
                                appUnlocked = false
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (suppressNextAutoLock) {
                        suppressNextAutoLock = false
                    } else if (biometricEnabled && stoppedAtMillis > 0L) {
                        val elapsed = System.currentTimeMillis() - stoppedAtMillis
                        if (elapsed >= autoLockTimeout.millis) {
                            appUnlocked = false
                        }
                        stoppedAtMillis = 0L
                    }
                    if (biometricEnabled && !appUnlocked && !showSplash) {
                        authenticate()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Modern Activity Result Launchers
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetId = scanTargetPersonId ?: state.activePerson?.id
        if (uri != null && targetId != null) {
            vm.importAndScanUri(targetId, uri)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        val targetId = pendingCameraPersonId
        pendingCameraFile = null
        pendingCameraPersonId = null
        if (success && file != null && file.exists() && targetId != null) {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                DocumentVaultManager.authority(context),
                file
            )
            vm.importAndScanUri(targetId, uri, defaultName = "مسح ضوئي ${System.currentTimeMillis() % 10000}.jpg")
        } else {
            file?.delete()
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        voiceListening = false
        val alternatives = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            .orEmpty()
        if (result.resultCode == Activity.RESULT_OK && alternatives.isNotEmpty()) {
            val bestQuery = ArabicSearch.bestVoiceQuery(alternatives) ?: alternatives.first().trim()
            personSearchQuery = bestQuery
            val matchedIds = state.activeRecords
                .filter { row -> alternatives.any { phrase -> ArabicSearch.matches(phrase, row.label, row.value) } }
                .map { it.id }
                .toSet()
            voiceResultIds = matchedIds
            voiceStatus = if (matchedIds.isEmpty()) {
                "لم أجد نتيجة مطابقة لـ «$bestQuery»."
            } else {
                "تم العثور على ${matchedIds.size} نتيجة."
            }
        } else {
            voiceStatus = "لم يُلتقط صوت. حاول مجدداً أو استخدم البحث الكتابي."
        }
    }

    fun launchSpeechRecognition() {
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
            suppressNextAutoLock = true
            voiceListening = true
            voiceStatus = "جارٍ الاستماع…"
            speechLauncher.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            suppressNextAutoLock = false
            voiceListening = false
            voiceStatus = "لا توجد خدمة تعرف صوتي على الجهاز. استخدم البحث الكتابي."
        } catch (_: Exception) {
            suppressNextAutoLock = false
            voiceListening = false
            voiceStatus = "تعذر تشغيل الميكروفون."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showMicPermissionDialog = false
            launchSpeechRecognition()
        } else {
            showMicPermissionDialog = true
        }
    }

    fun openDocumentExternally(doc: DocumentRow) {
        scope.launch {
            runCatching {
                val (uri, mime) = withContext(Dispatchers.IO) {
                    DocumentVaultManager.preparePreviewUri(context, doc)
                }
                val viewIntent = DocumentVaultManager.buildViewIntent(context, uri, mime, doc.title)
                suppressNextAutoLock = true
                context.startActivity(viewIntent)
            }.onFailure { err ->
                suppressNextAutoLock = false
                snackbarHostState.showSnackbar(
                    err.localizedMessage ?: "تعذر فتح الوثيقة. تأكد من وجود تطبيق مناسب لفتحها."
                )
            }
        }
    }

    fun triggerScan(defaultPersonId: Long? = state.activePerson?.id) {
        if (state.people.isEmpty()) {
            editingPerson = null
            personNameInput = ""
            personDialogOpen = true
            scope.launch { snackbarHostState.showSnackbar("أضف شخصاً أولاً لحفظ الوثيقة داخل ملفه.") }
            return
        }
        scanTargetPersonId = defaultPersonId ?: state.people.firstOrNull { !it.unreadable }?.id
        showScanSheet = true
    }

    MostanadiTheme(themeMode = themeMode) {
        val palette = MsTheme.colors

        Box(Modifier.fillMaxSize().background(palette.background)) {
            Scaffold(
                containerColor = palette.background,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = if (state.activePerson == null) 88.dp else 16.dp)
                    )
                }
            ) { innerPadding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    val activePerson = state.activePerson
                    AnimatedContent(
                        targetState = activePerson to selectedTab,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "main-content"
                    ) { (person, tab) ->
                        if (person != null) {
                            PersonDetailScreen(
                                person = person,
                                records = state.activeRecords,
                                documents = state.activeDocuments,
                                searchQuery = personSearchQuery,
                                voiceResultIds = voiceResultIds,
                                voiceListening = voiceListening,
                                voiceStatus = voiceStatus,
                                onSearchChange = {
                                    personSearchQuery = it
                                    voiceResultIds = null
                                    voiceStatus = ""
                                },
                                onVoiceSearch = {
                                    if (ContextCompat.checkSelfPermission(
                                            context,
                                            android.Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) {
                                        launchSpeechRecognition()
                                    } else {
                                        micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onBack = {
                                    personSearchQuery = ""
                                    voiceResultIds = null
                                    voiceStatus = ""
                                    vm.closePerson()
                                },
                                onAddRecord = {
                                    editingRecord = null
                                    recordLabelInput = ""
                                    recordValueInput = ""
                                    recordDialogOpen = true
                                },
                                onScanDocument = { triggerScan(person.id) },
                                onCopyRecord = { row ->
                                    copyToClipboard(
                                        context = context,
                                        label = row.label,
                                        value = row.value,
                                        isSensitive = ArabicSearch.isSensitiveCopyField(row.label)
                                    )
                                    scope.launch { snackbarHostState.showSnackbar("تم نسخ «${row.label}».") }
                                },
                                onEditRecord = { row ->
                                    editingRecord = row
                                    recordLabelInput = row.label
                                    recordValueInput = row.value
                                    recordDialogOpen = true
                                },
                                onDeleteRecord = { row -> vm.deleteRecord(row) },
                                onOpenDocument = { doc -> openDocumentExternally(doc) },
                                onRescanDocument = { doc -> vm.rescanDocument(doc) },
                                onDeleteDocument = { doc -> vm.deleteDocument(doc) }
                            )
                        } else {
                            when (tab) {
                                NavTab.HOME -> HomeScreen(
                                    summary = state.summary,
                                    recentPeople = state.people.take(8),
                                    recentDocuments = state.documents.take(5),
                                    biometricEnabled = biometricEnabled,
                                    onQuickScan = { triggerScan(null) },
                                    onAddPerson = {
                                        editingPerson = null
                                        personNameInput = ""
                                        personDialogOpen = true
                                    },
                                    onQuickSearch = {
                                        val first = state.people.firstOrNull { !it.unreadable }
                                        if (first != null) {
                                            personSearchQuery = ""
                                            voiceResultIds = null
                                            voiceStatus = ""
                                            vm.openPerson(first)
                                        } else {
                                            selectedTab = NavTab.PEOPLE
                                        }
                                    },
                                    onOpenSettings = {
                                        biometricMessage = ""
                                        showSettings = true
                                    },
                                    onOpenPeople = { selectedTab = NavTab.PEOPLE },
                                    onOpenPerson = { p ->
                                        personSearchQuery = ""
                                        voiceResultIds = null
                                        voiceStatus = ""
                                        vm.openPerson(p)
                                    },
                                    onOpenDocuments = { cat ->
                                        docFilterCategory = cat
                                        selectedTab = NavTab.DOCUMENTS
                                    },
                                    onOpenDocumentFile = { doc -> openDocumentExternally(doc) }
                                )

                                NavTab.PEOPLE -> PeopleScreen(
                                    people = state.people,
                                    onOpenPerson = { p ->
                                        personSearchQuery = ""
                                        voiceResultIds = null
                                        voiceStatus = ""
                                        vm.openPerson(p)
                                    },
                                    onAddPerson = {
                                        editingPerson = null
                                        personNameInput = ""
                                        personDialogOpen = true
                                    },
                                    onEditPerson = { p ->
                                        editingPerson = p
                                        personNameInput = p.name
                                        personDialogOpen = true
                                    },
                                    onDeletePerson = { p -> vm.deletePerson(p) }
                                )

                                NavTab.DOCUMENTS -> DocumentsScreen(
                                    documents = state.documents,
                                    people = state.people,
                                    selectedCategory = docFilterCategory,
                                    onSelectCategory = { docFilterCategory = it },
                                    onQuickScan = { triggerScan(null) },
                                    onOpenDocument = { doc -> openDocumentExternally(doc) },
                                    onRescanDocument = { doc -> vm.rescanDocument(doc) },
                                    onRenameDocument = { doc, name -> vm.renameDocument(doc, name) },
                                    onRecategorizeDocument = { doc, cat -> vm.recategorizeDocument(doc, cat) },
                                    onMoveDocument = { doc, targetId -> vm.moveDocument(doc, targetId) },
                                    onDeleteDocument = { doc -> vm.deleteDocument(doc) }
                                )
                            }
                        }
                    }

                    // Floating pill dock (only on top-level tabs)
                    if (activePerson == null) {
                        MsFloatingNavBar(
                            selectedTab = selectedTab,
                            onSelect = { selectedTab = it },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }

            // Local OCR Progress Overlay
            state.scanProgress?.let { progress ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.background.copy(alpha = 0.85f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.hairline),
                        modifier = Modifier.padding(28.dp).fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = progress.message,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            if (progress.totalPages > 1) {
                                LinearProgressIndicator(
                                    progress = { progress.currentPage.toFloat() / progress.totalPages.coerceAtLeast(1) },
                                    color = palette.accent,
                                    trackColor = palette.accentSoft,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Text(
                                text = "تتم المعالجة محلياً دون إرسال أي بيانات للخارج",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                    }
                }
            }

            // Scan Source Sheet (Camera vs File Picker + Person Selector)
            if (showScanSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showScanSheet = false },
                    containerColor = palette.background,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "إضافة ومسح مستند",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.ink,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.people.size > 1 && state.activePerson == null) {
                            Text("اختر الملف الشخصي:", style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.people.filter { !it.unreadable }.take(4).forEach { p ->
                                    val selected = scanTargetPersonId == p.id
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) palette.accentSoft else palette.surface,
                                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.hairline),
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                            scanTargetPersonId = p.id
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            MsPersonAvatar(name = p.name, size = 32.dp)
                                            Text(
                                                p.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) palette.accent else palette.ink
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable {
                                    val targetId = scanTargetPersonId ?: return@clickable
                                    showScanSheet = false
                                    runCatching {
                                        val (file, uri) = DocumentVaultManager.createCameraCaptureTarget(context)
                                        pendingCameraFile = file
                                        pendingCameraPersonId = targetId
                                        suppressNextAutoLock = true
                                        cameraCaptureLauncher.launch(uri)
                                    }.onFailure {
                                        suppressNextAutoLock = false
                                        scope.launch { snackbarHostState.showSnackbar("تعذر فتح الكاميرا.") }
                                    }
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 20.dp, horizontal = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, null, tint = palette.accent, modifier = Modifier.size(28.dp))
                                    Text("تصوير بالكاميرا", style = MaterialTheme.typography.labelLarge, color = palette.ink)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable {
                                    showScanSheet = false
                                    suppressNextAutoLock = true
                                    documentPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 20.dp, horizontal = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.FileOpen, null, tint = palette.ink, modifier = Modifier.size(28.dp))
                                    Text("صورة أو PDF", style = MaterialTheme.typography.labelLarge, color = palette.ink)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            // Structured OCR Review Sheet
            state.extractionResult?.let { result ->
                ExtractionReviewSheet(
                    result = result,
                    onDismiss = { vm.dismissExtraction() },
                    onConfirm = { category, fields, saveRaw ->
                        vm.commitExtraction(category, fields, saveRaw)
                    }
                )
            }

            // Settings Sheet
            if (showSettings) {
                SettingsSheet(
                    biometricEnabled = biometricEnabled,
                    biometricAvailable = biometricAvailable,
                    biometricMessage = biometricMessage,
                    autoLockTimeout = autoLockTimeout,
                    secureScreenEnabled = secureScreenEnabled,
                    themeMode = themeMode,
                    storageBytes = state.summary.totalStorageBytes,
                    onDismiss = { showSettings = false; biometricMessage = "" },
                    onToggleBiometric = { enable ->
                        biometricMessage = ""
                        if (!biometricAvailable) {
                            biometricMessage = "أضف بصمة أو رمز قفل في إعدادات الجهاز أولاً."
                        } else {
                            pendingBiometricAction = if (enable) "enable" else "disable"
                            authenticate(
                                title = if (enable) "تفعيل قفل التطبيق" else "إيقاف قفل التطبيق",
                                subtitle = "أكد هويتك للمتابعة"
                            )
                        }
                    },
                    onSelectAutoLock = { timeout ->
                        autoLockTimeout = timeout
                        prefs.edit().putString("auto_lock_timeout", timeout.key).apply()
                    },
                    onToggleSecureScreen = { enabled ->
                        secureScreenEnabled = enabled
                        prefs.edit().putBoolean("secure_screen", enabled).apply()
                    },
                    onSelectTheme = { mode ->
                        themeMode = mode
                        prefs.edit().putString("theme_mode", mode.key).apply()
                    },
                    onClearCache = { vm.clearEphemeralCache() }
                )
            }

            // Add/Edit Person Dialog
            if (personDialogOpen) {
                AlertDialog(
                    onDismissRequest = { personDialogOpen = false },
                    title = { Text(if (editingPerson == null) "إضافة شخص جديد" else "تعديل الاسم") },
                    text = {
                        OutlinedTextField(
                            value = personNameInput,
                            onValueChange = { personNameInput = it },
                            singleLine = true,
                            label = { Text("الاسم الكامل") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (personNameInput.isNotBlank()) {
                                val target = editingPerson
                                if (target == null) vm.addPerson(personNameInput, openAfter = false)
                                else vm.updatePerson(target.id, personNameInput)
                                personDialogOpen = false
                            }
                        }) { Text("حفظ", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                    },
                    dismissButton = {
                        TextButton(onClick = { personDialogOpen = false }) { Text("إلغاء", color = palette.inkSecondary) }
                    },
                    containerColor = palette.surface,
                    shape = RoundedCornerShape(22.dp)
                )
            }

            // Add/Edit Record Dialog
            if (recordDialogOpen && state.activePerson != null) {
                val active = state.activePerson!!
                AlertDialog(
                    onDismissRequest = { recordDialogOpen = false },
                    title = { Text(if (editingRecord == null) "إضافة بيان" else "تعديل البيان") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = recordLabelInput,
                                onValueChange = { recordLabelInput = it },
                                singleLine = true,
                                label = { Text("النوع (مثلاً: رقم الهاتف، العنوان)") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = recordValueInput,
                                onValueChange = { recordValueInput = it },
                                label = { Text("القيمة") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            if (recordLabelInput.isNotBlank() && recordValueInput.isNotBlank()) {
                                val edit = editingRecord
                                if (edit == null) vm.addRecord(active.id, recordLabelInput, recordValueInput)
                                else vm.updateRecord(edit.id, recordLabelInput, recordValueInput)
                                recordDialogOpen = false
                            }
                        }) { Text("حفظ مشفّر", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                    },
                    dismissButton = {
                        TextButton(onClick = { recordDialogOpen = false }) { Text("إلغاء", color = palette.inkSecondary) }
                    },
                    containerColor = palette.surface,
                    shape = RoundedCornerShape(22.dp)
                )
            }

            // Microphone permission explanation dialog
            if (showMicPermissionDialog) {
                AlertDialog(
                    onDismissRequest = { showMicPermissionDialog = false },
                    title = { Text("إذن الميكروفون") },
                    text = { Text("لتفعيل البحث الصوتي، اسمح لمُستندي باستخدام الميكروفون من إعدادات التطبيق.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showMicPermissionDialog = false
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                )
                            }
                        }) { Text("فتح الإعدادات", color = palette.accent) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showMicPermissionDialog = false }) { Text("إغلاق", color = palette.inkSecondary) }
                    },
                    containerColor = palette.surface,
                    shape = RoundedCornerShape(22.dp)
                )
            }

            // Biometric Lock Overlay
            if (biometricEnabled && !appUnlocked) {
                BiometricLockScreen(
                    message = biometricMessage,
                    onUnlock = { authenticate() }
                )
            }

            // Fast crisp splash
            if (showSplash) {
                FastBrandSplash {
                    showSplash = false
                    if (biometricEnabled && !appUnlocked) authenticate()
                }
            }
        }
    }
}
