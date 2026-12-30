package io.github.sonothamin.qiyam

import androidx.core.content.edit
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val FIRE = "io.github.sonothamin.qiyam.FIRE"
private const val PRAYED = "io.github.sonothamin.qiyam.PRAYED"

/** Each kind is its own notification category, with its own sound and switch in system settings. */
private enum class Kind(val channel: String, val title: String, val about: String, val importance: Int) {
    START("start", "Prayer time", "When a prayer begins", NotificationManager.IMPORTANCE_HIGH),
    EARLY("early", "Heads-up", "Shortly before a prayer begins", NotificationManager.IMPORTANCE_DEFAULT),
    ENDING("ending", "Not logged yet", "Before a prayer's time runs out", NotificationManager.IMPORTANCE_HIGH),
    JUMUAH("jumuah", "Jumu’ah warning", "Friday, after missed weeks", NotificationManager.IMPORTANCE_DEFAULT)
}
private class Event(val at: Long, val date: LocalDate, val prayer: Int, val kind: Kind, val start: String,
                    /** For Jumu’ah: the notice due once Asr begins, not the one before the prayer. */
                    val asrBegun: Boolean = false)

private fun events(cfg: Config): List<Event> {
    val city = cfg.here ?: return emptyList()
    val n = cfg.notify
    val today = LocalDate.now(ZoneId.of(city.zone))
    val clock = DateTimeFormatter.ofPattern("h:mm a")
    return (-1L..2L).flatMap { offset ->
        val d = day(city, cfg.hanafi, today.plusDays(offset), cfg.calc)
        // Friday: an hour before the prayer, and again as Asr begins. JumuahAlert decides which is due.
        val friday = if (cfg.jumuah && d.date.dayOfWeek == java.time.DayOfWeek.FRIDAY)
            listOf(d.starts[1].minusHours(1) to false, d.starts[2] to true).map { (at, asrBegun) ->
                Event(at.toInstant().toEpochMilli(), d.date, 1, Kind.JUMUAH, at.format(clock), asrBegun)
            } else emptyList()
        friday + (0..4).filter { n.has(it) }.flatMap { i ->
            val start = d.starts[i].format(clock)
            fun event(at: java.time.ZonedDateTime, k: Kind) =
                Event(at.toInstant().toEpochMilli(), d.date, i, k, start)
            listOfNotNull(event(d.starts[i], Kind.START),
                if (n.early > 0) event(d.starts[i].minusMinutes(n.early.toLong()), Kind.EARLY) else null,
                if (n.ending > 0) event(d.ends[i].minusMinutes(n.ending.toLong()), Kind.ENDING) else null)
        }
    }
}

object Reminders {
    /** Safe to repeat: Android keeps whatever the person has since changed. */
    fun register(ctx: Context) {
        Lang.load(ctx)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(Kind.entries.map { kind ->
            NotificationChannel(kind.channel, tr(kind.title), kind.importance).apply { description = tr(kind.about) }
        })
        // The single category used before these three.
        manager.deleteNotificationChannel("prayer")
    }

    fun exact(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
        ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Forgets anything already due, so a changed setting does not ring for the past. */
    fun reset(ctx: Context) {
        ctx.prefs().edit { putLong("fired", System.currentTimeMillis()) }
        schedule(ctx)
    }

    /** Only the next reminder is ever set; each one sets the one after it. */
    fun schedule(ctx: Context) {
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(ctx, 0,
            Intent(ctx, ReminderReceiver::class.java).setAction(FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarms.cancel(fire)
        val cfg = ctx.prefs().config()
        if (!cfg.notify.on) return
        val since = maxOf(ctx.prefs().getLong("fired", 0), System.currentTimeMillis() - 600_000)
        val next = events(cfg).filter { it.at > since }.minOfOrNull { it.at } ?: return
        if (exact(ctx)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire)
    }

    fun deliver(ctx: Context) {
        val now = System.currentTimeMillis() + 5_000
        val since = maxOf(ctx.prefs().getLong("fired", 0), now - 1_800_000)
        val cfg = ctx.prefs().config()
        if (cfg.notify.on) events(cfg).filter { it.at in (since + 1)..now }.forEach { post(ctx, cfg, it) }
        ctx.prefs().edit { putLong("fired", now) }
        schedule(ctx)
    }

    private fun post(ctx: Context, cfg: Config, e: Event) {
        if (e.kind == Kind.ENDING && Db.get(ctx).day(e.date)[e.prayer] != Status.NONE) return
        val manager = ctx.getSystemService(NotificationManager::class.java)
        if (e.kind == Kind.JUMUAH) {
            JumuahAlert.show(ctx, cfg, e.date, e.asrBegun)
            return
        }
        val name = prayerName(e.prayer, e.date)
        val title = when (e.kind) {
            Kind.EARLY -> tr("{0} in {1} min", name, cfg.notify.early)
            Kind.START -> tr("{0} time", name)
            Kind.ENDING -> tr("{0} ends in {1} min", name, cfg.notify.ending)
            Kind.JUMUAH -> return
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val icon = Icon.createWithResource(ctx, R.drawable.ic_notify)
        val builder = Notification.Builder(ctx, e.kind.channel).setCategory(Notification.CATEGORY_REMINDER).setSmallIcon(icon).setContentTitle(title)
            .setContentText(tr("Starts {0}", e.start)).setContentIntent(open).setAutoCancel(true)
        if (e.kind != Kind.EARLY) {
            val log = PendingIntent.getBroadcast(ctx, e.prayer + 1,
                Intent(ctx, ReminderReceiver::class.java).setAction(PRAYED)
                    .putExtra("date", e.date.toString()).putExtra("prayer", e.prayer),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(Notification.Action.Builder(icon, tr("Prayed"), log).build())
        }
        manager.notify(e.prayer, builder.build())
    }
}

/** Alarms, the "Prayed" button, and anything that makes the set alarm wrong or lost. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.register(ctx)
        ctx.prefs().config()
        when (intent.action) {
            FIRE -> Reminders.deliver(ctx)
            PRAYED -> {
                val date = intent.getStringExtra("date") ?: return
                val prayer = intent.getIntExtra("prayer", -1)
                if (prayer !in 0..4) return
                Db.get(ctx).set(LocalDate.parse(date), prayer, Status.PRAYED)
                val manager = ctx.getSystemService(NotificationManager::class.java)
                manager.cancel(prayer)
                if (jumuah(prayer, LocalDate.parse(date))) manager.cancel(JUMUAH_ID)
                Widgets.refresh(ctx)
            }
            JUMUAH_PRAYED, JUMUAH_EXCUSED -> {
                val date = LocalDate.parse(intent.getStringExtra("date") ?: return)
                Db.get(ctx).set(date, 1, if (intent.action == JUMUAH_PRAYED) Status.PRAYED else Status.EXCUSED)
                val manager = ctx.getSystemService(NotificationManager::class.java)
                manager.cancel(JUMUAH_ID)
                manager.cancel(1)
                Widgets.refresh(ctx)
            }
            JUMUAH_LATER -> JumuahAlert.later(ctx, LocalDate.parse(intent.getStringExtra("date") ?: return))
            JUMUAH_AGAIN -> JumuahAlert.show(ctx, ctx.prefs().config(),
                LocalDate.parse(intent.getStringExtra("date") ?: return), false)
            else -> {
                Reminders.schedule(ctx)
                Widgets.refresh(ctx)
            }
        }
    }
}
