package io.github.sonothamin.qiyam

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val JUMUAH_PRAYED = "io.github.sonothamin.qiyam.JUMUAH_PRAYED"
const val JUMUAH_EXCUSED = "io.github.sonothamin.qiyam.JUMUAH_EXCUSED"
const val JUMUAH_LATER = "io.github.sonothamin.qiyam.JUMUAH_LATER"
const val JUMUAH_AGAIN = "io.github.sonothamin.qiyam.JUMUAH_AGAIN"
const val JUMUAH_ID = 10
private const val LATER_MINUTES = 30L

/** What a Friday calls for: at most one of these. */
enum class Nudge { NONE, GENTLE, HADITH, BEFORE }

/**
 * The second and third miss in a row are told once Asr begins. From the Friday after the third,
 * there is only a reminder before Jumu'ah, with no escalation.
 */
fun nudge(r: Record, friday: LocalDate, asrBegun: Boolean): Nudge {
    val today = r.at(friday, 1)
    if (today.onTime() || today == Status.EXCUSED) return Nudge.NONE
    val before = jumuahRunBefore(r, friday)
    return when {
        !asrBegun -> if (before >= 3) Nudge.BEFORE else Nudge.NONE
        before == 1 -> Nudge.GENTLE
        before == 2 -> Nudge.HADITH
        else -> Nudge.NONE
    }
}

