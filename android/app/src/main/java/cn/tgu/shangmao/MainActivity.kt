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
import cn.tgu.shangmao.ui.LifeScreen
import cn.tgu.shangmao.ui.MeScreen
import cn.tgu.shangmao.ui.ScheduleScreen
import cn.tgu.shangmao.ui.StudyScreen
import cn.tgu.shangmao.ui.TguTabBar
import cn.tgu.shangmao.ui.TguBg
import cn.tgu.shangmao.ui.TguBlue
import cn.tgu.shangmao.ui.TguCard
import cn.tgu.shangmao.ui.TguPurple
import cn.tgu.shangmao.ui.TguGlass
import cn.tgu.shangmao.ui.WelcomeScreen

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
    var dorm by remember { mutableStateOf(ScheduleParser.loadDorm(ctx)) }
    var week by remember { mutableStateOf(store.week()) }
    var tab by remember { mutableStateOf(0) }
    val prefs = remember { ctx.getSharedPreferences("tgu_v2", 0) }
    var welcomeDone by remember { mutableStateOf(prefs.getBoolean("welcome_done", false)) }
    var nick by remember { mutableStateOf(prefs.getString("nick", "") ?: "") }
    TguGlass = 0.55f + 0.45f * (prefs.getInt("glass", 50) / 100f)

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

    val dormLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            dorm = ScheduleParser.loadDorm(ctx)
        }
    }

    val openWeb: (String) -> Unit = { url ->
        launcher.launch(Intent(ctx, WebActivity::class.java).putExtra("url", url))
    }

    if (!welcomeDone) {
        WelcomeScreen { n ->
            val real = n.ifEmpty { "同学" }
            prefs.edit().putString("nick", real).putBoolean("welcome_done", true).apply()
            nick = real
            welcomeDone = true
        }
        return
    }

    MaterialTheme(colorScheme = androidx.compose.material3.lightColorScheme(primary = TguBlue, secondary = TguPurple, background = TguBg, surface = TguCard)) {
        Scaffold(
            containerColor = TguBg,
            bottomBar = { TguTabBar(tab) { tab = it } }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (tab) {
                    0 -> ScheduleScreen(courses, week) { w ->
                        week = w
                        store.saveWeek(w)
                    }
                    1 -> AgendaScreen(courses, week)
                    2 -> StudyScreen(ctx, openWeb)
                    3 -> LifeScreen(ctx, openWeb, dorm) {
                        dormLauncher.launch(Intent(ctx, LoginActivity::class.java).putExtra("mode", "dorm"))
                    }
                    else -> MeScreen(
                        ctx = ctx,
                        week = week,
                        onWeek = { w ->
                            week = w
                            store.saveWeek(w)
                        },
                        onSync = { launcher.launch(Intent(ctx, LoginActivity::class.java)) },
                        onClear = { courses = emptyList() },
                        onImported = { courses = store.load() },
                        onShowWelcome = { welcomeDone = false }
                    )
                }
            }
        }
    }
}
