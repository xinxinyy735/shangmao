package cn.tgu.shangmao.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.DormRecord

@Composable
fun LifeScreen(ctx: Context, onOpen: (String) -> Unit, dorm: List<DormRecord>, onFetchDorm: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PageHeader("生活", "宿舍 · 洗衣 · 校园 · 快递")
        Text("宿舍卫生", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (dorm.isNotEmpty()) {
            val latest = dorm.first()
            Text(
                "最新：${latest.room} · ${latest.score?.toInt() ?: "-"} 分 · ${latest.level} · ${latest.date}",
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text("共 ${dorm.size} 条记录", fontSize = 12.sp, color = Color.Gray)
        } else {
            Text("还没有数据，点下面按钮获取", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
        }
        Button(onClick = onFetchDorm, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("获取最新数据")
        }

        Text("洗衣（胖乖）", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp))
        Text("扫码洗衣下一版接入", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))

        Text("校园生活", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp))
        Button(
            onClick = { onOpen("http://onecard.jsbc.edu.cn:28992/berserker-auth/cas/login/wisedu") },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("一卡通") }
        Button(
            onClick = { onOpen("https://ehall.jsbc.edu.cn/qljfwapp/sys/lwPsTsgApp/*default/index.do#/wgh") },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) { Text("图书馆") }

        Text("快递", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 20.dp))
        Row(Modifier.padding(top = 8.dp)) {
            Button(onClick = { openApp(ctx, "cainiao://", "https://m.cainiao.com") }) { Text("菜鸟") }
            Button(onClick = { openApp(ctx, "taobao://", "https://m.taobao.com") }, modifier = Modifier.padding(start = 8.dp)) { Text("淘宝") }
            Button(onClick = { openApp(ctx, "pinduoduo://", "https://mobile.yangkeduo.com") }, modifier = Modifier.padding(start = 8.dp)) { Text("拼多多") }
        }
    }
}

private fun openApp(ctx: Context, scheme: String, fallback: String) {
    try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(scheme))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (t: Throwable) {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(fallback))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (_: Throwable) {
        }
    }
}
