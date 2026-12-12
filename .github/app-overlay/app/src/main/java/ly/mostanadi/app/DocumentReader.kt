package ly.mostanadi.app
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
data class ExtractedField(val label:String,val value:String)
object DocumentReader {
 suspend fun extract(context:Context,uri:Uri):String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
  val pdf=context.contentResolver.getType(uri).orEmpty().contains("pdf",true)||uri.toString().lowercase().endsWith(".pdf")
  val text=if(pdf) extractPdfText(context,uri) else ""
  if(text.length>=80) text else listOf(text,if(pdf) ocrPdf(context,uri) else ocrImage(context,uri)).filter{it.isNotBlank()}.joinToString("\n\n")
 }
 private fun extractPdfText(c:Context,u:Uri):String=try { PDFBoxResourceLoader.init(c); c.contentResolver.openInputStream(u)?.use{PDDocument.load(it).use{d->PDFTextStripper().getText(d).orEmpty()}}.orEmpty() }catch(_:Exception){""}
 private fun dataPath(c:Context):String {
  val root=File(c.filesDir,"mostanadi-ocr"); val dir=File(root,"tessdata"); dir.mkdirs()
  listOf("ara","eng","osd").forEach{lang->val f=File(dir,"$lang.traineddata");if(!f.exists())c.assets.open("tessdata/$lang.traineddata").use{input->FileOutputStream(f).use{input.copyTo(it)}}}
  return root.absolutePath
 }
 private fun recognize(c:Context,b:Bitmap):String { val api=TessBaseAPI(); return try{if(!api.init(dataPath(c),"ara+eng"))return "";api.setImage(b);api.utF8Text.orEmpty()}finally{api.recycle()} }
 private fun ocrImage(c:Context,u:Uri):String { val b=c.contentResolver.openInputStream(u)?.use{BitmapFactory.decodeStream(it)}?:return "";return try{recognize(c,b)}finally{b.recycle()} }
 private fun ocrPdf(c:Context,u:Uri):String {
  val pfd=c.contentResolver.openFileDescriptor(u,"r")?:return "";val out=mutableListOf<String>()
  pfd.use{fd->PdfRenderer(fd).use{r->for(i in 0 until minOf(r.pageCount,20)){r.openPage(i).use{p->
   val scale=minOf(2.2f,1800f/p.width.coerceAtLeast(1));val b=Bitmap.createBitmap((p.width*scale).toInt().coerceAtLeast(1),(p.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
   try{b.eraseColor(android.graphics.Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);recognize(c,b).takeIf{it.isNotBlank()}?.let{out+="صفحة ${i+1}\n$it"}}finally{b.recycle()}
  }}}};return out.joinToString("\n\n")
 }
 private fun latinDigits(input: String): String = input.map { ch ->
  when (ch.code) {
   in 0x0660..0x0669 -> ('0'.code + ch.code - 0x0660).toChar()
   in 0x06F0..0x06F9 -> ('0'.code + ch.code - 0x06F0).toChar()
   else -> ch
  }
 }.joinToString("")

 fun fields(t:String):List<ExtractedField>{
  val source=latinDigits(t)
  val o=mutableListOf<ExtractedField>()
  fun a(l:String,r:Regex){
   val v=r.find(source)?.groupValues?.getOrNull(1)?.trim()?.trim(':','-',' ')
   if(!v.isNullOrBlank()&&v.length in 2..80&&o.none{it.label==l})o+=ExtractedField(l,v)
  }
  a("رقم الجواز",Regex("(?i)(?:passport\\s*(?:no|number)?|رقم\\s*الجواز|رقم\\s*جواز\\s*السفر|الباسبور)\\s*[:：#-]?\\s*([A-Z0-9]{6,12})"))
  a("الاسم",Regex("(?i)(?:full\\s*name|name|الاسم\\s*الكامل|الاسم)\\s*[:：-]\\s*([^\\n]{3,70})"))
  a("رقم الهاتف",Regex("(?i)(?:phone|mobile|telephone|رقم\\s*(?:الهاتف|التلفون|التليفون)|الهاتف|التلفون)\\s*[:：#-]?\\s*([+0-9][0-9 ()-]{6,18})"))
  a("العنوان",Regex("(?i)(?:address|عنوان\\s*السكن|العنوان)\\s*[:：-]\\s*([^\\n]{3,80})"))
  a("تاريخ الإصدار",Regex("(?i)(?:date\\s*of\\s*issue|issue\\s*date|تاريخ\\s*الإصدار|تاريخ\\s*الاصدار)\\s*[:：-]\\s*([^\\n]{4,30})"))
  a("تاريخ الانتهاء",Regex("(?i)(?:date\\s*of\\s*expiry|expiry\\s*date|تاريخ\\s*الانتهاء|تاريخ\\s*الإنتهاء)\\s*[:：-]\\s*([^\\n]{4,30})"))
  a("تاريخ الميلاد",Regex("(?i)(?:date\\s*of\\s*birth|birth\\s*date|تاريخ\\s*الميلاد)\\s*[:：-]\\s*([^\\n]{4,30})"))
  a("الرقم الوطني",Regex("(?i)(?:national\\s*(?:id|number)|الرقم\\s*الوطني|رقم\\s*وطني)\\s*[:：-]\\s*([0-9]{8,14})"))
  return o
 }
}