package app.unplug

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

/**
 * A named schedule, e.g. "Work: Instagram and TikTok, Mon–Fri 9:00–17:00".
 * Times are minutes after midnight. If [end] is earlier than [start] the schedule runs
 * overnight (22:00–07:00). If they are equal it runs all day.
 * [days] is a bit mask: bit 0 = Monday … bit 6 = Sunday. For overnight schedules,
 * the day is the day it starts.
 */
data class Schedule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val days: Int = WEEKDAYS,
    val start: Int = 9 * 60,
    val end: Int = 17 * 60,
    val packages: Set<String> = emptySet(),
    val enabled: Boolean = true,
    /** A tag tap lifts the current period: blocking stays off until this time. */
    val liftedUntil: Long = 0L,
) {
    companion object {
        const val WEEKDAYS = 0b0011111
        const val EVERY_DAY = 0b1111111
        val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
        val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        /** 0 = Monday … 6 = Sunday. */
        fun dayIndex(cal: Calendar) = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

        fun fromJson(o: JSONObject): Schedule {
            val pkgs = o.optJSONArray("pkgs") ?: JSONArray()
            return Schedule(
                id = o.getString("id"),
                name = o.optString("name", "Schedule"),
                days = o.optInt("days", WEEKDAYS),
                start = o.optInt("start", 9 * 60),
                end = o.optInt("end", 17 * 60),
                packages = (0 until pkgs.length()).map { pkgs.getString(it) }.toSet(),
                enabled = o.optBoolean("on", true),
                liftedUntil = o.optLong("lifted", 0L),
            )
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("days", days)
        .put("start", start).put("end", end)
        .put("pkgs", JSONArray(packages.toList()))
        .put("on", enabled).put("lifted", liftedUntil)

    fun isDayOn(day: Int) = (days and (1 shl day)) != 0

    /** If this schedule's time window is running at [now], when it ends; otherwise null. */
    fun currentPeriodEnd(now: Long): Long? {
        if (!enabled || packages.isEmpty() || days == 0) return null
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val today = dayIndex(cal)
        val yesterday = (today + 6) % 7

        fun at(dayOffset: Int, min: Int): Long = (cal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, min / 60)
            set(Calendar.MINUTE, min % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return when {
            start == end -> if (isDayOn(today)) at(1, 0) else null
            start < end -> if (isDayOn(today) && minute >= start && minute < end) at(0, end) else null
            isDayOn(today) && minute >= start -> at(1, end)
            isDayOn(yesterday) && minute < end -> at(0, end)
            else -> null
        }
    }

    /** True when this schedule is blocking right now (running and not lifted by a tag tap). */
    fun isBlockingNow(now: Long): Boolean {
        val end = currentPeriodEnd(now) ?: return false
        return liftedUntil < end
    }

    /** E.g. "Mon–Fri 09:00–17:00". */
    fun describe(c: Context): String {
        val fmt = android.text.format.DateFormat.getTimeFormat(c)
        fun time(min: Int) = fmt.format(Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60)
        }.time)
        val dayText = when (days) {
            EVERY_DAY -> "Every day"
            WEEKDAYS -> "Mon–Fri"
            0b1100000 -> "Weekends"
            0 -> "No days"
            else -> (0..6).filter { isDayOn(it) }.joinToString(", ") { DAY_NAMES[it] }
        }
        val timeText = if (start == end) "all day" else "${time(start)}–${time(end)}"
        return "$dayText, $timeText"
    }
}

/** Saved schedules. Cached in memory because the blocker checks them very often. */
object Schedules {
    @Volatile private var cache: List<Schedule>? = null

    private fun sp(c: Context) = c.getSharedPreferences("unplug", Context.MODE_PRIVATE)

    fun all(c: Context): List<Schedule> = cache ?: load(c).also { cache = it }

    fun get(c: Context, id: String): Schedule? = all(c).firstOrNull { it.id == id }

    fun put(c: Context, s: Schedule) {
        val list = all(c).toMutableList()
        val i = list.indexOfFirst { it.id == s.id }
        if (i >= 0) list[i] = s else list.add(s)
        save(c, list)
    }

    fun delete(c: Context, id: String) = save(c, all(c).filter { it.id != id })

    /** Tag tap while blocked: pause every running schedule until its current period ends. */
    fun liftActive(c: Context, now: Long) {
        save(c, all(c).map { s ->
            val end = s.currentPeriodEnd(now)
            if (end != null && s.liftedUntil < end) s.copy(liftedUntil = end) else s
        })
    }

    /** Tag tap to unplug: switch back on any running schedules that a tap had lifted. */
    fun unliftActive(c: Context, now: Long): Int {
        var count = 0
        save(c, all(c).map { s ->
            if (s.currentPeriodEnd(now) != null && !s.isBlockingNow(now)) {
                count++
                s.copy(liftedUntil = 0L)
            } else s
        })
        return count
    }

    private fun load(c: Context): List<Schedule> = try {
        val arr = JSONArray(sp(c).getString("schedules", "[]"))
        (0 until arr.length()).map { Schedule.fromJson(arr.getJSONObject(it)) }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(c: Context, list: List<Schedule>) {
        cache = list
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp(c).edit().putString("schedules", arr.toString()).commit()
    }
}

/** Works out what is blocked right now, from the tag and from schedules. */
object Blocker {
    /** Package names blocked right now. */
    fun blockedNow(c: Context, now: Long = System.currentTimeMillis()): Set<String> {
        val set = HashSet<String>()
        if (Prefs.isBlocking(c)) set += Prefs.blockedPackages(c)
        for (s in Schedules.all(c)) if (s.isBlockingNow(now)) set += s.packages
        return set
    }

    /** Schedules blocking right now, with the time each one ends. */
    fun activeSchedules(c: Context, now: Long = System.currentTimeMillis()): List<Pair<Schedule, Long>> =
        Schedules.all(c).mapNotNull { s ->
            if (s.isBlockingNow(now)) s.currentPeriodEnd(now)?.let { s to it } else null
        }

    fun isAnythingBlocked(c: Context, now: Long = System.currentTimeMillis()) =
        Prefs.isBlocking(c) || activeSchedules(c, now).isNotEmpty()

    /** Ends all blocking now: the tag list and any running schedules (until their next start). */
    fun unblockAll(c: Context, now: Long = System.currentTimeMillis()) {
        Prefs.setBlocking(c, false)
        Schedules.liftActive(c, now)
    }
}
