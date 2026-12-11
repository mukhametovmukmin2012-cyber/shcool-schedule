package com.raspisanie.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.io.File
import java.util.Calendar

class ScheduleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Planner.refresh(context)
    }
    override fun onEnabled(context: Context) {
        Planner.refresh(context)
    }
}

class Receiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "REMIND") {
            Notifier.show(
                context,
                intent.getStringExtra("name") ?: "",
                intent.getStringExtra("room") ?: "",
                intent.getIntExtra("min", 2)
            )
        }
        Planner.refresh(context)
    }
}

object Notifier {
    fun show(c: Context, name: String, room: String, min: Int) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("lessons", "Уроки", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = (if (room.isNotEmpty()) "Кабинет $room · " else "") + "осталось $min ${plural(min)}"
        val n = Notification.Builder(c, "lessons")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Скоро урок: $name")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(1001, n)
    }
}

object Alarms {
    private fun pi(c: Context, code: Int, action: String, name: String = "", room: String = "", min: Int = 0): PendingIntent {
        val i = Intent(c, Receiver::class.java).setAction(action)
            .putExtra("name", name).putExtra("room", room).putExtra("min", min)
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun set(c: Context, at: Long, code: Int, action: String, name: String = "", room: String = "", min: Int = 0) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(c, code, action, name, room, min)
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }

    fun cancel(c: Context, code: Int, action: String) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, code, action))
    }
}

object Planner {
    fun refresh(c: Context) {
        WidgetUi.update(c)
        plan(c)
    }

    private fun day(off: Int): Calendar {
        val k = Calendar.getInstance()
        k.add(Calendar.DAY_OF_YEAR, off)
        return k
    }

    fun lessonsFor(c: Context, off: Int): List<Lesson> {
        val i = (day(off).get(Calendar.DAY_OF_WEEK) + 5) % 7
        return if (i < 5) Store.lessons(c, i) else emptyList()
    }

    private fun at(off: Int, minutes: Int): Long {
        val k = day(off)
        k.set(Calendar.HOUR_OF_DAY, 0)
        k.set(Calendar.MINUTE, 0)
        k.set(Calendar.SECOND, 0)
        k.set(Calendar.MILLISECOND, 0)
        k.add(Calendar.MINUTE, minutes)
        return k.timeInMillis
    }

    private fun plan(c: Context) {
        val now = System.currentTimeMillis()

        var tick = at(1, 0)
        for (off in 0..7) {
            for (l in lessonsFor(c, off)) {
                for (m in intArrayOf(l.start, l.end)) {
                    val t = at(off, m)
                    if (t > now && t < tick) tick = t
                }
            }
        }
        val k = Calendar.getInstance()
        val sec = k.get(Calendar.HOUR_OF_DAY) * 3600 + k.get(Calendar.MINUTE) * 60 + k.get(Calendar.SECOND)
        if (lessonsFor(c, 0).any { sec >= it.start * 60 && sec < it.end * 60 }) {
            tick = minOf(tick, now + 60_000 - now % 60_000)
        }
        Alarms.set(c, tick, 1, "TICK")

        val rm = Store.remind(c)
        var best = Long.MAX_VALUE
        var bl: Lesson? = null
        if (rm > 0) {
            for (off in 0..7) {
                for (l in lessonsFor(c, off)) {
                    val t = at(off, l.start - rm)
                    if (t > now && t < best) {
                        best = t
                        bl = l
                    }
                }
            }
        }
        val chosen = bl
        if (chosen != null) {
            Alarms.set(c, best, 2, "REMIND", chosen.name, chosen.room, rm)
        } else {
            Alarms.cancel(c, 2, "REMIND")
        }
    }
}

object WidgetUi {
    private fun two(n: Int) = if (n < 10) "0$n" else "$n"
    private fun hm(x: Int) = two(x / 60) + ":" + two(x % 60)
    private fun line(l: Lesson) = hm(l.start) + "–" + hm(l.end) + (if (l.room.isNotEmpty()) " · каб. " + l.room else "") + "\n" + l.name

    fun update(c: Context) {
        val mgr = AppWidgetManager.getInstance(c)
        val ids = mgr.getAppWidgetIds(ComponentName(c, ScheduleWidget::class.java))
        if (ids.isEmpty()) return
        val v = RemoteViews(c.packageName, R.layout.widget)
        bind(c, v)
        mgr.updateAppWidget(ids, v)
    }

