package cn.tgu.shangmao.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.CourseStore

/** 「设置」页：对齐 H5「我的」里的全部设置项 */
@Composable
fun SettingsScreen(ctx: Context, onBack: () -> Unit, onShowWelcome: () -> Unit, week: Int) {
    val prefs = remember { ctx.getSharedPreferences("tgu_v2", 0) }
    var nick by remember { mutableStateOf(prefs.getString("nick", "") ?: "") }
    var glass by remember { mutableStateOf(prefs.getInt("glass", 50).toFloat()) }
    var moduleCourse by remember { mutableStateOf(prefs.getBoolean("mod_course", true)) }
    var moduleGpa by remember { mutableStateOf(prefs.getBoolean("mod_gpa", true)) }
    var moduleExam by remember { mutableStateOf(prefs.getBoolean("mod_exam", true)) }
    var termLabel by remember { mutableStateOf(prefs.getString("term_label", "2026-2027 学年 第 1 学期") ?: "") }
    var termStart by remember { mutableStateOf(prefs.getString("term_start", "2026-09-07") ?: "") }
    var termWeeks by remember { mutableStateOf(prefs.getString("term_weeks", "18") ?: "") }
    var dialog by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(TguBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 返回", color = TguBlue) }
            Text("设置", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = TguInk)
        }

        // 学期设置
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            TguRow(icon = "🗓", title = "学期设置", sub = "$termLabel · 第 $week 周") {
                dialog = "term"
            }
            TguRow(icon = "✏️", title = "改名字", sub = if (nick.isNotEmpty()) "当前：$nick" else "还没设置") {
                draft = nick
                dialog = "rename"
            }
            TguRow(icon = "👋", title = "欢迎页", sub = "再看一次「欢迎同学」") { onShowWelcome() }
        }

        Spacer(Modifier.height(14.dp))

        // 权限 / 提醒
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            TguRow(icon = "🔔", title = "提醒设置", sub = "系统通知") {
                val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                ctx.startActivity(i)
            }
            TguRow(icon = "🔋", title = "后台运行权限", sub = "允许后台保持数据同步") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            }
            TguRow(icon = "📁", title = "存储权限", sub = "课表导出 / 导入") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            }
        }

        Spacer(Modifier.height(14.dp))

        // 玻璃液态效果
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🫧", fontSize = 16.sp)
                Spacer(Modifier.padding(start = 6.dp))
                Text("玻璃液态效果", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = TguInk)
                Spacer(Modifier.weight(1f))
                Text("${glass.toInt()}", color = TguSub, fontSize = 13.sp)
            }
            Text("0 全透明 · 50 默认 · 100 纯白", color = TguSub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
            Slider(
                value = glass,
                onValueChange = { glass = it },
                onValueChangeFinished = { prefs.edit().putInt("glass", glass.toInt()).apply() },
                valueRange = 0f..100f
            )
        }

        Spacer(Modifier.height(14.dp))

        // 学业统计
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            TguRow(icon = "📊", title = "学业统计", sub = "学期进度 · 周课时 · 考试周") { dialog = "stats" }
            TguRow(icon = "🎓", title = "成绩与绩点", sub = "手动录入或从教务导入") { dialog = "grades" }
        }

        Spacer(Modifier.height(14.dp))

        // 模块
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            Text("🧩  模块", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = TguInk)
            ModuleToggle("课表", moduleCourse) { moduleCourse = it; prefs.edit().putBoolean("mod_course", it).apply() }
            ModuleToggle("绩点", moduleGpa) { moduleGpa = it; prefs.edit().putBoolean("mod_gpa", it).apply() }
            ModuleToggle("考试倒计时", moduleExam) { moduleExam = it; prefs.edit().putBoolean("mod_exam", it).apply() }
        }

        Spacer(Modifier.height(14.dp))

        // 关于
        Column(Modifier.fillMaxWidth().tguCard().padding(14.dp)) {
            TguRow(icon = "ℹ️", title = "关于商贸助手", sub = "v2.11.0") {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xinxinyy735/shangmao")))
            }
            TguRow(icon = "🐞", title = "向开发者报告问题", sub = "去 GitHub 提 Issue") {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xinxinyy735/shangmao/issues")))
            }
        }

        Text(
            "商贸助手 v2.11.0\n数据只存这台设备",
            color = TguSub, fontSize = 11.5.sp,
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp).fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }

    if (dialog == "rename") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            confirmButton = {
                TextButton(onClick = {
                    val v = draft.trim().ifEmpty { "同学" }
                    prefs.edit().putString("nick", v).apply()
                    nick = v
                    dialog = ""
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
            title = { Text("改名字") },
            text = { OutlinedTextField(draft, { draft = it }, singleLine = true, label = { Text("名字") }) }
        )
    } else if (dialog == "term") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit()
                        .putString("term_label", termLabel.trim())
                        .putString("term_start", termStart.trim())
                        .putString("term_weeks", termWeeks.trim())
                        .apply()
                    dialog = ""
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
            title = { Text("学期设置") },
            text = {
                Column {
                    OutlinedTextField(termLabel, { termLabel = it }, singleLine = true, label = { Text("学期名") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(termStart, { termStart = it }, singleLine = true, label = { Text("开学日期（yyyy-MM-dd）") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(termWeeks, { termWeeks = it }, singleLine = true, label = { Text("总周数") }, modifier = Modifier.fillMaxWidth())
                    Text("当前第 $week 周 · 13 节（冬季作息）", color = TguSub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        )
    } else if (dialog == "stats") {
        val progress = (week / 18f * 100).toInt().coerceIn(0, 100)
        AlertDialog(
            onDismissRequest = { dialog = "" },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text("好") } },
            title = { Text("学业统计") },
            text = {
                Text("学期进度：$progress%（第 $week / 18 周）\n周课时：${CourseStore(ctx).load().size} 门课已保存\n考试周：第 18 周")
            }
        )
    } else if (dialog == "grades") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text("好") } },
            title = { Text("成绩与绩点") },
            text = { Text("当前还没有成绩数据。\n可手动录入或从教务导入（下一批接入）。") }
        )
    }
}

@Composable
private fun ModuleToggle(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!on) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = TguInk, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(
            if (on) "已开启" else "已关闭",
            color = if (on) TguBlue else TguSub, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold
        )
    }
}