object JumuahAlert {
    fun show(ctx: Context, cfg: Config, date: LocalDate, asrBegun: Boolean) {
        val city = cfg.here ?: return
        if (!cfg.notify.on || !cfg.jumuah || date.dayOfWeek != DayOfWeek.FRIDAY) return
        val record = Record(Db.get(ctx).all(), date)
        val kind = nudge(record, date, asrBegun)
        if (kind == Nudge.NONE) return
        val start = day(city, cfg.hanafi, date, cfg.calc).starts[1]
        val now = System.currentTimeMillis()
        // A reminder that arrives after the prayer has begun is no use.
        if (kind == Nudge.BEFORE && now >= start.toInstant().toEpochMilli()) return

        val title: String
        val message: CharSequence
        when (kind) {
            Nudge.GENTLE -> { title = tr("Two Jumu’ahs missed"); message = tr("Next Friday is a fresh start.") }
            Nudge.HADITH -> { title = tr("{0} Jumu’ahs missed in a row", 3); message = hadith() }
            else -> { title = tr("Jumu’ah is at {0}", start.clock()); message = tr("Make this one.") }
        }
        val icon = Icon.createWithResource(ctx, R.drawable.ic_notify)
        fun action(label: String, what: String) = Notification.Action.Builder(icon, tr(label),
            broadcast(ctx, what, date)).build()
        val insights = PendingIntent.getActivity(ctx, JUMUAH_ID, Intent(ctx, MainActivity::class.java)
            .putExtra("insights", true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun builder() = Notification.Builder(ctx, "jumuah").setSmallIcon(icon)
            .setCategory(Notification.CATEGORY_REMINDER).setContentIntent(insights).setAutoCancel(true)

        val full = builder().setContentTitle(title).setContentText(message)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomBigContentView(expanded(ctx, record, date, kind, title, message))
            // Where the phone hides sensitive content, the lock screen says only this.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(builder().setContentTitle(tr("Friday reminder")).build())
        if (kind == Nudge.BEFORE) {
            if (now + LATER_MINUTES * 60_000 < start.toInstant().toEpochMilli())
                full.addAction(action("Remind me in 30 min", JUMUAH_LATER))
        } else {
            full.addAction(action("I prayed it", JUMUAH_PRAYED))
            full.addAction(action("Excused", JUMUAH_EXCUSED))
        }
        ctx.getSystemService(NotificationManager::class.java).notify(JUMUAH_ID, full.build())
    }

    fun later(ctx: Context, date: LocalDate) {
        ctx.getSystemService(NotificationManager::class.java).cancel(JUMUAH_ID)
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + LATER_MINUTES * 60_000
        val again = broadcast(ctx, JUMUAH_AGAIN, date)
        if (Reminders.exact(ctx)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, again)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, again)
    }

    private fun broadcast(ctx: Context, what: String, date: LocalDate) = PendingIntent.getBroadcast(ctx, JUMUAH_ID,
        Intent(ctx, ReminderReceiver::class.java).setAction(what).putExtra("date", date.toString()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** The hadith, with its warning in bold. Arabic has it in its own words, left unstyled. */
    private fun hadith(): CharSequence {
        val quote = tr("“Whoever missed three jumu’ahs out of negligence, Allah will place a seal over his heart.”")
        val from = maxOf(quote.indexOf("Allah"), quote.indexOf("আল্লাহ"))
        return SpannableString(quote).apply {
            if (from >= 0) setSpan(StyleSpan(Typeface.BOLD), from, quote.trimEnd('”', '.', '।').length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Three Fridays as arched niches, oldest first, so the run is seen before it is read. */
    private fun expanded(ctx: Context, r: Record, friday: LocalDate, kind: Nudge,
                         title: String, message: CharSequence): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.notification_jumuah)
        v.setTextViewText(R.id.jumuahTitle, title)
        v.setTextViewText(R.id.jumuahMessage, message)
        v.setViewVisibility(R.id.jumuahSource, if (kind == Nudge.HADITH) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.jumuahSource, tr("Sunan an-Nasa’i 1369 · Hasan (Darussalam)"))

        // The last three of the run; with only two behind, the third place is the Friday to come.
        val before = jumuahRunBefore(r, friday)
        val fridays = when (kind) {
            Nudge.GENTLE -> listOf(friday.minusWeeks(1), friday, friday.plusWeeks(1))
            Nudge.HADITH -> listOf(friday.minusWeeks(2), friday.minusWeeks(1), friday)
            else -> listOf(friday.minusWeeks(minOf(before, 2).toLong()), friday.minusWeeks(1), friday)
        }
        val marks = fridays.map {
            val coming = it > friday || (kind == Nudge.BEFORE && it == friday)
            it to when {
                coming -> Status.NONE
                r.at(it, 1) == Status.QADHA -> Status.QADHA
                else -> Status.MISSED
            }
        }
        // The system lays the row out in the phone's direction, which may not be the app's.
        val phoneRtl = ctx.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val ordered = if (Lang.rtl != phoneRtl) marks.reversed() else marks
        val format = DateTimeFormatter.ofPattern("d MMM")
        val images = listOf(R.id.jumuahArch1, R.id.jumuahArch2, R.id.jumuahArch3)
        val dates = listOf(R.id.jumuahDate1, R.id.jumuahDate2, R.id.jumuahDate3)
        ordered.forEachIndexed { i, (date, status) ->
            val label = Lang.digits(date.format(format))
            v.setImageViewBitmap(images[i], niche(ctx, status))
            v.setContentDescription(images[i], tr(if (status == Status.NONE) "Jumu’ah" else status.label))
            v.setTextViewText(dates[i], label)
        }
        return v
    }

    /** A mihrab holding an eight-point star: crossed if missed, ringed if made up, empty if to come. */
    private fun niche(ctx: Context, status: Status): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val w = 48 * d
        val h = 60 * d
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val arch = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * .45f)
            cubicTo(0f, h * .2f, w * .3f, h * .14f, w / 2, 0f)
            cubicTo(w * .7f, h * .14f, w, h * .2f, w, h * .45f)
            lineTo(w, h)
            close()
        }
        val cx = w / 2
        val cy = h * .6f
        val star = Path().apply {
            repeat(16) { i ->
                val radius = 16 * d * if (i % 2 == 0) 1f else .7654f
                val a = i * PI.toFloat() / 8
                val x = cx + radius * cos(a)
                val y = cy + radius * sin(a)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        val tone = ctx.getColor(when (status) {
            Status.MISSED -> R.color.n_missed
            Status.QADHA -> R.color.w_caution
            else -> R.color.w_accent
        })
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone; alpha = 40 }
        canvas.drawPath(arch, paint)
        paint.alpha = 255
        paint.strokeWidth = 2 * d
        if (status == Status.NONE) {
            paint.style = Paint.Style.STROKE
            paint.pathEffect = DashPathEffect(floatArrayOf(4 * d, 3 * d), 0f)
            canvas.drawPath(star, paint)
            return bitmap
        }
        canvas.drawPath(star, paint)
        paint.color = ctx.getColor(R.color.w_bg)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val s = 5 * d
        if (status == Status.MISSED) {
            canvas.drawLine(cx - s, cy - s, cx + s, cy + s, paint)
            canvas.drawLine(cx + s, cy - s, cx - s, cy + s, paint)
        } else canvas.drawArc(RectF(cx - s, cy - s, cx + s, cy + s), -60f, 300f, false, paint)
        return bitmap
    }
}
