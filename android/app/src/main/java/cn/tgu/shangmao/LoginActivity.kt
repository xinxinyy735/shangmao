package cn.tgu.shangmao

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import cn.tgu.shangmao.data.CourseStore
import cn.tgu.shangmao.data.ScheduleParser
import org.json.JSONTokener

/**
 * 登录 + 取数：
 *   mode=timetable（默认）→ 教务课表
 *   mode=dorm → 宿舍卫生（webvpn 前缀从请求里抓，直跳 sswsapp）
 */
class LoginActivity : Activity() {
    private var web: WebView? = null
    private var tries = 0
    private var jumped = false
    private var done = false
    private var mode = "timetable"
    private var webvpnBase = ""

    private val portal = "https://portal.casb.jsbc.edu.cn:5443/"
    private val timetable = "https://jwglqz.jsbc.edu.cn/jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do"
    private val dormPath = "xsfw/sys/sswsapp/*default/index.do#/dorm_health_student"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra("mode") ?: "timetable"
        val w = WebView(this)
        web = w
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.useWideViewPort = true
        w.settings.loadWithOverviewMode = true
        w.settings.textZoom = 100
        w.settings.setSupportZoom(false)
        w.settings.builtInZoomControls = false
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)

        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                try {
                    val u = request.url?.toString() ?: ""
                    if (webvpnBase.isEmpty() && u.contains("/http/webvpn")) {
                        val a = u.indexOf("/http/webvpn")
                        val b = u.indexOf("/", a + 6)
                        if (b > 0) webvpnBase = u.substring(0, b + 1)
                    }
                } catch (_: Throwable) {
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (done) return
                tries++
                if (tries > 30) {
                    finish()
                    return
                }
                view.evaluateJavascript("(function(){var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}if(m){m.setAttribute('content','width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no');}})()", null)

                // 登录页自动填表
                val store = CourseStore(this@LoginActivity)
                val u = store.user()
                val p = store.pass()
                if (u.isNotEmpty() && p.isNotEmpty() &&
                    (url.contains("authserver/login") || url.contains("login") || url.contains("/cas/"))
                ) {
                    val js = "(function(u,p){try{" +
                        "var f=document.querySelector('#username')||document.querySelector('input[name=username]')||document.querySelector('input[type=text]');" +
                        "var pw=document.querySelector('#password')||document.querySelector('input[type=password]');" +
                        "if(!f||!pw)return false;" +
                        "f.value=u;pw.value=p;" +
                        "['input','change'].forEach(function(t){f.dispatchEvent(new Event(t,{bubbles:true}));pw.dispatchEvent(new Event(t,{bubbles:true}));});" +
                        "var b=document.querySelector('#login_submit,.login-btn,input[type=submit],button[type=submit],.btn-submit');" +
                        "if(b){b.click();return true;}" +
                        "if(pw.form){pw.form.submit();return true;}" +
                        "return false;}catch(e){return false;}})(\"" +
                        u.replace("\"", "") + "\",\"" + p.replace("\"", "") + "\")"
                    view.evaluateJavascript(js, null)
                }

                if (mode == "dorm") {
                    if (!jumped && webvpnBase.isNotEmpty() && tries >= 2) {
                        jumped = true
                        view.loadUrl(webvpnBase + dormPath)
                        return
                    }
                    if (url.contains("dorm_health_student") || url.contains("sswsapp")) grab(view)
                    return
                }

                if (url.contains("xskb_list.do") || url.contains("xskb")) {
                    grab(view)
                    return
                }
                if (!jumped && (url.contains("portal.casb") || url.contains("ehall")) && tries >= 3) {
                    jumped = true
                    view.loadUrl(timetable)
                }
            }
        }
        setContentView(w, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        w.loadUrl(portal)
    }

    private fun grab(w: WebView) {
        if (done) return
        try {
            val js = assets.open("extract.js").bufferedReader().use { it.readText() }
            w.evaluateJavascript(js) { v ->
                if (done) return@evaluateJavascript
                val json = decodeJsString(v)
                val ok = if (mode == "dorm") {
                    ScheduleParser.dormCount(json) > 0
                } else {
                    ScheduleParser.parseCourses(json).isNotEmpty()
                }
                if (ok) {
                    done = true
                    if (mode == "dorm") ScheduleParser.saveDorm(this, json)
                    else CourseStore(this).save(ScheduleParser.parseCourses(json))
                    val i = Intent()
                    i.putExtra("json", json)
                    setResult(Activity.RESULT_OK, i)
                    finish()
                } else if (tries < 40) {
                    tries++
                    w.postDelayed({ grab(w) }, 2500)
                } else {
                    finish()
                }
            }
        } catch (t: Throwable) {
            finish()
        }
    }

    private fun decodeJsString(v: String?): String {
        if (v == null) return ""
        try {
            val tok = JSONTokener(v).nextValue()
            if (tok is String) return tok
        } catch (_: Throwable) {
        }
        return v
    }
}
