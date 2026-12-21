package ly.mostanadi.app.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.mostanadi.app.core.search.ArabicSearch
import ly.mostanadi.app.data.db.SecureStore
import ly.mostanadi.app.data.files.DocumentVaultManager
import ly.mostanadi.app.data.model.DataRow
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.ExtractedField
import ly.mostanadi.app.data.model.ExtractionResult
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.data.model.ScanProgress
import ly.mostanadi.app.data.model.VaultSummary
import ly.mostanadi.app.data.ocr.DocumentParser
import ly.mostanadi.app.data.ocr.DocumentReader
import java.io.File

data class UiFeedback(
    val message: String,
    val undoRecord: DataRow? = null
)

data class VaultUiState(
    val isLoading: Boolean = true,
    val people: List<PersonRow> = emptyList(),
    val documents: List<DocumentRow> = emptyList(),
    val summary: VaultSummary = VaultSummary(),
    val activePerson: PersonRow? = null,
    val activeRecords: List<DataRow> = emptyList(),
    val activeDocuments: List<DocumentRow> = emptyList(),
    val scanProgress: ScanProgress? = null,
    val extractionResult: ExtractionResult? = null
)

class MostanadiViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SecureStore(application)

    private val _state = MutableStateFlow(VaultUiState())
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    private val _feedback = MutableSharedFlow<UiFeedback>(extraBufferCapacity = 4)
    val feedback = _feedback.asSharedFlow()

    init {
        refreshAll()
    }

    fun refreshAll(keepActivePersonId: Long? = _state.value.activePerson?.id) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val people = store.people()
                val documents = store.documents()
                val summary = store.vaultSummary()
                val active = keepActivePersonId?.let { id -> people.firstOrNull { it.id == id } }
                val activeRecords = active?.let { store.records(it.id) }.orEmpty()
                val activeDocuments = active?.let { store.documentsForPerson(it.id) }.orEmpty()
                VaultUiState(
                    isLoading = false,
                    people = people,
                    documents = documents,
                    summary = summary,
                    activePerson = active,
                    activeRecords = activeRecords,
                    activeDocuments = activeDocuments,
                    scanProgress = _state.value.scanProgress,
                    extractionResult = _state.value.extractionResult
                )
            }
            _state.value = loaded
        }
    }

    fun openPerson(person: PersonRow) {
        viewModelScope.launch {
            val (records, docs) = withContext(Dispatchers.IO) {
                store.records(person.id) to store.documentsForPerson(person.id)
            }
            _state.update {
                it.copy(
                    activePerson = person,
                    activeRecords = records,
                    activeDocuments = docs
                )
            }
        }
    }

    fun closePerson() {
        _state.update { it.copy(activePerson = null, activeRecords = emptyList(), activeDocuments = emptyList()) }
    }

    // ---- People CRUD ----

    fun addPerson(name: String, openAfter: Boolean = false) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.addPerson(clean) }
            }.onSuccess { newId ->
                refreshAll(keepActivePersonId = if (openAfter) newId else _state.value.activePerson?.id)
                _feedback.tryEmit(UiFeedback("تمت إضافة $clean."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر إضافة الشخص."))
            }
        }
    }

    fun updatePerson(id: Long, name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.updatePerson(id, clean) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تم تحديث الاسم."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر تحديث الاسم."))
            }
        }
    }

    fun deletePerson(person: PersonRow) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.deletePerson(person.id) }
            }.onSuccess {
                val keepId = _state.value.activePerson?.id?.takeIf { it != person.id }
                refreshAll(keepActivePersonId = keepId)
                _feedback.tryEmit(UiFeedback("تم حذف ملف ${person.name}."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر حذف الملف."))
            }
        }
    }

    // ---- Records CRUD ----

    fun addRecord(personId: Long, label: String, value: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.addRecord(personId, label, value) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تم حفظ البيان مشفّراً."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر حفظ البيان."))
            }
        }
    }

    fun updateRecord(id: Long, label: String, value: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.updateRecord(id, label, value, needsReview = false) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تم تعديل البيان."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر تعديل البيان."))
            }
        }
    }

    fun deleteRecord(row: DataRow) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.deleteRecord(row.id) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(
                    UiFeedback(
                        message = "تم حذف «${row.label}».",
                        undoRecord = if (!row.unreadable) row else null
                    )
                )
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر حذف البيان."))
            }
        }
    }

    fun undoDeleteRecord(row: DataRow) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.addRecord(
                        personId = row.personId,
                        label = row.label,
                        value = row.value,
                        sourceDocumentId = row.sourceDocumentId,
                        needsReview = row.needsReview
                    )
                }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تمت استعادة البيان."))
            }
        }
    }

    // ---- Documents CRUD ----

    fun renameDocument(doc: DocumentRow, newName: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.renameDocument(doc.id, newName) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تمت إعادة تسمية الوثيقة."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر تغيير الاسم."))
            }
        }
    }

    fun recategorizeDocument(doc: DocumentRow, category: DocumentCategory) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.updateDocumentCategory(doc.id, category) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("نُقلت الوثيقة إلى مجلد «${category.shortAr}»."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر تحديث التصنيف."))
            }
        }
    }

    fun moveDocument(doc: DocumentRow, targetPersonId: Long) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.moveDocumentToPerson(doc.id, targetPersonId) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تم نقل الوثيقة بنجاح."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر نقل الوثيقة."))
            }
        }
    }

    fun deleteDocument(doc: DocumentRow) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { store.deleteDocument(doc.id) }
            }.onSuccess {
                refreshAll()
                _feedback.tryEmit(UiFeedback("تم حذف الوثيقة."))
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر حذف الوثيقة."))
            }
        }
    }

    // ---- Encrypted Import & Local Scan / OCR ----

    fun importAndScanUri(personId: Long, uri: Uri, defaultName: String = "مستند") {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _state.update { it.copy(scanProgress = ScanProgress("جارٍ تشفير الملف وحفظه داخل الخزنة…")) }
            var tempFile: File? = null
            try {
                val (docId, stored, duplicateWarning) = withContext(Dispatchers.IO) {
                    val imported = DocumentVaultManager.importEncrypted(ctx, uri, defaultName)
                    val existingDup = store.findDocumentByHash(personId, imported.sha256)
                    val initialCat = DocumentParser.classify("", imported.displayName)
                    val newDocId = store.addDocument(
                        personId = personId,
                        title = imported.displayName,
                        mimeType = imported.mimeType,
                        category = initialCat,
                        storagePath = imported.storagePath,
                        sha256 = imported.sha256,
                        sizeBytes = imported.sizeBytes
                    )
                    val dupNote = if (existingDup != null) {
                        "ملاحظة: يبدو أن نسخة مطابقة من هذا الملف محفوظة مسبقاً باسم «${existingDup.title}»."
                    } else null
                    Triple(newDocId, imported, dupNote)
                }

                refreshAll()

                val ext = DocumentVaultManager.extensionFor(stored.displayName, stored.mimeType)
                tempFile = withContext(Dispatchers.IO) {
                    DocumentVaultManager.decryptToTempFile(ctx, stored.storagePath, ext)
                }

                val ocrOutput = DocumentReader.analyzeFile(
                    context = ctx,
                    file = tempFile,
                    mimeType = stored.mimeType,
                    displayName = stored.displayName,
                    onProgress = { progress -> _state.update { it.copy(scanProgress = progress) } }
                )

                val existingRecords = withContext(Dispatchers.IO) { store.records(personId) }
                val annotatedFields = ocrOutput.fields.map { field ->
                    val isDup = existingRecords.any {
                        !it.unreadable &&
                            ArabicSearch.normalize(it.label) == ArabicSearch.normalize(field.label) &&
                            ArabicSearch.normalize(it.value) == ArabicSearch.normalize(field.value)
                    }
                    field.copy(duplicate = isDup, selected = !isDup)
                }

                // Auto-update document category if OCR detected something more specific.
                if (ocrOutput.category != DocumentCategory.GENERAL) {
                    withContext(Dispatchers.IO) {
                        store.updateDocumentCategory(docId, ocrOutput.category)
                    }
                    refreshAll()
                }

                val combinedWarning = listOfNotNull(duplicateWarning, ocrOutput.warning)
                    .joinToString("\n").ifBlank { null }

                _state.update {
                    it.copy(
                        scanProgress = null,
                        extractionResult = ExtractionResult(
                            personId = personId,
                            documentId = docId,
                            fileName = stored.displayName,
                            category = ocrOutput.category,
                            fields = annotatedFields,
                            rawText = ocrOutput.rawText,
                            warning = combinedWarning
                        )
                    )
                }
            } catch (error: Exception) {
                android.util.Log.e("MostanadiScan", "Import or OCR failed", error)
                _state.update { it.copy(scanProgress = null) }
                _feedback.tryEmit(
                    UiFeedback(error.localizedMessage ?: "تعذر استيراد أو قراءة الملف.")
                )
            } finally {
                tempFile?.delete()
            }
        }
    }

    fun rescanDocument(doc: DocumentRow) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _state.update { it.copy(scanProgress = ScanProgress("جارٍ تجهيز الوثيقة للقراءة…")) }
            var tempFile: File? = null
            var shouldDeleteTemp = false
            try {
                if (!doc.storagePath.isNullOrBlank()) {
                    val ext = DocumentVaultManager.extensionFor(doc.title, doc.mimeType)
                    tempFile = withContext(Dispatchers.IO) {
                        DocumentVaultManager.decryptToTempFile(ctx, doc.storagePath, ext)
                    }
                    shouldDeleteTemp = true
                } else if (doc.legacyUri != null) {
                    val ext = DocumentVaultManager.extensionFor(doc.title, doc.mimeType)
                    tempFile = withContext(Dispatchers.IO) {
                        val dest = File(ctx.cacheDir, "preview/rescan_${System.currentTimeMillis()}.$ext")
                        dest.parentFile?.mkdirs()
                        ctx.contentResolver.openInputStream(doc.legacyUri)?.use { input ->
                            dest.outputStream().use(input::copyTo)
                        } ?: throw IllegalStateException("تعذر الوصول إلى الملف الأصلي.")
                        dest
                    }
                    shouldDeleteTemp = true
                } else {
                    throw IllegalStateException("لا يتوفر ملف قابل للقراءة.")
                }

                val ocrOutput = DocumentReader.analyzeFile(
                    context = ctx,
                    file = tempFile,
                    mimeType = doc.mimeType,
                    displayName = doc.title,
                    onProgress = { progress -> _state.update { it.copy(scanProgress = progress) } }
                )

                val existingRecords = withContext(Dispatchers.IO) { store.records(doc.personId) }
                val annotatedFields = ocrOutput.fields.map { field ->
                    val isDup = existingRecords.any {
                        !it.unreadable &&
                            ArabicSearch.normalize(it.label) == ArabicSearch.normalize(field.label) &&
                            ArabicSearch.normalize(it.value) == ArabicSearch.normalize(field.value)
                    }
                    field.copy(duplicate = isDup, selected = !isDup)
                }

                _state.update {
                    it.copy(
                        scanProgress = null,
                        extractionResult = ExtractionResult(
                            personId = doc.personId,
                            documentId = doc.id,
                            fileName = doc.title,
                            category = if (ocrOutput.category != DocumentCategory.GENERAL) ocrOutput.category else doc.category,
                            fields = annotatedFields,
                            rawText = ocrOutput.rawText,
                            warning = ocrOutput.warning
                        )
                    )
                }
            } catch (error: Exception) {
                android.util.Log.e("MostanadiScan", "Rescan failed", error)
                _state.update { it.copy(scanProgress = null) }
                _feedback.tryEmit(UiFeedback(error.localizedMessage ?: "تعذر قراءة الوثيقة."))
            } finally {
                if (shouldDeleteTemp) tempFile?.delete()
            }
        }
    }

    fun dismissExtraction() {
        _state.update { it.copy(extractionResult = null) }
    }

    fun commitExtraction(
        category: DocumentCategory,
        selectedFields: List<ExtractedField>,
        saveRawText: Boolean
    ) {
        val result = _state.value.extractionResult ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.updateDocumentCategory(result.documentId, category)
                    var savedCount = 0
                    selectedFields.forEach { field ->
                        if (field.label.isNotBlank() && field.value.isNotBlank()) {
                            store.addRecord(
                                personId = result.personId,
                                label = field.label,
                                value = field.value,
                                sourceDocumentId = result.documentId,
                                needsReview = field.needsReview && !field.verified
                            )
                            savedCount++
                        }
                    }
                    if (saveRawText && result.rawText.isNotBlank()) {
                        store.addRecord(
                            personId = result.personId,
                            label = "النص المستخرج: ${result.fileName}",
                            value = result.rawText,
                            sourceDocumentId = result.documentId,
                            needsReview = false
                        )
                        savedCount++
                    }
                    savedCount
                }
            }.onSuccess { count ->
                _state.update { it.copy(extractionResult = null) }
                refreshAll()
                _feedback.tryEmit(
                    UiFeedback(
                        if (count > 0) "تم حفظ $count بيان مرتبط بالوثيقة مشفّراً."
                        else "تم تحديث تصنيف الوثيقة."
                    )
                )
            }.onFailure { err ->
                _feedback.tryEmit(UiFeedback(err.localizedMessage ?: "تعذر حفظ البيانات المستخرجة."))
            }
        }
    }

    fun clearEphemeralCache() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                DocumentVaultManager.clearEphemeralFiles(ctx)
            }
            refreshAll()
            _feedback.tryEmit(UiFeedback("تم مسح الملفات المؤقتة بأمان."))
        }
    }

    override fun onCleared() {
        super.onCleared()
        store.close()
    }
}
