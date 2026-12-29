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

open class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == TICK) Widgets.refresh(ctx) else super.onReceive(ctx, intent)
    }
}

class SmallPrayerWidget : PrayerWidget()
class RowPrayerWidget : PrayerWidget()

/** setTextViewText, in the language's digits. */
private fun RemoteViews.write(id: Int, text: CharSequence) = setTextViewText(id, Lang.digits(text.toString()))

object Widgets {
    /** Short hours, without am or pm, so two fit on a line. */
    private fun span(from: ZonedDateTime, to: ZonedDateTime) =
        DateTimeFormatter.ofPattern("h:mm").let { "${from.format(it)} – ${to.format(it)}" }

    /** The day's times with sunrise, marking the prayer the widget is showing. */
    private fun strip(ctx: Context, v: RemoteViews, today: Day, shown: Int, next: Window) {
        val short = DateTimeFormatter.ofPattern("h:mm")
        v.removeAllViews(R.id.strip)
        fun cell(name: String, time: ZonedDateTime, on: Boolean) {
            val c = RemoteViews(ctx.packageName, if (on) R.layout.widget_cell_on else R.layout.widget_cell)
            c.write(R.id.cellName, name)
            c.write(R.id.cellTime, time.format(short))
            v.addView(R.id.strip, c)
        }
        for (i in 0..4) {
            // Once today's prayers are over, Fajr is tomorrow's.
            val tomorrow = i == next.prayer && next.date.isAfter(today.date)
            cell(prayerName(i, if (tomorrow) next.date else today.date),
                if (tomorrow) next.start else today.starts[i], i == shown)
            if (i == 0) cell(tr("Sunrise"), today.sunrise, false)
        }
    }

    /** Redraws every placed widget and books the next redraw. */
    fun refresh(ctx: Context) {
        Lang.load(ctx)
        val manager = AppWidgetManager.getInstance(ctx)
        val placed = listOf(PrayerWidget::class.java to R.layout.widget_prayer,
            SmallPrayerWidget::class.java to R.layout.widget_prayer_small,
            RowPrayerWidget::class.java to R.layout.widget_prayer_row)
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
                v.write(R.id.empty, tr("Open Qiyam to set your place"))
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
        // The time is left out when it is the one the current waqt ends at.
        val following = prayerName(m.next.prayer, m.next.date)
        val next = if (running && m.next.start == to) tr("Then {0}", following) else "$following  ${m.next.start.clock()}"

        placed.forEach { (ids, layout) ->
            val v = RemoteViews(ctx.packageName, layout)
            v.setOnClickPendingIntent(R.id.root, open)
            v.setViewVisibility(R.id.content, View.VISIBLE)
            v.setViewVisibility(R.id.empty, View.GONE)
            v.write(R.id.name, prayerName(prayer, (current ?: m.next).date))
            v.write(R.id.arabic, arabicName(prayer, (current ?: m.next).date))
            v.setViewVisibility(R.id.name, if (forbidden == null) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.state, if (forbidden == null) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.caution, if (forbidden == null) View.GONE else View.VISIBLE)
            v.write(R.id.state, if (current != null) tr("now") else tr("coming up"))
            v.write(R.id.caution, tr("Forbidden · {0}", tr(forbidden?.label.orEmpty())))
            val base = SystemClock.elapsedRealtime() + Duration.between(now, to).toMillis()
            v.setChronometer(R.id.left, base, if (running) tr("{0} left", "%s") else tr("in {0}", "%s"), true)
            v.setChronometerCountDown(R.id.left, true)
            v.setProgressBar(R.id.progress, 1000, done, false)
            v.write(R.id.to, tr(if (running) "Until {0}" else "At {0}", to.clock()))
            v.write(R.id.next, next)
            // The 4x1 lists what is on and what follows, with their hours.
            v.setViewVisibility(R.id.nowRow, if (running) View.VISIBLE else View.GONE)
            v.write(R.id.span, span(from, to))
            v.write(R.id.nextName, following)
            v.write(R.id.nextSpan, span(m.next.start, m.next.end))
            v.write(R.id.date,
                DateTimeFormatter.ofPattern("d MMMM").format(HijrahDate.from(date)) + " · " + city.name)
            if (layout == R.layout.widget_prayer) {
                val on = (current ?: m.next).date
                v.setImageViewBitmap(R.id.arch, widgetArch)
                v.setImageViewBitmap(R.id.kufi, kufi(ctx, arabicName(prayer, on)))
                v.setContentDescription(R.id.kufi, arabicName(prayer, on))
                v.write(R.id.city, city.name)
                v.write(R.id.date,
                    DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(date)))
                strip(ctx, v, of(date), prayer, m.next)
            }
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
