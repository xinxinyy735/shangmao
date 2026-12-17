package cn.tgu.shangmao.data

data class PeriodInfo(val index: Int, val start: String, val end: String)

object SchoolPeriods {
    val winter: List<PeriodInfo> = listOf(
        PeriodInfo(1, "07:50", "08:30"),
        PeriodInfo(2, "08:40", "09:20"),
        PeriodInfo(3, "09:35", "10:15"),
        PeriodInfo(4, "10:30", "11:10"),
        PeriodInfo(5, "11:20", "12:00"),
        PeriodInfo(6, "13:45", "14:25"),
        PeriodInfo(7, "14:35", "15:15"),
        PeriodInfo(8, "15:35", "16:15"),
        PeriodInfo(9, "16:15", "16:55"),
        PeriodInfo(10, "18:30", "19:10"),
        PeriodInfo(11, "19:10", "19:50"),
        PeriodInfo(12, "20:00", "20:40"),
        PeriodInfo(13, "20:40", "21:20")
    )

    fun minutes(hhmm: String): Int {
        val p = hhmm.split(":")
        if (p.size != 2) return 0
        return (p[0].toIntOrNull() ?: 0) * 60 + (p[1].toIntOrNull() ?: 0)
    }

    fun timeRange(c: Course): String {
        val s = winter.firstOrNull { it.index == c.start } ?: return ""
        val e = winter.firstOrNull { it.index == c.end } ?: return ""
        return "${s.start}-${e.end}"
    }

    fun nowMinutes(): Int {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai"))
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    fun currentAndNext(today: List<Course>): Pair<Course?, Course?> {
        val now = nowMinutes()
        var live: Course? = null
        var next: Course? = null
        today.sortedBy { it.start }.forEach { c ->
            val s = winter.firstOrNull { it.index == c.start } ?: return@forEach
            val e = winter.firstOrNull { it.index == c.end } ?: return@forEach
            val sm = minutes(s.start)
            val em = minutes(e.end)
            if (now >= sm && now < em) live = c
            if (sm > now && next == null) next = c
        }
        return live to next
    }
}
