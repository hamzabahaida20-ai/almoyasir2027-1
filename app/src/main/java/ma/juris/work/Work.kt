package ma.juris.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.TimeUnit
import ma.juris.JurisApp
import ma.juris.MainActivity
import ma.juris.R
import ma.juris.data.Note
import ma.juris.data.NotesStore

/**
 * تذكير اختياري لمراجعة ملاحظة: منبّه غير دقيق (لا يحتاج إذن المنبّهات الدقيقة) يُطلق إشعاراً واحداً.
 * لا يعمل شيء منه إلا إذا فعّل المستخدم تذكيراً على ملاحظة بعينها.
 */
object NoteReminders {
    private const val CHANNEL = "note_review"

    private fun pending(ctx: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        ctx, id.hashCode(),
        Intent(ctx, NoteReminderReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(ctx: Context, n: Note) {
        if (n.reminderAt <= 0L) { cancel(ctx, n.id); return }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = maxOf(n.reminderAt, System.currentTimeMillis() + 5_000L)
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, n.id)) }
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching { am.cancel(pending(ctx, id)) }
    }

    /** بعد إعادة تشغيل الهاتف أو تحديث التطبيق أو فتحه: تُعاد جدولة كل التذكيرات القائمة. */
    fun rescheduleAll(ctx: Context) {
        NotesStore.load(ctx)
        NotesStore.notes.value.filter { it.reminderAt > 0L }.forEach { schedule(ctx, it) }
    }

    fun notify(ctx: Context, n: Note) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("تذكير مراجعة الملاحظات").build()
        )
        val open = PendingIntent.getActivity(
            ctx, n.id.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra("route", "notes")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = n.title.ifEmpty { n.body }.take(120)
        val notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_note_notify)
            .setContentTitle("حان وقت مراجعة ملاحظتك")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(n.id.hashCode(), notification) } catch (_: SecurityException) { }
    }
}

class NoteReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        NotesStore.load(context)
        val n = NotesStore.notes.value.firstOrNull { it.id == id } ?: return
        if (n.reminderAt <= 0L) return
        NoteReminders.notify(context, n)
        // تذكير لمرة واحدة: يُصفَّر بعد إطلاقه دون المساس بتاريخ تعديل الملاحظة.
        NotesStore.save(n.copy(reminderAt = 0L))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NoteReminders.rescheduleAll(context)
    }
}
