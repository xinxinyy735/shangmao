package cn.tgu.shangmao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.Course
import cn.tgu.shangmao.data.SchoolPeriods
import java.util.Calendar
import java.util.TimeZone

private val RowH: Dp = 52.dp
private val LeftW: Dp = 22.dp
private const val Rows = 13

private fun dayNumber(week: Int, day: Int): Int {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
    cal.set(2026, Calendar.SEPTEMBER, 7, 0, 0, 0)
    cal.add(Calendar.DAY_OF_MONTH, (week - 1) * 7 + (day - 1))
    return cal.get(Calendar.DAY_OF_MONTH)
}

private fun todayWeekday(): Int {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
    val w = cal.get(Calendar.DAY_OF_WEEK)
    return if (w == 1) 7 else w - 1
}

@Composable
fun ScheduleScreen(courses: List<Course>, week: Int, onWeek: (Int) -> Unit) {
    val today = todayWeekday()
    val todayCourses = courses.filter { it.day == today && it.active(week) }

    Column(Modifier.fillMaxSize()) {
        PageHeader("课程表", "${androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("tgu_v2", 0).getString("term_label", "2026-2027 学年 第 1 学期")} · 第 $week 周")
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { onWeek(week - 1) }) { Text("◀") }
            Text("第 $week 周", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            TextButton(onClick = { onWeek(week + 1) }) { Text("▶") }
        }

        val (live, next) = SchoolPeriods.currentAndNext(todayCourses)
        if (live != null || next != null) {
            val c = live ?: next!!
            val label = if (live != null) "正在上课" else "下一节"
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .background(Color(0x2245A0E0), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$label ${c.name}", fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text(SchoolPeriods.timeRange(c), fontSize = 11.sp, color = Color.Gray)
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Spacer(Modifier.width(LeftW))
            listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, d ->
                val day = i + 1
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(if (day == today) "今" else d.serialized(), fontSize = 10.sp, color = if (day == today) Color(0xFF3B82F6) else Color.Gray)
                    Text("${dayNumber(week, day)}", fontSize = 10.sp, color = if (day == today) Color(0xFF3B82F6) else Color.Gray)
                }
            }
        }

        if (courses.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有课表\n去「我的」→「登录并同步课表」", textAlign = TextAlign.Center, color = Color.Gray)
            }
        } else {
            val visible = courses.filter { it.active(week) }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    val colW: Dp = (maxWidth - LeftW) / 7f
                    val totalH: Dp = RowH * Rows
                    Box(Modifier.fillMaxWidth().height(totalH)) {
                        for (r in 0 until Rows) {
                            Text(
                                "${r + 1}",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .offset(y = RowH * r.toFloat())
                                    .width(LeftW)
                            )
                        }
                        visible.forEach { c ->
                            val s = c.start.coerceIn(1, Rows)
                            val e = c.end.coerceIn(s, Rows)
                            if (c.day !in 1..7) return@forEach
                            Box(
                                Modifier
                                    .offset(
                                        x = LeftW + colW * (c.day - 1).toFloat() + 1.dp,
                                        y = RowH * (s - 1).toFloat() + 1.dp
                                    )
                                    .width(colW - 3.dp)
                                    .height(RowH * (e - s + 1).toFloat() - 3.dp)
                                    .background(Color(0x33000000 or courseColor(c.name)), RoundedCornerShape(6.dp))
                                    .padding(3.dp)
                            ) {
                                Column {
                                    Text(
                                        c.name,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2
                                    )
                                    if (c.room.isNotEmpty()) {
                                        Text(c.room, fontSize = 8.sp, color = Color.Gray, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun String.serialized(): String = this


private val TILE_COLORS = longArrayOf(0x3B82F6, 0x10B981, 0xF59E0B, 0xEF4444, 0x8B5CF6, 0x14B8A6, 0xEC4899)

private fun courseColor(name: String): Int = TILE_COLORS[Math.abs(name.hashCode()) % TILE_COLORS.size].toInt()
