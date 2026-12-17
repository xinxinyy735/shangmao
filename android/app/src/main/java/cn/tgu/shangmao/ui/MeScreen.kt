package cn.tgu.shangmao.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.CourseStore

@Composable
fun MeScreen(ctx: Context, week: Int, onWeek: (Int) -> Unit, onSync: () -> Unit, onClear: () -> Unit, onImported: () -> Unit, onShowWelcome: () -> Unit = {}) {
    val store = remember { CourseStore(ctx) }
    var user by remember { mutableStateOf(store.user()) }
    var pass by remember { mutableStateOf(store.pass()) }
    var tip by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    if (showSettings) {
        SettingsScreen(ctx = ctx, onBack = { showSettings = false }, onShowWelcome = onShowWelcome, week = week)
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PageHeader("我的", "江苏商贸职业学院")
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showSettings = true }) { Text("设置") }
        }
        Text("教务账号", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text("学号 / 工号") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("密码") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Button(
            onClick = {
                store.saveCred(user.trim(), pass)
                onSync()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("登录并同步课表") }

        Spacer(Modifier.height(20.dp))
        Text("课表", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text("当前第 $week 周")
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { onWeek(week - 1) }) { Text("-") }
            TextButton(onClick = { onWeek(week + 1) }) { Text("+") }
        }
        TextButton(onClick = {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("课表", store.exportJson()))
            tip = "已复制到剪贴板"
        }) { Text("导出课表（复制到剪贴板）") }
        if (tip.isNotEmpty()) Text(tip, fontSize = 12.sp)

        TextButton(onClick = {
            store.clear()
            onClear()
        }) { Text("清空课表") }
        TextButton(onClick = {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
            val ok = cn.tgu.shangmao.data.ScheduleParser.importCourses(store, text)
            tip = if (ok) "已导入课表" else "剪贴板里没有可用的课表 JSON"
            if (ok) onImported()
        }) { Text("导入课表（从剪贴板）") }
        TextButton(onClick = {
            val i = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            ctx.startActivity(i)
        }) { Text("提醒设置（系统通知）") }

        Spacer(Modifier.height(20.dp))
        Text("关于", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("学期：2026-2027 学年 第 1 学期", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text("开学：2026-09-07 · 共 18 周", fontSize = 13.sp)
        Text("版本 2.10.0", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        TextButton(onClick = {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xinxinyy735/shangmao")))
        }) { Text("开源地址：github.com/xinxinyy735/shangmao") }
    }
}
