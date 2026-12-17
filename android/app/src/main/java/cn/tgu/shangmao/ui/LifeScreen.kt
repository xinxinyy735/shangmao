package cn.tgu.shangmao.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.DormRecord

@Composable
fun LifeScreen(ctx: Context, onOpen: (String) -> Unit, dorm: List<DormRecord>, onFetchDorm: () -> Unit) {
    var recordOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .background(TguBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        PageHeader("生活", "江苏商贸职业学院 · 第 ${cn.tgu.shangmao.data.CourseStore(ctx).week()} 周")

        // 宿舍卫生
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(TguCard2, RoundedCornerShape(12.dp)).padding(8.dp)) {
                    Text("🧹", fontSize = 18.sp)
                }
                Spacer(Modifier.width(10.dp))
                Text("宿舍卫生", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TguInk)
                if (dorm.isNotEmpty()) {
                    Text("  ${dorm.first().score?.toInt() ?: "-"} 分", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TguInk)
                }
            }
            if (dorm.isNotEmpty()) {
                val d = dorm.first()
                Text("最新一条：${d.room} · ${d.score?.toInt() ?: "-"} 分 · ${d.date}", fontSize = 12.5.sp, color = TguSub, modifier = Modifier.padding(top = 6.dp))
            } else {
                Text("还没有数据", fontSize = 12.5.sp, color = TguSub, modifier = Modifier.padding(top = 6.dp))
            }
            Row(Modifier.padding(top = 10.dp)) {
                Button(
                    onClick = onFetchDorm,
                    colors = ButtonDefaults.buttonColors(containerColor = TguInk, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("获取最新数据", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { recordOpen = !recordOpen },
                    colors = ButtonDefaults.buttonColors(containerColor = TguBlueSoft, contentColor = TguBlue),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("看明细", fontWeight = FontWeight.Bold) }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 宿舍报修
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(TguCard2, RoundedCornerShape(12.dp)).padding(8.dp)) { Text("🔧", fontSize = 18.sp) }
                Spacer(Modifier.width(10.dp))
                Text("宿舍报修", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TguInk)
            }
            Button(
                onClick = { onOpen("https://portal.casb.jsbc.edu.cn:5443/") },
                colors = ButtonDefaults.buttonColors(containerColor = TguInk, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) { Text("打开宿舍报修", fontWeight = FontWeight.Bold) }
        }

        Spacer(Modifier.height(16.dp))
        Text("卫生记录", color = TguSub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (dorm.isEmpty()) {
            Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
                Text("暂无记录", color = TguSub, fontSize = 13.sp)
            }
        } else {
            val show = if (recordOpen) dorm else dorm.take(1)
            show.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().tguCard().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(d.room, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TguInk)
                        Text("${d.level} · ${d.date}", color = TguSub, fontSize = 12.sp)
                    }
                    Text("${d.score?.toInt() ?: "-"} 分", color = TguSub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
            }
            if (dorm.size > 1) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(TguBlueSoft, RoundedCornerShape(14.dp))
                        .clickable { recordOpen = !recordOpen }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (recordOpen) "收起" else "展开全部 ${dorm.size} 条",
                        color = TguBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        // 校园生活
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(TguCard2, RoundedCornerShape(12.dp)).padding(8.dp)) { Text("🏫", fontSize = 18.sp) }
                Spacer(Modifier.width(10.dp))
                Text("校园生活", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TguInk)
            }
            TguRow(icon = "💳", title = "一卡通", sub = "余额与消费（门户直达）") {
                onOpen("http://onecard.jsbc.edu.cn:28992/berserker-auth/cas/login/wisedu")
            }
            TguRow(icon = "📚", title = "图书馆", sub = "借阅与续借（门户直达）") {
                onOpen("https://ehall.jsbc.edu.cn/qljfwapp/sys/lwPsTsgApp/*default/index.do#/wgh")
            }
            TguRow(icon = "🧺", title = "洗衣（胖乖）", sub = "扫码洗衣下一版接入")
        }

        Spacer(Modifier.height(14.dp))

        // 快递
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Text("快递", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TguInk)
            Row(Modifier.padding(top = 10.dp)) {
                ShipButton("菜鸟") { openApp(ctx, "cainiao://", "https://m.cainiao.com") }
                Spacer(Modifier.width(8.dp))
                ShipButton("淘宝") { openApp(ctx, "taobao://", "https://m.taobao.com") }
                Spacer(Modifier.width(8.dp))
                ShipButton("拼多多") { openApp(ctx, "pinduoduo://", "https://mobile.yangkeduo.com") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ShipButton(title: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(TguBlueSoft, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(title, color = TguBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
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
