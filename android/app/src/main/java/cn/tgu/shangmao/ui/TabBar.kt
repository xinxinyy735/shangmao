package cn.tgu.shangmao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 仿 H5 悬浮圆角底栏 */
@Composable
fun TguTabBar(tab: Int, onTab: (Int) -> Unit) {
    val items = listOf("课" to "课程", "日" to "日程", "学" to "学习", "生" to "生活", "我" to "我的")
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp), clip = false)
                .background(Color(0xFFFFFFFF).copy(alpha = maxOf(0.72f, TguGlass)), RoundedCornerShape(26.dp))
                .padding(vertical = 6.dp)
        ) {
            items.forEachIndexed { i, (ic, lb) ->
                val on = i == tab
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onTab(i) }
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (on) {
                        Box(
                            Modifier
                                .background(TguBlueSoft, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 2.dp)
                        ) {
                            Text(ic, fontSize = 15.sp, color = TguBlue, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(ic, fontSize = 15.sp, color = TguSub, modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
                    }
                    Text(lb, fontSize = 10.5.sp, color = if (on) TguBlue else TguSub)
                }
            }
        }
    }
}