    private fun bind(c: Context, v: RemoteViews) {
        val ls = Planner.lessonsFor(c, 0)
        val cal = Calendar.getInstance()
        val weekend = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 >= 5
        val nowSec = cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)

        var status = ""
        var brk = false
        var chip = ""
        var title = ""
        var room = ""
        var target = 0L
        var label = ""
        var progress = -1
        var next = listOf<Lesson>()

        if (weekend) {
            status = "Выходные"; brk = true; title = "Выходные"
        } else if (ls.isEmpty()) {
            status = "Нет уроков"; brk = true; title = "Уроков нет"
        } else {
            val cur = ls.indexOfFirst { nowSec >= it.start * 60 && nowSec < it.end * 60 }
            val up = ls.indexOfFirst { it.start * 60 > nowSec }
            if (cur >= 0) {
                val l = ls[cur]
                status = "Сейчас идёт урок"
                chip = "${cur + 1}-й урок · ${hm(l.start)}–${hm(l.end)}"
                title = l.name; room = l.room
                target = System.currentTimeMillis() + (l.end * 60 - nowSec) * 1000L
                label = "До конца %s"
                progress = (nowSec - l.start * 60) * 100 / ((l.end - l.start) * 60)
                next = ls.drop(cur + 1).take(2)
            } else if (up >= 0) {
                val l = ls[up]
                status = if (up == 0) "Скоро уроки" else "Перемена"
                brk = true
                chip = "${up + 1}-й урок · ${hm(l.start)}–${hm(l.end)}"
                title = l.name; room = l.room
                target = System.currentTimeMillis() + (l.start * 60 - nowSec) * 1000L
                label = "До начала %s"
                next = ls.drop(up + 1).take(2)
            } else {
                status = "Уроки закончились"; brk = true; title = "На сегодня всё"
            }
        }

        val col = Store.color(c)
        fun tint(id: Int, def: Int) = v.setTextColor(id, if (col != 0) col else def)

        v.setTextViewText(R.id.status, status.uppercase())
        tint(R.id.status, if (brk) 0xFFFF8A3D.toInt() else 0xFF5CC8FF.toInt())
        v.setTextViewText(R.id.chip, chip)
        v.setViewVisibility(R.id.chip, if (chip.isEmpty()) View.GONE else View.VISIBLE)
        tint(R.id.chip, 0xFFB9C2DE.toInt())
        v.setTextViewText(R.id.title, title)
        tint(R.id.title, 0xFFFFFFFF.toInt())
        v.setTextViewText(R.id.room, if (room.isEmpty()) "" else "Кабинет $room")
        v.setViewVisibility(R.id.room, if (room.isEmpty()) View.GONE else View.VISIBLE)
        tint(R.id.room, 0xFFB9C2DE.toInt())
        tint(R.id.count, 0xFF5CC8FF.toInt())
        tint(R.id.n1, 0xFFFFFFFF.toInt())
        tint(R.id.n2, 0xFFFFFFFF.toInt())

        if (progress >= 0) {
            v.setViewVisibility(R.id.bar, View.VISIBLE)
            v.setProgressBar(R.id.bar, 100, progress, false)
        } else {
            v.setViewVisibility(R.id.bar, View.GONE)
        }

        if (target > 0) {
            v.setViewVisibility(R.id.count, View.VISIBLE)
            v.setChronometerCountDown(R.id.count, true)
            v.setChronometer(R.id.count, SystemClock.elapsedRealtime() + (target - System.currentTimeMillis()), label, true)
        } else {
            v.setViewVisibility(R.id.count, View.GONE)
        }

        val ids = intArrayOf(R.id.n1, R.id.n2)
        for (i in ids.indices) {
            if (i < next.size) {
                v.setViewVisibility(ids[i], View.VISIBLE)
                v.setTextViewText(ids[i], line(next[i]))
            } else {
                v.setViewVisibility(ids[i], View.GONE)
            }
        }

        val f = File(c.filesDir, "bg.jpg")
        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        if (bmp != null) {
            v.setImageViewBitmap(R.id.bgimg, bmp)
            v.setViewVisibility(R.id.bgimg, View.VISIBLE)
        } else {
            v.setViewVisibility(R.id.bgimg, View.GONE)
        }
        val a = if (bmp != null) 255 * (100 - Store.tr(c)) / 100 else 0
        v.setInt(R.id.dim, "setBackgroundColor", Color.argb(a, 11, 16, 32))

        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.root, open)
    }
}
