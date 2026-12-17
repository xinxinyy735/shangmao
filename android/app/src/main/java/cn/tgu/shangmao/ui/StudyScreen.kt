package cn.tgu.shangmao.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StudyScreen(onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("学习通", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Button(
            onClick = { onOpen("https://v8.chaoxing.com/") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("打开学习通") }
        Text(
            "登录后可在网页里查看课程、作业与考试",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(top = 6.dp)
        )

        Text(
            "原生版课程列表与自动刷课下一版接入",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(top = 24.dp)
        )
    }
}
