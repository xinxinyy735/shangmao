package cn.tgu.shangmao.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ScheduleParser {
    fun parseCourses(json: String): List<Course> {
        val out = ArrayList<Course>()
        try {
            val root = JSONObject(json)
            val arr = root.optJSONArray("courses") ?: return out
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                Course.fromJson(o)?.let { out.add(it) }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun importCourses(store: CourseStore, json: String): Boolean {
        val list = parseCourses(json)
        if (list.isEmpty()) return false
        store.save(list)
        return true
    }

    fun dormCount(json: String): Int {
        return try {
            JSONObject(json).optJSONArray("dorm")?.length() ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    fun saveDorm(ctx: Context, json: String) {
        try {
            val arr = JSONObject(json).optJSONArray("dorm") ?: return
            ctx.getSharedPreferences("tgu_v2", Context.MODE_PRIVATE)
                .edit().putString("dorm", arr.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    fun loadDorm(ctx: Context): List<DormRecord> {
        val out = ArrayList<DormRecord>()
        try {
            val s = ctx.getSharedPreferences("tgu_v2", Context.MODE_PRIVATE).getString("dorm", "") ?: return out
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    DormRecord(
                        room = o.optString("room"),
                        score = if (o.isNull("score")) null else o.optDouble("score").toFloat(),
                        level = o.optString("level"),
                        date = o.optString("date")
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return out
    }
}

data class DormRecord(val room: String, val score: Float?, val level: String, val date: String)
