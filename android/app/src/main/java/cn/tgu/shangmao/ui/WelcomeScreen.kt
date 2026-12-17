package cn.tgu.shangmao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 首次进入的欢迎页（对应旧原生 WelcomeActivity / H5 欢迎页） */
@Composable
fun WelcomeScreen(onDone: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .background(TguBg)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("👋", fontSize = 44.sp)
        Text(
            "欢迎使用商贸助手",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TguInk,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            "先给自己起个名字，首页会用它跟你打招呼",
            fontSize = 15.sp,
            color = TguSub,
            modifier = Modifier.padding(top = 6.dp)
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text("欢迎同学，写下你的名字") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
        )
        Button(
            onClick = { onDone(name.trim()) },
            colors = ButtonDefaults.buttonColors(containerColor = TguBlue, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            Text("开始使用", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
