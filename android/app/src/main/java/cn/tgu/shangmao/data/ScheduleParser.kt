package cn.tgu.shangmao.data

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
}
