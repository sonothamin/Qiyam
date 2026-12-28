package io.github.sonothamin.qiyam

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
private const val CHANNEL = "prayer"

private enum class Kind { EARLY, START, ENDING }
private class Event(val at: Long, val date: LocalDate, val prayer: Int, val kind: Kind, val start: String)

private fun events(cfg: Config): List<Event> {
    val city = cfg.here ?: return emptyList()
    val n = cfg.notify
    val today = LocalDate.now(ZoneId.of(city.zone))
    val clock = DateTimeFormatter.ofPattern("h:mm a")
    return (-1L..2L).flatMap { offset ->
        val d = day(city, cfg.hanafi, today.plusDays(offset), cfg.calc)
        (0..4).filter { n.has(it) }.flatMap { i ->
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
    fun exact(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
        ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Forgets anything already due, so a changed setting does not ring for the past. */
    fun reset(ctx: Context) {
        ctx.prefs().edit().putLong("fired", System.currentTimeMillis()).apply()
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
        ctx.prefs().edit().putLong("fired", now).apply()
        schedule(ctx)
    }

    private fun post(ctx: Context, cfg: Config, e: Event) {
        if (e.kind == Kind.ENDING && Db(ctx).use { it.day(e.date)[e.prayer] } != Status.NONE) return
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Prayer reminders",
            NotificationManager.IMPORTANCE_HIGH))
        val name = PRAYERS[e.prayer]
        val title = when (e.kind) {
            Kind.EARLY -> "$name in ${cfg.notify.early} min"
            Kind.START -> "$name time"
            Kind.ENDING -> "$name ends in ${cfg.notify.ending} min"
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val icon = Icon.createWithResource(ctx, R.drawable.ic_notify)
        val builder = Notification.Builder(ctx, CHANNEL).setSmallIcon(icon).setContentTitle(title)
            .setContentText("Starts ${e.start}").setContentIntent(open).setAutoCancel(true)
        if (e.kind != Kind.EARLY) {
            val log = PendingIntent.getBroadcast(ctx, e.prayer + 1,
                Intent(ctx, ReminderReceiver::class.java).setAction(PRAYED)
                    .putExtra("date", e.date.toString()).putExtra("prayer", e.prayer),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(Notification.Action.Builder(icon, "Prayed", log).build())
        }
        manager.notify(e.prayer, builder.build())
    }
}

/** Alarms, the "Prayed" button, and anything that makes the set alarm wrong or lost. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            FIRE -> Reminders.deliver(ctx)
            PRAYED -> {
                val date = intent.getStringExtra("date") ?: return
                val prayer = intent.getIntExtra("prayer", -1)
                if (prayer !in 0..4) return
                Db(ctx).use { it.set(LocalDate.parse(date), prayer, Status.PRAYED) }
                ctx.getSystemService(NotificationManager::class.java).cancel(prayer)
            }
            else -> Reminders.schedule(ctx)
        }
    }
}
