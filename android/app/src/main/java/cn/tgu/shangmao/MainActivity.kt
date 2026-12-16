package cn.tgu.shangmao

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.tgu.shangmao.data.CourseStore
import cn.tgu.shangmao.data.ScheduleParser
import cn.tgu.shangmao.ui.AgendaScreen
import cn.tgu.shangmao.ui.MeScreen
import cn.tgu.shangmao.ui.ScheduleScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { CourseStore(ctx) }
    var courses by remember { mutableStateOf(store.load()) }
    var week by remember { mutableStateOf(store.week()) }
    var tab by remember { mutableStateOf(0) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val json = res.data?.getStringExtra("json") ?: ""
            val list = ScheduleParser.parseCourses(json)
            if (list.isNotEmpty()) {
                courses = list
                store.save(list)
            }
        }
    }

    MaterialTheme {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("课") }, label = { Text("课程") })
                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("日") }, label = { Text("日程") })
                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("我") }, label = { Text("我的") })
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (tab) {
                    0 -> ScheduleScreen(courses, week) { w ->
                        week = w
                        store.saveWeek(w)
                    }
                    1 -> AgendaScreen(courses, week)
                    else -> MeScreen(
                        ctx = ctx,
                        week = week,
                        onWeek = { w ->
                            week = w
                            store.saveWeek(w)
                        },
                        onSync = {
                            launcher.launch(Intent(ctx, LoginActivity::class.java))
                        }
                    )
                }
            }
        }
    }
}
