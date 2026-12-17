package cn.tgu.shangmao.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tgu.shangmao.data.CxClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

private data class CxNotice(val title: String, val time: String, val sender: String)

@Composable
fun StudyScreen(ctx: Context, onOpen: (String) -> Unit) {
    var user by remember { mutableStateOf(CxClient.user(ctx)) }
    var pass by remember { mutableStateOf(CxClient.pass(ctx)) }
    var status by remember { mutableStateOf("") }
    var courses by remember { mutableStateOf(readCourses(ctx)) }
    var notices by remember { mutableStateOf(emptyList<CxNotice>()) }
    var busy by remember { mutableStateOf(false) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val pool = remember { Executors.newSingleThreadExecutor() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        PageHeader("学习", "学习通 · 课程与通知")
        Text("学习通", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        TextButton(onClick = { onOpen("https://v8.chaoxing.com/") }) { Text("打开学习通网页") }

        OutlinedTextField(
            value = user, onValueChange = { user = it },
            label = { Text("手机号 / 账号") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        OutlinedTextField(
            value = pass, onValueChange = { pass = it },
            label = { Text("密码") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Row(Modifier.padding(top = 8.dp)) {
            Button(enabled = !busy, onClick = {
                busy = true
                status = "登录中…"
                pool.execute {
                    val r = CxClient.login(ctx, user.trim(), pass)
                    val ok = r.optBoolean("ok", false)
                    if (ok) {
                        CxClient.courses(ctx)
                        val list = readCourses(ctx)
                        handler.post {
                            courses = list
                            status = "登录成功" + (if (list.isNotEmpty()) " · 课程 ${list.size} 门" else "")
                        }
                    } else {
                        handler.post { status = r.optString("msg", "登录失败") }
                    }
                    handler.post { busy = false }
                }
            }) { Text("登录") }
            Spacer(Modifier.width(8.dp))
            TextButton(enabled = !busy, onClick = {
                busy = true
                pool.execute {
                    val c = CxClient.courses(ctx)
                    val n = try { CxClient.notices(ctx) } catch (t: Throwable) { JSONArray() }
                    handler.post {
                        courses = readCourses(ctx)
                        notices = parseNotices(n)
                        status = "已刷新：课程 ${courses.size} 门 · 通知 ${notices.size} 条"
                        busy = false
                    }
                }
            }) { Text("刷新课程 / 通知") }
        }
        if (status.isNotEmpty()) {
            Text(status, fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
        }

        if (courses.isNotEmpty()) {
            Text("我的课程", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 16.dp))
            courses.forEachIndexed { i, c ->
                Text("${i + 1}. ${c.optString("name")}  ${c.optString("teacher")}", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        if (notices.isNotEmpty()) {
            Text("通知", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 16.dp))
            notices.forEach { n ->
                Column(Modifier.padding(top = 6.dp)) {
                    Text(n.title, fontSize = 13.sp)
                    Text("${n.sender} · ${n.time}", fontSize = 11.sp, color = Color.Gray)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun readCourses(ctx: Context): List<JSONObject> {
    val out = ArrayList<JSONObject>()
    try {
        val s = ctx.getSharedPreferences("tgu_cx", Context.MODE_PRIVATE).getString("courses", "") ?: return out
        val arr = JSONArray(s)
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
    } catch (_: Throwable) {
    }
    return out
}

private fun parseNotices(arr: JSONArray): List<CxNotice> {
    val out = ArrayList<CxNotice>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out.add(CxNotice(o.optString("title"), o.optString("time"), o.optString("sender")))
    }
    return out
}
