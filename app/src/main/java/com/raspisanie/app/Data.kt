package com.raspisanie.app

import android.content.Context

data class Lesson(val start: Int, val end: Int, val name: String, val room: String)

fun plural(n: Int): String {
    val x = n % 100
    val y = n % 10
    return if (x in 11..19) "минут" else if (y == 1) "минута" else if (y in 2..4) "минуты" else "минут"
}

object Store {
    const val DEFAULT = "08:30-09:10 Алгебра 201\n09:20-10:00 Русский язык 202\n10:15-10:55 Физика 203\n11:10-11:50 История 204\n12:05-12:45 Английский 205"
    val DAYS = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница")

    private fun p(c: Context) = c.getSharedPreferences("s", Context.MODE_PRIVATE)
    fun text(c: Context, d: Int): String = p(c).getString("d$d", null) ?: p(c).getString("text", DEFAULT) ?: DEFAULT
    fun setText(c: Context, d: Int, v: String) { p(c).edit().putString("d$d", v).apply() }
    fun remind(c: Context): Int = p(c).getInt("remind", 2)
    fun setRemind(c: Context, v: Int) { p(c).edit().putInt("remind", v).apply() }
    fun tr(c: Context): Int = p(c).getInt("tr", 45)
    fun setTr(c: Context, v: Int) { p(c).edit().putInt("tr", v).apply() }
    fun color(c: Context): Int = p(c).getInt("color", 0)
    fun setColor(c: Context, v: Int) { p(c).edit().putInt("color", v).apply() }

    private val LINE = Regex("^(\\d{1,2}):(\\d{2})\\s*[-–—]\\s*(\\d{1,2}):(\\d{2})\\s+(.+)\$")
    private val ROOM = Regex("^(.*?)\\s+(\\S*\\d\\S*)\$")

    fun lessons(c: Context, d: Int): List<Lesson> = parse(text(c, d))

    fun parse(t: String): List<Lesson> = t.lines().mapNotNull { raw ->
        val m = LINE.find(raw.trim()) ?: return@mapNotNull null
        val g = m.groupValues
        var name = g[5].trim()
        var room = ""
        val r = ROOM.find(name)
        if (r != null) {
            name = r.groupValues[1]
            room = r.groupValues[2]
        }
        Lesson(g[1].toInt() * 60 + g[2].toInt(), g[3].toInt() * 60 + g[4].toInt(), name, room)
    }.sortedBy { it.start }
}
