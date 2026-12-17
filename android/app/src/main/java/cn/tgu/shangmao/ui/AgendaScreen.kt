package cn.tgu.shangmao.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.Course
import cn.tgu.shangmao.data.SchoolPeriods
import java.util.Calendar
import java.util.TimeZone

private fun todayInfo(): Triple<Int, Int, Int> {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
    val w = cal.get(Calendar.DAY_OF_WEEK)
    val day = if (w == 1) 7 else w - 1
    return Triple(day, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}

@Composable
fun AgendaScreen(courses: List<Course>, week: Int) {
    val (today, month, dayOfMonth) = todayInfo()
    val weekCN = listOf("一", "二", "三", "四", "五", "六", "日")[today - 1]
    val todayList = courses.filter { it.day == today && it.active(week) }.sortedBy { it.start }
    val weekList = courses.filter { it.active(week) }.sortedWith(compareBy({ it.day }, { it.start }))

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Text("周$weekCN · ${month}月${dayOfMonth}日 · 第 $week 周", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (todayList.isEmpty()) {
            Text("今天没有课", color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
        todayList.forEach { c ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(c.name, fontWeight = FontWeight.SemiBold)
                Text(
                    "${SchoolPeriods.timeRange(c)} · 第 ${c.start}-${c.end} 节 · ${c.room}",
                    fontSize = 12.sp, color = Color.Gray
                )
                if (c.teacher.isNotEmpty()) Text(c.teacher, fontSize = 12.sp, color = Color.Gray)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("本周全部", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        weekList.forEach { c ->
            Text(
                "周${c.day} 第${c.start}-${c.end}节  ${c.name}  ${c.room}",
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 3.dp)
            )
        }
    }
}
