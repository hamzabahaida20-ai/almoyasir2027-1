package ma.juris.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.juris.JurisApp
import org.json.JSONArray
import org.json.JSONObject

/**
 * نسخة احتياطية في ملف واحد (JSON) يحفظه المستخدم أو يرسله لنفسه (واتساب، Drive، البريد…) ثم يستورده بعد إعادة التثبيت.
 * لا حساب جوجل ولا إنترنت: القراءة والكتابة عبر مشاركة النظام ومنتقي الملفات (Storage Access Framework) فقط.
 */
object BackupFile {
    /** أكبر حجم نقبله عند الاستيراد (حماية من اختيار ملف ضخم بالخطأ). */
    private const val MAX_BYTES = 20 * 1024 * 1024

    fun fileName(now: Long = System.currentTimeMillis()): String =
        "marja-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(now)) + ".json"

    /** يكتب النسخة في ذاكرة التخزين المؤقت ويعيد Uri قابلاً للمشاركة (FileProvider). */
    suspend fun writeForShare(ctx: Context, json: String): Uri = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        // لا نُبقي نسخاً قديمة في الكاش
        dir.listFiles { f -> f.name.startsWith("marja-backup-") }?.forEach { it.delete() }
        val f = File(dir, fileName())
        f.writeText(json, Charsets.UTF_8)
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    }

    /** يقرأ الملف المختار نصاً (UTF-8، مع تجاهل علامة BOM إن أضافها محرر ما). */
    suspend fun read(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val out = java.io.ByteArrayOutputStream()
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                require(out.size() <= MAX_BYTES) { "الملف كبير جداً ليكون نسخة احتياطية من التطبيق." }
            }
        } ?: throw IOException("تعذّر فتح الملف.")
        String(out.toByteArray(), Charsets.UTF_8).removePrefix("\uFEFF")
    }

    /** رسالة عربية مفهومة لأي خطأ. */
    fun explain(e: Throwable): String = when (e) {
        is IllegalArgumentException -> e.message?.takeIf { it.isNotBlank() } ?: "الملف غير صالح."
        is SecurityException -> "لا يملك التطبيق صلاحية قراءة هذا الملف. اختره من جديد."
        is IOException -> e.message?.takeIf { it.isNotBlank() } ?: "تعذّرت قراءة الملف أو كتابته."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "حدث خطأ غير متوقع."
    }
}

/**
 * محتوى النسخة الاحتياطية: الإعدادات والتفضيلات (ومنها ترتيب القوانين والاختصارات)، والملاحظات (مع التذكيرات)،
 * والمفضلة. نصوص القوانين نفسها لا تُنسخ لأنها مضمّنة في التطبيق.
 * الاستيراد دمجٌ آمن: لا يُحذف شيء من بيانات الجهاز، والملاحظة تُستبدل فقط إذا كانت نسخة الملف أحدث.
 */
object BackupManager {
    const val SCHEMA = 1
    private const val APP = "ma.juris.marja"

    class Summary(val settings: Int, val notes: Int, val favorites: Int)

    suspend fun build(app: JurisApp): String {
        val favs = JSONArray()
        app.userDb.favorites().all().forEach {
            favs.put(JSONObject().put("lawId", it.lawId).put("key", it.numberKey).put("at", it.addedAt))
        }
        val notes = JSONArray()
        NotesStore.snapshot().forEach { notes.put(noteToJson(it)) }
        return JSONObject()
            .put("schema", SCHEMA).put("app", APP)
            .put("settings", app.settings.exportPrefs())
            .put("notes", notes)
            .put("favorites", favs)
            .toString()
    }

    suspend fun restore(app: JurisApp, json: String): Summary {
        val o = try { JSONObject(json) } catch (e: Exception) { throw IllegalArgumentException("ملف النسخة الاحتياطية تالف.") }
        require(o.optString("app") == APP) { "هذه ليست نسخة احتياطية لهذا التطبيق." }
        require(o.optInt("schema", 0) in 1..SCHEMA) { "النسخة أحدث من إصدار التطبيق الحالي، حدّث التطبيق أولاً." }

        val noteList: List<Note>
        val favList: List<FavoriteEntity>
        val settingsArr: JSONArray?
        try {
            noteList = o.optJSONArray("notes")?.let { a -> List(a.length()) { noteFromJson(a.getJSONObject(it)) } } ?: emptyList()
            favList = o.optJSONArray("favorites")?.let { a ->
                List(a.length()) { i -> a.getJSONObject(i).let { FavoriteEntity(it.getString("lawId"), it.getString("key"), it.optLong("at", 0L)) } }
            } ?: emptyList()
            settingsArr = o.optJSONArray("settings")
        } catch (e: org.json.JSONException) {
            throw IllegalArgumentException("ملف النسخة الاحتياطية تالف أو ناقص.")
        }

        // لا نطبّق شيئاً قبل اكتمال قراءة كل الأقسام، فلا تبقى استعادة نصف مكتملة.
        val settingsCount = try { settingsArr?.let { app.settings.importPrefs(it) } ?: 0 }
            catch (e: org.json.JSONException) { throw IllegalArgumentException("قسم الإعدادات في الملف تالف.") }
        val notesCount = NotesStore.merge(noteList)
        favList.forEach { app.userDb.favorites().insert(it) }
        runCatching { ma.juris.work.NoteReminders.rescheduleAll(app) }
        return Summary(settingsCount, notesCount, favList.size)
    }
}
