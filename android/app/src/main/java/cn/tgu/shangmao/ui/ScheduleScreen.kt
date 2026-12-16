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

private val RowH: Dp = 54.dp
private val LeftW: Dp = 22.dp
private const val Rows = 12

@Composable
fun ScheduleScreen(courses: List<Course>, week: Int, onWeek: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { onWeek(week - 1) }) { Text("◀") }
            Text("第 $week 周", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            TextButton(onClick = { onWeek(week + 1) }) { Text("▶") }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Spacer(Modifier.width(LeftW))
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { d ->
                Text(
                    "周$d",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (courses.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "还没有课表\n去「我的」→「登录并同步课表」",
                    textAlign = TextAlign.Center,
                    color = Color.Gray
                )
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
                                    .background(Color(0x223B82F6), RoundedCornerShape(6.dp))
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
                                        Text(
                                            c.room,
                                            fontSize = 8.sp,
                                            color = Color.Gray,
                                            maxLines = 1
                                        )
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
