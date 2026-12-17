package cn.tgu.shangmao.data

import android.content.Context
import org.json.JSONArray
import java.util.Calendar
import java.util.TimeZone

class CourseStore(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("tgu_v2", Context.MODE_PRIVATE)

    fun load(): List<Course> {
        val s = sp.getString("courses", "") ?: return emptyList()
        val out = ArrayList<Course>()
        try {
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { Course.fromJson(it)?.let { c -> out.add(c) } }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun save(list: List<Course>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString("courses", arr.toString()).apply()
    }

    fun week(): Int {
        val w = sp.getInt("week", 0)
        return if (w > 0) w else defaultWeek()
    }

    fun saveWeek(w: Int) {
        sp.edit().putInt("week", w).apply()
    }

    fun clear() {
        sp.edit().remove("courses").apply()
    }

    fun exportJson(): String {
        val arr = JSONArray()
        load().forEach { arr.put(it.toJson()) }
        return "{\"week\":${week()},\"courses\":${arr}}"
    }

    fun user(): String = sp.getString("user", "") ?: ""
    fun pass(): String = sp.getString("pass", "") ?: ""

    fun saveCred(u: String, p: String) {
        sp.edit().putString("user", u).putString("pass", p).apply()
    }

    private fun defaultWeek(): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
        cal.set(2026, Calendar.SEPTEMBER, 7, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        val days = ((System.currentTimeMillis() - start) / 86400000L).toInt()
        return maxOf(1, days / 7 + 1)
    }
}
