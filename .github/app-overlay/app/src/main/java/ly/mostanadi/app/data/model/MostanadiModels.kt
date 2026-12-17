package ly.mostanadi.app

import android.net.Uri

internal data class PersonRow(val id: Long, val name: String, val unreadable: Boolean = false)
internal data class DataRow(val id: Long, val label: String, val value: String, val unreadable: Boolean = false, val sourceDocumentId: Long? = null, val needsReview: Boolean = false)
internal data class DocumentRow(val id: Long, val personId: Long, val personName: String, val label: String, val uri: Uri)
