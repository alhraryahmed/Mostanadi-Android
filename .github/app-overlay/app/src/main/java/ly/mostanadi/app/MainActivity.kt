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

private val Green = Color(0xFF245B49)
private val GreenSoft = Color(0xFFEAF2EE)
private val Ink = Color(0xFF202522)
private val Muted = Color(0xFF78817C)
private val Page = Color(0xFFF7F8F7)
private val Border = Color(0xFFE7EAE8)

@Composable
private fun MostanadiApp(store: SecureStore) {
    var people by remember { mutableStateOf(store.people()) }
    var active by remember { mutableStateOf<PersonRow?>(null) }
    var records by remember { mutableStateOf(emptyList<DataRow>()) }
    var addPerson by remember { mutableStateOf(false) }
    var addRecord by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var personName by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val colors = lightColorScheme(
        primary = Green, onPrimary = Color.White, secondary = Green,
        background = Page, surface = Color.White, onSurface = Ink,
        onSurfaceVariant = Muted, outline = Border
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.fillMaxSize().background(Page)) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showMenu = !showMenu }) { Text("☰", color = Green, style = MaterialTheme.typography.titleLarge) }
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text("مُستندي", color = Green, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Text("إدارة وثائقك بكل سهولة", color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { search = ""; if (active == null) active = null }) { Text("⌕", color = Green, style = MaterialTheme.typography.headlineSmall) }
                    }
                    if (active == null) {
                        LazyColumn(
                            Modifier.weight(1f).padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(top = 20.dp, bottom = 18.dp)
                        ) {
                            item {
                                Text("مرحباً بك", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
                                Text("كل ملفاتك وبياناتك في مكان واحد.", color = Muted, modifier = Modifier.padding(top = 5.dp))
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SummaryTile("الأشخاص", people.size.toString(), Modifier.weight(1f))
                                    SummaryTile("البيانات المحفوظة", "—", Modifier.weight(1f))
                                }
                            }
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("ملفات الأشخاص", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    FilledTonalButton(onClick = { addPerson = true }) {
                                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("إضافة")
                                    }
                                }
                            }
                            if (people.isEmpty()) {
                                item { EmptyTile("لا توجد ملفات بعد", "ابدأ بإضافة أول شخص.") }
                            } else {
                                items(people, key = { it.id }) { p ->
                                    PersonTile(p, onOpen = { active = p; records = store.records(p.id); search = "" }, onDelete = {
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
                    } else {
                        Column(Modifier.weight(1f).padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { active = null; search = "" }) { Icon(Icons.Default.ArrowBack, "رجوع", tint = Green) }
                                Column(Modifier.weight(1f)) {
                                    Text(active!!.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Text("الملف الشخصي", color = Muted)
                                }
                                FilledTonalButton(onClick = { addRecord = true }) {
                                    Icon(Icons.Default.Add, null); Text("إضافة")
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            OutlinedTextField(
                                value = search, onValueChange = { search = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("ابحث في ملف ${active!!.name}") },
                                placeholder = { Text("مثلاً: رقم الهاتف") },
                                trailingIcon = { Icon(Icons.Default.Search, null, tint = Green) },
                                shape = RoundedCornerShape(14.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text("البيانات والمعلومات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            val shown = records.filter { it.label.contains(search, true) || it.value.contains(search, true) }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(shown, key = { it.id }) { item ->
                                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                                        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(item.label, color = Green, fontWeight = FontWeight.SemiBold)
                                                Spacer(Modifier.height(5.dp))
                                                Text(item.value, color = Ink)
                                            }
                                            IconButton(onClick = { store.deleteRecord(item.id); records = store.records(active!!.id) }) {
                                                Icon(Icons.Default.Delete, "حذف", tint = Muted)
                                            }
                                        }
                                    }
                                }
                            }
                            if (records.isEmpty()) {
                                Spacer(Modifier.height(20.dp))
                                EmptyTile("لا توجد بيانات بعد", "أضف أول معلومة لهذا الشخص.")
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = { active = null; showMenu = false }) { Text("الرئيسية", color = Green) }
                        TextButton(onClick = { active = null; showMenu = false }) { Text("الأشخاص", color = Muted) }
                        TextButton(onClick = { active = null; showMenu = false }) { Text("الوثائق", color = Muted) }
                    }
                }
                if (showMenu) {
                    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { showMenu = false }) {
                        Column(
                            Modifier.align(Alignment.TopEnd).fillMaxHeight().width(300.dp)
                                .background(Color.White).padding(horizontal = 20.dp, vertical = 22.dp)
                                .clickable(enabled = false) {},
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("مُستندي", Modifier.weight(1f), color = Green, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = { showMenu = false }) { Text("×", color = Green, style = MaterialTheme.typography.headlineMedium) }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("ملفاتك في مكان واحد", color = Muted)
                            Spacer(Modifier.height(18.dp))
                            DrawerOption("الرئيسية") { showMenu = false; active = null }
                            DrawerOption("الأشخاص") { showMenu = false; active = null }
                            DrawerOption("الوثائق") { showMenu = false; active = null }
                            DrawerOption("البحث") { showMenu = false }
                            HorizontalDivider(color = Border, modifier = Modifier.padding(vertical = 10.dp))
                            DrawerOption("الأمان والخصوصية") { showMenu = false }
                            DrawerOption("الإعدادات") { showMenu = false }
                            Spacer(Modifier.weight(1f))
                            HorizontalDivider(color = Border)
                            DrawerOption("حول مُستندي") { showMenu = false }
                        }
                    }
                }
            }
        }
        if (addPerson) AlertDialog(
            onDismissRequest = { addPerson = false; personName = "" },
            title = { Text("إضافة شخص") },
            text = { OutlinedTextField(personName, { personName = it }, label = { Text("اسم الشخص") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (personName.isNotBlank()) { store.addPerson(personName); people = store.people(); personName = ""; addPerson = false } }) { Text("حفظ", color = Green) } },
            dismissButton = { TextButton(onClick = { addPerson = false; personName = "" }) { Text("إلغاء") } }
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
            confirmButton = { TextButton(onClick = { if (label.isNotBlank() && value.isNotBlank()) { store.addRecord(active!!.id, label, value); records = store.records(active!!.id); label = ""; value = ""; addRecord = false } }) { Text("حفظ مشفّر", color = Green) } },
            dismissButton = { TextButton(onClick = { addRecord = false; label = ""; value = "" }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SummaryTile(title: String, value: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Green)
            Text(title, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PersonTile(person: PersonRow, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(GreenSoft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Person, null, tint = Green)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(person.name, color = Ink, fontWeight = FontWeight.SemiBold)
                Text("ملف شخصي مستقل", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpen) { Text("فتح", color = Green) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "حذف", tint = Muted) }
        }
    }
}

@Composable
private fun DrawerOption(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.fillMaxWidth(), color = Ink, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun EmptyTile(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(17.dp)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.FolderOpen, null, tint = Green, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(9.dp))
        Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
