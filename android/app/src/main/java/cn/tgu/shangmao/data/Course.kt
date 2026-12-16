package cn.tgu.shangmao.data

import org.json.JSONArray
import org.json.JSONObject

data class Course(
    val name: String,
    val teacher: String,
    val room: String,
    val day: Int,
    val start: Int,
    val end: Int,
    val ranges: List<Pair<Int, Int>>
) {
    fun active(week: Int): Boolean = ranges.any { week >= it.first && week <= it.second }

    fun toJson(): JSONObject {
        val arr = JSONArray()
        ranges.forEach { arr.put(JSONArray().put(it.first).put(it.second)) }
        return JSONObject()
            .put("name", name)
            .put("teacher", teacher)
            .put("room", room)
            .put("day", day)
            .put("start", start)
            .put("end", end)
            .put("ranges", arr)
    }

    companion object {
        fun fromJson(o: JSONObject): Course? {
            val name = o.optString("name").trim()
            if (name.isEmpty()) return null
            val ranges = ArrayList<Pair<Int, Int>>()
            val arr = o.optJSONArray("ranges")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONArray(i) ?: continue
                    val a = p.optInt(0)
                    val b = p.optInt(1)
                    if (a > 0 && b > 0) ranges.add(a to b)
                }
            }
            if (ranges.isEmpty()) {
                val w = o.optJSONArray("weeks")
                if (w != null && w.length() >= 2) {
                    val a = w.optInt(0)
                    val b = w.optInt(1)
                    if (a > 0 && b > 0) ranges.add(a to b)
                }
            }
            return Course(
                name = name,
                teacher = o.optString("teacher"),
                room = o.optString("room"),
                day = o.optInt("day"),
                start = o.optInt("start"),
                end = o.optInt("end"),
                ranges = ranges
            )
        }
    }
}
