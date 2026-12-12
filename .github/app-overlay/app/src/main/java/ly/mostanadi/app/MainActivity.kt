package ly.mostanadi.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private data class PersonRow(val id: Long, val name: String)
private data class DataRow(val id: Long, val label: String, val value: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SecureStore(this)
        setContent { MostanadiApp(store) }
    }
}

/** Encrypts personal text with an AES-GCM key protected by Android Keystore. */
private object VaultCipher {
    private const val ALIAS = "mostanadi_local_v1"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun seal(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size).put(cipher.iv).put(encrypted).array()
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }
    fun open(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(bytes)
        val ivSize = buffer.int
        require(ivSize in 12..16)
        val iv = ByteArray(ivSize).also { buffer.get(it) }
        val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }
}

private class SecureStore(context: Context) : SQLiteOpenHelper(context, "mostanadi_secure.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY AUTOINCREMENT, person_id INTEGER NOT NULL, label TEXT NOT NULL, value TEXT NOT NULL, FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE)")
        db.execSQL("PRAGMA foreign_keys=ON")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun people(): List<PersonRow> {
        val out = mutableListOf<PersonRow>()
        readableDatabase.rawQuery("SELECT id,name FROM people ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out += PersonRow(c.getLong(0), VaultCipher.open(c.getString(1)))
        }
        return out
    }
    fun addPerson(name: String) {
        writableDatabase.insertOrThrow("people", null, ContentValues().apply {
            put("name", VaultCipher.seal(name.trim()))
        })
    }
    fun deletePerson(id: Long) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("records", "person_id=?", arrayOf(id.toString()))
            writableDatabase.delete("people", "id=?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }
    fun records(personId: Long): List<DataRow> {
        val out = mutableListOf<DataRow>()
        readableDatabase.rawQuery("SELECT id,label,value FROM records WHERE person_id=? ORDER BY id DESC", arrayOf(personId.toString())).use { c ->
            while (c.moveToNext()) out += DataRow(c.getLong(0), VaultCipher.open(c.getString(1)), VaultCipher.open(c.getString(2)))
        }
        return out
    }
    fun addRecord(personId: Long, label: String, value: String) {
        writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId); put("label", VaultCipher.seal(label.trim())); put("value", VaultCipher.seal(value.trim()))
        })
    }
    fun deleteRecord(id: Long) { writableDatabase.delete("records", "id=?", arrayOf(id.toString())) }
}

private val Navy = Color(0xFF0B1420)
private val Panel = Color(0xFF152536)
private val Teal = Color(0xFF45C7B2)
private val Gold = Color(0xFFE0BD75)

@Composable
private fun MostanadiApp(store: SecureStore) {
    var people by remember { mutableStateOf(store.people()) }
    var active by remember { mutableStateOf<PersonRow?>(null) }
    var records by remember { mutableStateOf(emptyList<DataRow>()) }
    var addPerson by remember { mutableStateOf(false) }
    var addRecord by remember { mutableStateOf(false) }
    var personName by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val colors = darkColorScheme(primary = Teal, secondary = Gold, background = Navy, surface = Panel)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Navy) {
                Column(Modifier.fillMaxSize().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (active != null) {
                            IconButton(onClick = { active = null; search = "" }) { Icon(Icons.Default.ArrowBack, "رجوع") }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("مُستندي", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text(if (active == null) "إدارة ملفاتك الشخصية" else "الملف النشط: ${active!!.name}", color = Gold)
                        }
                        Icon(Icons.Default.Lock, null, tint = Teal)
                    }
                    Spacer(Modifier.height(20.dp))
                    if (active == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("الأشخاص", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            Button(onClick = { addPerson = true }) { Icon(Icons.Default.Add, null); Text("إضافة") }
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(people, key = { it.id }) { p ->
                                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(48.dp).background(Color(0xFF244B58), CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Person, null, tint = Teal)
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        TextButton(onClick = { active = p; records = store.records(p.id) }) {
                                            Icon(Icons.Default.FolderOpen, null); Text("فتح")
                                        }
                                        IconButton(onClick = { store.deletePerson(p.id); people = store.people() }) { Icon(Icons.Default.Delete, "حذف", tint = Color(0xFFFF8C8C)) }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text("تُشفّر أسماء الأشخاص والبيانات المحفوظة محلياً باستخدام Android Keystore.", color = Teal, style = MaterialTheme.typography.bodySmall)
                        Text("لا ترفع ملفاتك أو بياناتك إلى GitHub؛ المستودع للكود فقط.", color = Gold, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("بيانات ${active!!.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            Button(onClick = { addRecord = true }) { Icon(Icons.Default.Add, null); Text("إضافة بيان") }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("ابحث في بيانات هذا الشخص") }, trailingIcon = { Icon(Icons.Default.Search, null) })
                        Spacer(Modifier.height(12.dp))
                        val shown = records.filter { it.label.contains(search, true) || it.value.contains(search, true) }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(shown, key = { it.id }) { item ->
                                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.label, color = Gold, fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.height(5.dp))
                                            Text(item.value, style = MaterialTheme.typography.bodyLarge)
                                        }
                                        IconButton(onClick = { store.deleteRecord(item.id); records = store.records(active!!.id) }) { Icon(Icons.Default.Delete, "حذف البيان", tint = Color.LightGray) }
                                    }
                                }
                            }
                        }
                        if (records.isEmpty()) {
                            Spacer(Modifier.height(20.dp))
                            Text("لا توجد بيانات بعد. أضف أول بيان لهذا الملف.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (addPerson) AlertDialog(
            onDismissRequest = { addPerson = false; personName = "" },
            title = { Text("إضافة شخص") },
            text = { OutlinedTextField(personName, { personName = it }, label = { Text("الاسم") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (personName.isNotBlank()) { store.addPerson(personName); people = store.people(); personName = ""; addPerson = false } }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { addPerson = false }) { Text("إلغاء") } }
        )
        if (addRecord && active != null) AlertDialog(
            onDismissRequest = { addRecord = false; label = ""; value = "" },
            title = { Text("إضافة بيان إلى ${active!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(label, { label = it }, label = { Text("نوع البيان: رقم هاتف، عنوان...") })
                    OutlinedTextField(value, { value = it }, label = { Text("القيمة") })
                }
            },
            confirmButton = { TextButton(onClick = { if (label.isNotBlank() && value.isNotBlank()) { store.addRecord(active!!.id, label, value); records = store.records(active!!.id); label = ""; value = ""; addRecord = false } }) { Text("حفظ مشفّر") } },
            dismissButton = { TextButton(onClick = { addRecord = false; label = ""; value = "" }) { Text("إلغاء") } }
        )
    }
}
