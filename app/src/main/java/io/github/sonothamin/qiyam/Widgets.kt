package io.github.sonothamin.qiyam

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

private const val TICK = "io.github.sonothamin.qiyam.TICK"
private val NAMES = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

open class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == TICK) Widgets.refresh(ctx) else super.onReceive(ctx, intent)
    }
}

class SmallPrayerWidget : PrayerWidget()

object Widgets {
    /** Redraws every placed widget and books the next redraw. */
    fun refresh(ctx: Context) {
        val manager = AppWidgetManager.getInstance(ctx)
        val placed = listOf(PrayerWidget::class.java to R.layout.widget_prayer,
            SmallPrayerWidget::class.java to R.layout.widget_prayer_small)
            .map { (type, layout) -> manager.getAppWidgetIds(ComponentName(ctx, type)) to layout }
            .filter { it.first.isNotEmpty() }
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val tick = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, PrayerWidget::class.java).setAction(TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(tick)
        if (placed.isEmpty()) return

        val cfg = ctx.prefs().config()
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val city = cfg.here
        if (city == null) {
            placed.forEach { (ids, layout) ->
                val v = RemoteViews(ctx.packageName, layout)
                v.setOnClickPendingIntent(R.id.root, open)
                v.setViewVisibility(R.id.content, View.GONE)
                v.setViewVisibility(R.id.empty, View.VISIBLE)
                manager.updateAppWidget(ids, v)
            }
            return
        }

        val now = ZonedDateTime.now(ZoneId.of(city.zone))
        val date = now.toLocalDate()
        fun of(d: LocalDate) = day(city, cfg.hanafi, d, cfg.calc)
        val m = moment(of(date.minusDays(1)), of(date), of(date.plusDays(1)), now)
        val forbidden = m.forbidden
        val current = m.current
        val prayer = (current ?: m.next).prayer
        val from = forbidden?.from ?: current?.start ?: m.gapStart
        val to = forbidden?.to ?: current?.end ?: m.next.start
        val length = Duration.between(from, to).seconds.coerceAtLeast(1)
        val done = (Duration.between(from, now).seconds * 1000 / length).toInt().coerceIn(0, 1000)
        val running = forbidden != null || current != null
        val next = "${prayerName(m.next.prayer, m.next.date)}  ${m.next.start.clock()}"

        placed.forEach { (ids, layout) ->
            val v = RemoteViews(ctx.packageName, layout)
            v.setOnClickPendingIntent(R.id.root, open)
            v.setViewVisibility(R.id.content, View.VISIBLE)
            v.setViewVisibility(R.id.empty, View.GONE)
            v.setTextViewText(R.id.hijri,
                DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(date)) + " AH")
            v.setTextViewText(R.id.place, city.name)
            v.setTextViewText(R.id.name, prayerName(prayer, (current ?: m.next).date))
            v.setTextViewText(R.id.arabic, if (prayer == 1 && (current ?: m.next).date.dayOfWeek == DayOfWeek.FRIDAY) "الجمعة" else NAMES[prayer])
            v.setViewVisibility(R.id.state, if (forbidden == null) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.caution, if (forbidden == null) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.state, if (current != null) "now" else "coming up")
            v.setTextViewText(R.id.caution, "forbidden · ${forbidden?.label.orEmpty()}")
            val base = SystemClock.elapsedRealtime() + Duration.between(now, to).toMillis()
            v.setChronometer(R.id.left, base, if (running) "%s left" else "in %s", true)
            v.setChronometerCountDown(R.id.left, true)
            v.setProgressBar(R.id.progress, 1000, done, false)
            v.setTextViewText(R.id.from, from.clock())
            v.setTextViewText(R.id.to, to.clock())
            v.setTextViewText(R.id.next, next)
            manager.updateAppWidget(ids, v)
        }

        // Redraw at the next change, or within five minutes to move the bar. Does not wake the phone.
        val changes = listOfNotNull(to, m.next.start, forbidden?.to,
            date.plusDays(1).atStartOfDay(now.zone)) + of(date).forbidden.map { it.from }
        val at = minOf(changes.filter { it.isAfter(now) }.minOf { it.toInstant().toEpochMilli() },
            System.currentTimeMillis() + 300_000)
        if (Reminders.exact(ctx)) alarms.setExact(AlarmManager.RTC, at, tick)
        else alarms.set(AlarmManager.RTC, at, tick)
    }
}
