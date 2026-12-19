package cn.tgu.schedule.Yxin;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

/**
 * 一个 Activity + 一个 WebView，界面就是 assets/www/index.html（离线 H5）。
 * 只有「登录教务」这一条路会联网，且走 WebLoginActivity，不在这个 WebView 里输入密码。
 */
public class MainActivity extends Activity {
    /* ---- 全部自动刷队列（MainActivity 级） ---- */
    static final java.util.ArrayList<String[]> AUTO_QUEUE = new java.util.ArrayList<String[]>();
    static int AUTO_INDEX = 0;
    static float AUTO_RATE = 1.5f;
    static boolean AUTO_PENDING = false;

    private static final String HOME = "file:///android_asset/www/index.html";
    private static final String PREF = "tgu";
    private static final int REQ_JW = 1001;
    private static final int REQ_QR = 1002;

    static MainActivity INSTANCE;
    private WebView web;
    private String launchMode = "student";
    private String prefill = "";

    @SuppressLint("SetJavaScriptEnabled")
    private void pullWidgetFromH5() {
        try {
            web.evaluateJavascript("(typeof window.__tguWidget==='function')?window.__tguWidget():''",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            try {
                                if (v == null) return;
                                String json = v;
                                if (json.startsWith("\"") && json.endsWith("\"") && json.length() > 2) {
                                    json = json.substring(1, json.length() - 1).replace("\\\"", "\"");
                                }
                                if (json.length() < 10 || "null".equals(json)) {
                                    RunLog.w("widget pull: empty " + json);
                                    return;
                                }
                                RunLog.i("widget pull ok len=" + json.length());
                                WidgetCore.push(MainActivity.this, json);
                            } catch (Throwable t) { RunLog.w("widget pull fail: " + t); }
                        }
                    });
        } catch (Throwable t) { RunLog.w("widget pull outer fail: " + t); }
    }

    protected void onCreate(Bundle savedInstanceState) {
        INSTANCE = this;
        super.onCreate(savedInstanceState);
        installImmersiveBars();

        WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F4F4F7"));
        web.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setUseWideViewPort(false);
        s.setLoadWithOverviewMode(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        // 本地 H5 必须是「不用缓存」，否则改完还显示旧页面
        s.setCacheMode(android.webkit.WebSettings.LOAD_NO_CACHE);
        web.clearCache(true);

        web.setWebViewClient(new WebViewClient() {
            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openOutside(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // 页面每次加载完都补一次昵称：早于脚本就绪的那次会白跑
                String nick = getSharedPreferences("tgu", MODE_PRIVATE)
                        .getString(WelcomeActivity.PREF_NICK, "");
                applyVersion();
                applyLogo();
                if (!nick.isEmpty()) applyNick(nick);
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "TguNative");

        // 闪退兜底：把未捕获异常写到文件里，下次能拿到真实栈
        final Thread.UncaughtExceptionHandler defHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    // 崩溃日志和运行日志放同一个文件夹（/Yxin助手/日志存放/crash-YYYYMMDD.log）
                    java.io.File dir = Storage.logDir(MainActivity.this);
                    java.io.File f = new java.io.File(dir,
                            "crash-" + new java.text.SimpleDateFormat("yyyyMMdd",
                                    java.util.Locale.CHINA).format(new java.util.Date()) + ".log");
                    java.io.PrintWriter w = new java.io.PrintWriter(new java.io.FileWriter(f, true));
                    w.println("==== " + new java.util.Date().toString() + " thread=" + t.getName());
                    e.printStackTrace(w);
                    w.close();
                    android.util.Log.e("tgu", "crash saved: " + f.getAbsolutePath(), e);
                } catch (Throwable ignored) { }
                if (defHandler != null) defHandler.uncaughtException(t, e);
            }
        });

        setContentView(web);
        // 调试入口：adb 带 --ez runApiStudy true 启动就直接按课程列表跑接口刷课
        if (getIntent() != null && getIntent().getBooleanExtra("runApiStudy", false)) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(4000);
                        org.json.JSONArray arr = Cx.courses(MainActivity.this);
                        RunLog.i("debug apiStudy courses=" + arr.length());
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String cid = o.optString("courseId", "");
                            String clz = o.optString("clazzid", "");
                            if (cid.isEmpty() || clz.isEmpty()) continue;
                            try {
                                org.json.JSONObject r = CxStudy.runCourse(MainActivity.this, cid, clz, 1.5f);
                                RunLog.i("debug apiStudy done " + o.optString("name") + " -> " + r);
                            } catch (Throwable t) {
                                RunLog.w("debug apiStudy fail " + cid + ": " + t);
                            }
                            Thread.sleep(1500);
                        }
                    } catch (Throwable t) {
                        RunLog.w("debug apiStudy outer fail: " + t);
                    }
                }
            }).start();
        }

        // 小组件数据：页面就绪后问 H5 要一次（比在 render 里回调更可靠）
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() { pullWidgetFromH5(); }
        }, 4000);
        web.loadUrl(HOME);
        askNotificationPermission();
        askBatteryExempt();
        // 第一次启动顺手要存储权限（日志/报告要写到 /storage/emulated/0/Yxin助手/）
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!Storage.granted(MainActivity.this)) Storage.request(MainActivity.this);
            }
        }, 2500);

        // 没走过欢迎页（或还没起名字）：先让用户起个名字
        boolean welcomeDone = getSharedPreferences("tgu", MODE_PRIVATE)
                .getBoolean(WelcomeActivity.PREF_DONE, false);
        boolean hasNick = !getSharedPreferences("tgu", MODE_PRIVATE)
                .getString(WelcomeActivity.PREF_NICK, "").isEmpty();
        if (!welcomeDone || !hasNick) {
            startActivityForResult(new Intent(this, WelcomeActivity.class), REQ_NICK);
        } else {
            applyNick(getSharedPreferences("tgu", MODE_PRIVATE)
                    .getString(WelcomeActivity.PREF_NICK, ""));
        }

        // 有昵称了：首页打个招呼，再按需让用户录账号密码
        if (!getSharedPreferences("tgu", MODE_PRIVATE)
                .getString(WelcomeActivity.PREF_NICK, "").isEmpty()) {
            maybeStartLogin();
        }
    }

    /** 没存过门户账号就先让用户录（欢迎页之后才走这一步） */
    private void maybeStartLogin() {
        if (Creds.has(this, Creds.PORTAL) || web == null) return;
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                Intent i = new Intent(MainActivity.this, LoginActivity.class);
                i.putExtra("mode", "admin");
                i.putExtra("first", true);
                startActivityForResult(i, REQ_JW);
            }
        }, 700);
    }


    /**
     * 后台常驻：请用户把本 App 加进「电池优化白名单」。
     * 不加的话，系统在息屏一段时间后会冻结进程，上课提醒就可能拖后。
     */
    private void askBatteryExempt() {
        try {
            if (android.os.Build.VERSION.SDK_INT < 23) return;
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
            if (prefs().getBoolean("asked_battery", false)) return;
            prefs().edit().putBoolean("asked_battery", true).apply();
            android.content.Intent i = new android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception ignored) { }
    }

    /** Android 13+ 需要运行时授权，否则系统通知会被静默丢弃 */
    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 2002);
            }
        }
        Notifier.ensureChannel(this);
    }

    /** 页面里出现的站外链接交给系统浏览器；file:// 一律在本 WebView 打开 */
    private boolean openOutside(String url) {
        if (url == null || url.startsWith("file://")) return false;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
            // 没有浏览器就忽略
        }
        return true;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREF, MODE_PRIVATE);
    }

    /** 只暴露三个最小能力；H5 里 window.TguNative.xxx() 调用 */
    /** 供后台线程回调 H5（洗完提醒等） */
    static void postJs(final String js) {
        INSTANCE.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (INSTANCE.web != null) INSTANCE.web.evaluateJavascript(js, null);
                } catch (Throwable ignored) { }
            }
        });
    }

    private class Bridge {
        @android.webkit.JavascriptInterface
        public String jsbcCreds() {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("user", Creds.user(MainActivity.this, Creds.PORTAL));
                o.put("pass", Creds.pass(MainActivity.this, Creds.PORTAL));
                return o.toString();
            } catch (Throwable t) { return "{}"; }
        }

        @android.webkit.JavascriptInterface
        public void httpRequest(final String reqJson) {
            new Thread(new Runnable() { public void run() {
                String out = doHttp(reqJson);
                String id = "";
                try { id = new org.json.JSONObject(reqJson).optString("id"); } catch (Throwable t) { }
                final String js = "window.__tguHttpRes&&window.__tguHttpRes(" + org.json.JSONObject.quote(id) + "," + org.json.JSONObject.quote(out) + ")";
                runOnUiThread(new Runnable() { public void run() {
                    try { if (web != null) web.evaluateJavascript(js, null); } catch (Throwable t) { }
                }});
            }}).start();
        }

        @android.webkit.JavascriptInterface
        public String jsbcEnc(String salt, String pwd) {
            try {
                String chars = "ABCDEFGHJKMNPQRSTWXYZabcdefhijkmnprstwxyz2345678";
                java.util.Random r = new java.util.Random();
                StringBuilder ivs = new StringBuilder();
                for (int i = 0; i < 16; i++) ivs.append(chars.charAt(r.nextInt(chars.length())));
                StringBuilder pre = new StringBuilder();
                for (int i = 0; i < 64; i++) pre.append(chars.charAt(r.nextInt(chars.length())));
                javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
                c.init(javax.crypto.Cipher.ENCRYPT_MODE,
                        new javax.crypto.spec.SecretKeySpec(salt.getBytes("UTF-8"), "AES"),
                        new javax.crypto.spec.IvParameterSpec(ivs.toString().getBytes("UTF-8")));
                byte[] out = c.doFinal((pre.toString() + pwd).getBytes("UTF-8"));
                return android.util.Base64.encodeToString(out, android.util.Base64.NO_WRAP);
            } catch (Throwable t) { return ""; }
        }
        @android.webkit.JavascriptInterface
        public String checkUpdate() {
            String api = "https://api.github.com/repos/xinxinyy735/shangmao/releases/latest";
            String[] urls = new String[] {
                    api,
                    "https://gh-proxy.com/" + api,
                    "https://ghfast.top/" + api,
                    "https://ghproxy.net/" + api
            };
            for (String u : urls) {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(9000);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setRequestProperty("User-Agent", "shangmao-app");
                    java.io.InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
                    if (in == null) continue;
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    c.disconnect();
                    String text = new String(bo.toByteArray(), "UTF-8");
                    if (text.indexOf("tag_name") >= 0) return text;
                } catch (Throwable ignored) { }
            }
            return "";
        }

        @android.webkit.JavascriptInterface
        public void openJw(final String mode, final String payload) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    prefill = payload;
                    openJwInternal(mode);
                }
            });
        }

        @JavascriptInterface
        public void toast(final String msg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        }

        /** H5 算好接下来几天的上课提醒，交给原生排进系统闹钟 */
        @JavascriptInterface
        public void scheduleAlarms(final String json) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Alarms.schedule(MainActivity.this, json);
                }
            });
        }
        /** H5 调系统通知：TguNative.notify('标题', '内容') */
        @JavascriptInterface
        public void notify(final String title, final String body) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Notifier.show(MainActivity.this, title, body);
                }
            });
        }

        @JavascriptInterface
        public String credUser() {
            return Creds.user(MainActivity.this, Creds.PORTAL);
        }

        /** 直接用内置浏览器打开指定地址（一卡通、图书、课表这类免登录直达链接） */
        @JavascriptInterface
        public void openUrl(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (url == null || url.isEmpty()) return;
                    launchMode = "admin";
                    Intent i = new Intent(MainActivity.this, WebLoginActivity.class);
                    i.putExtra(WebLoginActivity.EXTRA_MODE, "admin");
                    i.putExtra(WebLoginActivity.EXTRA_URL, url);
                    startActivityForResult(i, REQ_JW);
                }
            });
        }
        /** 取件码直达：按 App scheme 唤起淘宝/拼多多/菜鸟…（移植自 pickup-code-launcher） */
        @JavascriptInterface
        public void openPickup(final String key) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        PickupLinks.open(MainActivity.this, key);
                    } catch (Throwable t) {
                        android.util.Log.w("tgu", "openPickup failed: " + t);
                    }
                }
            });
        }

        /** 更新桌面小组件（H5 每次渲染都会推一次「下一节课」） */
        @JavascriptInterface
        public void updateWidget(final String json) {
            if (json == null) return;
            try {
                WidgetCore.push(MainActivity.this, json);
            } catch (Throwable ignored) { }
        }
        /* ================= 学习通（超星） ================= */
        /** 打开学习通登录页并自动填好账号密码（验证码留给用户输） */
        @JavascriptInterface
        public void openCxLogin() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", "https://passport2.chaoxing.com/login?fid=&refer=https%3A%2F%2Fi.chaoxing.com");
                        i.putExtra("title", "登录学习通");
                        i.putExtra("autofill", true);
                        i.putExtra("mobile", true);   // 登录页用手机版布局，输入框才不会被裁掉
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开登录页：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

    private String cxCoursesCache = "[]";
    private long cxCoursesAt = 0L;

    /** 后台拉课程列表，完成后把 JSON 推给 H5 */
    private void refreshCxCourses() {
        if (System.currentTimeMillis() - cxCoursesAt < 20000) return;
        cxCoursesAt = System.currentTimeMillis();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    org.json.JSONArray arr = Cx.courses(MainActivity.this);
                    // 把每门课的刷课进度一起带回来，H5 直接能画进度条
                    try {
                        android.content.SharedPreferences sp = getSharedPreferences("tgu_prog", MODE_PRIVATE);
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String raw = sp.getString("p_" + o.optString("courseId", ""), "");
                            // evaluateJavascript 回传的字符串带外层引号和转义，去掉后再给 H5
                            if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() > 2) {
                                raw = raw.substring(1, raw.length() - 1).replace("\\\"", "\"");
                            }
                            if (!raw.isEmpty()) o.put("prog", raw);
                        }
                    } catch (Throwable ignored) { }
                    // 课程网格里抓到的「任务点进度 a/b」按课程名匹配进去
                    try {
                        android.content.SharedPreferences sp = getSharedPreferences("tgu_prog", MODE_PRIVATE);
                        String g = sp.getString("grid", "");
                        if (g.startsWith("[")) {
                            org.json.JSONArray ga = new org.json.JSONArray(g);
                            for (int i = 0; i < arr.length(); i++) {
                                org.json.JSONObject o = arr.optJSONObject(i);
                                if (o == null) continue;
                                String nm = o.optString("name", "");
                                for (int k = 0; k < ga.length(); k++) {
                                    org.json.JSONObject go = ga.optJSONObject(k);
                                    if (go == null) continue;
                                    String gn = go.optString("n", "");
                                    if (gn.isEmpty()) continue;
                                    if (gn.contains(nm) || nm.contains(gn)) {
                                        o.put("tg", go.optInt("a", 0));
                                        o.put("tb", go.optInt("b", 0));
                                        break;
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) { }
                    final String json = arr.toString();
                    cxCoursesCache = json;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (web != null) web.evaluateJavascript(
                                        "window.onCxCourses&&onCxCourses(" + org.json.JSONObject.quote(json) + ");", null);
                            } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable t) {
                    RunLog.w("cx courses fail: " + t);
                }
            }
        }).start();
    }
    /** 学习通我的课程：先返回缓存，同时后台刷新（网络不能跑在主线程） */
        @JavascriptInterface
        public String cxCourses() {
            refreshCxCourses();
            return cxCoursesCache;
        }

        /** 强制刷新课程列表（结果通过 window.onCxCourses 回给 H5） */
        @JavascriptInterface
        public void refreshCourses() {
            refreshCxCourses();
        }


        /** 自动刷某门课：不需要链接，courseId + clazzid 就能进 */
        @JavascriptInterface
        public void openCxCourse(final String courseId, final String clazzid, final float rate, final String name) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", "https://mooc1.chaoxing.com/visit/interaction?courseId="
                                + courseId + "&clazzid=" + clazzid + "&pageHeader=0");
                        i.putExtra("title", "自动刷课");
                        i.putExtra("study", true);
                        i.putExtra("mobile", true);
                        i.putExtra("rate", rate <= 0f ? 1.5f : rate);
                        i.putExtra("course", name == null ? "" : name);
                        i.putExtra("courseId", courseId);
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开课程：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        /** 全部自动刷：把课程列表交给原生排队，一门刷完自动下一门 */
        @JavascriptInterface
        public void startAutoAll(final String json, final float rate) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(json == null || json.isEmpty() ? "[]" : json);
                        AUTO_QUEUE.clear();
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String cid = o.optString("courseId", "");
                            if (cid.isEmpty()) continue;
                            AUTO_QUEUE.add(new String[]{cid, o.optString("clazzid", ""), o.optString("name", "")});
                        }
                        AUTO_INDEX = 0;
                        AUTO_RATE = rate <= 0f ? 1.5f : rate;
                        RunLog.i("auto queue size=" + AUTO_QUEUE.size());
                        openNextAuto();
                    } catch (Throwable t) {
                        RunLog.w("auto queue fail: " + t);
                    }
                }
            });
        }

        /** 纯接口刷课（参考 cxscript）：courseId + clazzid + 倍速，后台线程跑，结束弹提示 */
        /** 刷课实时状态（H5 每秒读，画进度不跳页） */
        /** 胖乖洗衣：扫码/机器码 → 设备状态 + 套餐 */
        @JavascriptInterface
        public void pgSendCode(final String phone) {
            new Thread(new Runnable() { @Override public void run() {
                final String json = PgWash.sendCode(MainActivity.this, phone).toString();
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { web.evaluateJavascript("window.__pgSend&&window.__pgSend("
                            + org.json.JSONObject.quote(json) + ")", null); } catch (Throwable ignored) { }
                } });
            } }).start();
        }

        /** 胖乖：手机号 + 验证码登录 */
        @JavascriptInterface
        public void pgLogin(final String phone, final String code) {
            new Thread(new Runnable() { @Override public void run() {
                final String json = PgWash.login(MainActivity.this, phone, code).toString();
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { web.evaluateJavascript("window.__pgLogin&&window.__pgLogin("
                            + org.json.JSONObject.quote(json) + ")", null); } catch (Throwable ignored) { }
                } });
            } }).start();
        }

        /** 胖乖：是否已登录 */
        @JavascriptInterface
        public boolean pgLogged() {
            return PgWash.hasToken(MainActivity.this);
        }

        @JavascriptInterface
        public void pgBuy(final String goodsId, final String skuId, final String orgId) {
            new Thread(new Runnable() { @Override public void run() {
                final String json = PgWash.createTrade(MainActivity.this, goodsId, skuId, orgId).toString();
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { web.evaluateJavascript("window.__pgBuy&&window.__pgBuy("
                            + org.json.JSONObject.quote(json) + ")", null); } catch (Throwable ignored) { }
                } });
            } }).start();
        }

        /** 胖乖：支付（2 余额 / 13 支付宝） */
        @JavascriptInterface
        public void pgPay(final String orderNo, final int payType) {
            new Thread(new Runnable() { @Override public void run() {
                final String json;
                if (payType == 2) {
                    json = PgWash.walletPay(MainActivity.this, orderNo).toString();
                } else {
                    json = PgWash.prePay(MainActivity.this, orderNo, payType).toString();
                }
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { web.evaluateJavascript("window.__pgPay&&window.__pgPay("
                            + org.json.JSONObject.quote(json) + ")", null); } catch (Throwable ignored) { }
                } });
            } }).start();
        }

        /** 胖乖：查支付状态 */
        @JavascriptInterface
        public void pgPayStatus(final String orderNo, final int payType) {
            new Thread(new Runnable() { @Override public void run() {
                final String json = PgWash.payStatus(MainActivity.this, orderNo, payType).toString();
                runOnUiThread(new Runnable() { @Override public void run() {
                    try { web.evaluateJavascript("window.__pgPaid&&window.__pgPaid("
                            + org.json.JSONObject.quote(json) + ")", null); } catch (Throwable ignored) { }
                } });
            } }).start();
        }

        /** 胖乖：开始盯这台机器，洗完发系统通知 */
        /** 胖乖：用系统打开支付宝等 scheme */
        @JavascriptInterface
        public void pgOpen(final String url) {
            try {
                android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(url));
                it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(it);
            } catch (Throwable t) { RunLog.w("pgOpen fail " + t); }
        }

        @JavascriptInterface
        public void pgWatch(final String goodsId, final String label) {
            PgWatch.start(MainActivity.this, goodsId, label);
        }

        /** 胖乖：打开扫码页，结果回调 H5 */
        @JavascriptInterface
        public void pgScan() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, QrScanActivity.class);
                        startActivityForResult(i, REQ_QR);
                    } catch (Throwable t) { RunLog.w("pgScan fail " + t); }
                }
            });
        }

        @JavascriptInterface
        public void pgQuery(final String code) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final String json = PgWash.query(MainActivity.this, code).toString();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                web.evaluateJavascript("window.__pgDone&&window.__pgDone("
                                        + org.json.JSONObject.quote(json) + ")", null);
                            } catch (Throwable ignored) { }
                        }
                    });
                }
            }).start();
        }
        @JavascriptInterface
        public String cxRunState() {
            return CxStudy.stateJson();
        }

        /** 内置内核刷课：隐藏 WebView + 同源脚本，不跳页面 */
        @JavascriptInterface
        public void cxRun(final String courseId, final String clazzid, final float rate, final String name) {
            try {
                // 方案 A：复用已有的学习通浏览器（真实会话），注入脚本开刷，然后退到后台
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try {
                            android.content.Intent i = new android.content.Intent(MainActivity.this, CxWebActivity.class);
                            i.putExtra("url", "https://mooc1.chaoxing.com/mycourse/studentstudy?courseId=" + courseId
                                    + "&clazzid=" + clazzid + "&enc=" + Long.toHexString(System.currentTimeMillis())
                                    + "&mooc2=1");
                            i.putExtra("title", name == null ? "刷课" : name);
                            i.putExtra("courseId", courseId);
                            i.putExtra("clazzid", clazzid);
                            i.putExtra("courseName", name);
                            i.putExtra("rate", rate);
                            i.putExtra("autorun", true);
                            startActivity(i);
                        } catch (Throwable t) { RunLog.w("cxRun ui fail " + t); }
                    }
                });
            } catch (Throwable t) { RunLog.w("cxRun fail " + t); }
        }
        /** 探测每门课的任务点数量（只读，不刷） */
        @JavascriptInterface
        public void cxProbeAll(final String json) {
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(json == null ? "[]" : json);
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String cid = o.optString("courseId", ""), clz = o.optString("clazzid", "");
                            if (cid.isEmpty() || clz.isEmpty()) continue;
                            org.json.JSONObject r = CxStudy.probe(MainActivity.this, cid, clz);
                            RunLog.i("cxprobe " + r + " course=" + cid);
                        }
                    } catch (Throwable t) { RunLog.w("cxProbeAll fail " + t); }
                }
            }).start();
        }

        @JavascriptInterface
        public void cxRunAll(final String json, final float rate) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(json == null || json.isEmpty() ? "[]" : json);
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            final String cid = o.optString("courseId", "");
                            final String clz = o.optString("clazzid", "");
                            final String nm = o.optString("name", "");
                            if (cid.isEmpty() || clz.isEmpty()) continue;

                            // 已完成的直接跳过
                            try {
                                String pj = getSharedPreferences("tgu_prog", MODE_PRIVATE).getString("p_" + cid, "");
                                if (!pj.isEmpty()) {
                                    org.json.JSONObject po = new org.json.JSONObject(pj);
                                    if (po.optInt("taskDot", 0) > 0 && po.optInt("unfinished", 0) == 0) {
                                        RunLog.i("cxRunAll skip done " + cid);
                                        continue;
                                    }
                                }
                            } catch (Throwable ignored) { }

                            CxEngine.start(MainActivity.this, cid, clz, rate, nm);
                            // 等这门课跑完再下一门（最多 40 分钟）
                            long t0 = System.currentTimeMillis();
                            while (System.currentTimeMillis() - t0 < 40 * 60 * 1000L) {
                                try {
                                    org.json.JSONObject st = new org.json.JSONObject(CxStudy.stateJson());
                                    if (!st.optBoolean("running", false)) break;
                                } catch (Throwable ignored) { }
                                try { Thread.sleep(2000); } catch (Throwable ignored) { }
                            }
                        }
                        RunLog.i("cxRunAll finished");
                    } catch (Throwable t) {
                        RunLog.w("cxRunAll fail " + t);
                    }
                }
            }).start();
        }
        @JavascriptInterface
        public void apiStudy(final String courseId, final String clazzid, final float rate) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    android.widget.Toast.makeText(MainActivity.this, "开始接口刷课…", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final org.json.JSONObject r = CxStudy.runCourse(MainActivity.this, courseId, clazzid, rate);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                android.widget.Toast.makeText(MainActivity.this,
                                        "刷课完成：章节 " + r.optInt("chapters") + "，视频 " + r.optInt("videos")
                                                + "，成功 " + r.optInt("reported"),
                                        android.widget.Toast.LENGTH_LONG).show();
                            }
                        });
                    } catch (final Throwable t) {
                        RunLog.w("apiStudy fail: " + t);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                android.widget.Toast.makeText(MainActivity.this, "接口刷课失败：" + t,
                                        android.widget.Toast.LENGTH_LONG).show();
                            }
                        });
                    } finally {
                        try { web.evaluateJavascript("window.__tguAfterStudy&&window.__tguAfterStudy()", null); } catch (Throwable ignored) { }
                    }
                }
            }).start();
        }

        /** 接口刷全部课程：按课程列表逐门跑，进度写回 prefs */
        @JavascriptInterface
        public void apiStudyAll(final String json, final float rate) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(json == null || json.isEmpty() ? "[]" : json);
                        int ok = 0;
                        for (int i = 0; i < arr.length(); i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            final String cid = o.optString("courseId", "");
                            final String clz = o.optString("clazzid", "");
                            final String nm = o.optString("name", "");
                            if (cid.isEmpty() || clz.isEmpty()) continue;
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    android.widget.Toast.makeText(MainActivity.this, "接口刷：" + nm,
                                            android.widget.Toast.LENGTH_SHORT).show();
                                }
                            });
                            try {
                                CxStudy.runCourse(MainActivity.this, cid, clz, rate);
                                ok++;
                            } catch (Throwable t) {
                                RunLog.w("apiStudyAll course fail " + cid + ": " + t);
                            }
                            try { Thread.sleep(1500); } catch (Throwable ignored) { }
                        }
                        final int doneCount = ok;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                android.widget.Toast.makeText(MainActivity.this,
                                        "接口刷课结束，完成 " + doneCount + " 门", android.widget.Toast.LENGTH_LONG).show();
                            }
                        });
                    } catch (Throwable t) {
                        RunLog.w("apiStudyAll fail: " + t);
                    } finally {
                        try { web.evaluateJavascript("window.__tguAfterStudy&&window.__tguAfterStudy()", null); } catch (Throwable ignored) { }
                    }
                }
            }).start();
        }
        /** 学习通签到中心：打开后自动点「签到」 */
        @JavascriptInterface
        public void openCxSign() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", "https://mobilelearn.chaoxing.com/");
                        i.putExtra("title", "学习通签到");
                        i.putExtra("mobile", true);
                        i.putExtra("sign", true);
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开签到页：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        /** 学习通短信验证码登录：自动切到「验证码登录」并填好手机号 */
        @JavascriptInterface
        public void openCxSmsLogin() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", "https://passport2.chaoxing.com/mlogin?fid=2648&refer=https%3A%2F%2Fi.chaoxing.com");
                        i.putExtra("title", "短信验证码登录");
                        i.putExtra("autofill", true);
                        i.putExtra("mobile", true);
                        i.putExtra("sms", true);
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开登录页：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        /** 刷课探针：带倍速打开学习通课程页（POC 用） */
        @JavascriptInterface
        public void openCxStudy(final String url, final float rate) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", url);
                        i.putExtra("title", "学习通课程");
                        i.putExtra("study", true);
                        i.putExtra("mobile", true);   // 学习通课程页用手机版布局，章节树和播放器才排得开
                        i.putExtra("rate", rate <= 0f ? 1.5f : rate);
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        /** 打开学习通作业/考试页（带登录态，可直接答题提交） */
        @JavascriptInterface
        public void openCxWeb(final String url, final String title) {
            if (url == null || url.isEmpty()) return;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(MainActivity.this, CxWebActivity.class);
                        i.putExtra("url", url);
                        i.putExtra("title", title == null ? "" : title);
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this, "打不开：" + t,
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }


        /** 学习通登录：成功返回 {"ok":true,"msg":"..."} */
        @JavascriptInterface
        public String cxLogin(final String user, final String pass) {
            try {
                return Cx.login(MainActivity.this, user, pass).toString();
            } catch (Throwable t) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("ok", false);
                    o.put("msg", "登录失败：" + t.getMessage());
                    return o.toString();
                } catch (Exception e) { return "{\"ok\":false}"; }
            }
        }

        /** 学习通状态：是否已登录、账号 */
        @JavascriptInterface
        public String cxStatus() {
            try {
                JSONObject o = new JSONObject();
                o.put("loggedIn", Cx.hasSession(MainActivity.this));
                o.put("user", Cx.user(MainActivity.this));
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        /** 拉学习通课表；week 传 0 表示当前周 */
        @JavascriptInterface
        public String cxSchedule(int week) {
            try {
                return Cx.schedule(MainActivity.this, week <= 0 ? null : week).toString();
            } catch (Throwable t) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("ok", false);
                    o.put("msg", String.valueOf(t.getMessage()));
                    return o.toString();
                } catch (Exception e) { return "{\"ok\":false}"; }
            }
        }

        /** 拉学习通通知/作业 */
        @JavascriptInterface
        public String cxNotices(int pages) {
            try {
                return Cx.notices(MainActivity.this, pages <= 0 ? 2 : pages).toString();
            } catch (Throwable t) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("ok", false);
                    o.put("msg", String.valueOf(t.getMessage()));
                    return o.toString();
                } catch (Exception e) { return "{\"ok\":false}"; }
            }
        }
        /** 存储权限：Android 11+ 请求「所有文件访问」，否则去应用详情 */ 
        @JavascriptInterface
        public void requestStorage() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (Storage.granted(MainActivity.this)) {
                        android.widget.Toast.makeText(MainActivity.this, "已经有存储权限了",
                                android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Storage.request(MainActivity.this);
                }
            });
        }

        /** 存储权限状态 + 目标目录（给「我的」页显示） */
        @JavascriptInterface
        public String storageInfo() {
            try {
                boolean ok = Storage.granted(MainActivity.this);
                String root = android.os.Environment.getExternalStorageDirectory()
                        .getAbsolutePath() + "/" + Storage.ROOT_NAME;
                return (ok ? "1" : "0") + "|" + root;
            } catch (Throwable t) {
                return "0|";
            }
        }
        /** 生成问题报告：加密文件写在 Android/data/<包名>/files/reports/ 下 */
        @JavascriptInterface
        public void makeReport(final String h5State) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final java.io.File f = Report.build(MainActivity.this, h5State);
                        if (f == null) {
                            android.widget.Toast.makeText(MainActivity.this,
                                    "报告生成失败", android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                    getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("tgu", f.getAbsolutePath()));
                        } catch (Throwable ignored) { }
                        new android.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("报告已生成")
                                .setMessage("文件：\n" + f.getAbsolutePath()
                                        + "\n\n大小：" + (f.length() / 1024) + " KB"
                                        + "\n\n路径已复制。把文件发给开发者即可。")
                                .setPositiveButton("知道了", null)
                                .show();
                        android.util.Log.i("tgu", "report saved: " + f.getAbsolutePath());
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(MainActivity.this,
                                "报告生成失败：" + t, android.widget.Toast.LENGTH_LONG).show();
                    }
                }
            });
        }
        /** 后台运行权限：弹出说明后跳到系统的「电池优化 / 应用详情」 */
        @JavascriptInterface
        public void openBackgroundPermission() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    boolean exempt = false;
                    try {
                        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                        exempt = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
                    } catch (Throwable ignored) { }
                    if (exempt) {
                        android.widget.Toast.makeText(MainActivity.this,
                                "已经在后台白名单里了", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        Intent i = new Intent(android.provider.Settings
                                .ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        i.setData(android.net.Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    } catch (Throwable t) {
                        try {
                            Intent i2 = new Intent(android.provider.Settings
                                    .ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                            startActivity(i2);
                        } catch (Throwable t2) {
                            try {
                                Intent i3 = new Intent(android.provider.Settings
                                        .ACTION_APPLICATION_DETAILS_SETTINGS);
                                i3.setData(android.net.Uri.parse("package:" + getPackageName()));
                                startActivity(i3);
                            } catch (Throwable ignored) { }
                        }
                    }
                }
            });
        }

        /** 是否已经在后台白名单里 */
        @JavascriptInterface
        public boolean isBackgroundAllowed() {
            try {
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            } catch (Throwable t) {
                return false;
            }
        }
        /** 重新打开欢迎页（用户想再看一次「欢迎同学」） */
        @JavascriptInterface
        public void openWelcome() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    getSharedPreferences("tgu", MODE_PRIVATE).edit()
                            .putBoolean(WelcomeActivity.PREF_DONE, false).apply();
                    startActivityForResult(new Intent(MainActivity.this, WelcomeActivity.class), REQ_NICK);
                }
            });
        }
        /** 让用户从相册/文件里挑一张图当 logo */
        @JavascriptInterface
        public void pickLogo() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("image/*");
                        startActivityForResult(i, REQ_LOGO);
                    } catch (Throwable t) {
                        try {
                            Intent i2 = new Intent(Intent.ACTION_GET_CONTENT);
                            i2.setType("image/*");
                            startActivityForResult(i2, REQ_LOGO);
                        } catch (Throwable ignored) { }
                    }
                }
            });
        }

        /** 恢复默认校徽 */
        @JavascriptInterface
        public void resetLogo() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    LogoStore.clear(MainActivity.this);
                    toast("已恢复默认校徽");
                    web.reload();
                }
            });
        }
        /** 复制到系统剪贴板（取快递链接这类要粘到微信里的场景） */
        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("tgu", text == null ? "" : text));
                        android.widget.Toast.makeText(MainActivity.this, "已复制",
                                android.widget.Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) { }
                }
            });
        }

        /** 用系统浏览器/对应 App 打开（淘宝这类普通 H5 走得通；拼多多那条要微信授权，见 H5 里的说明） */
        @JavascriptInterface
        public void openExternal(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (url == null || url.isEmpty()) return;
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Exception e) {
                        android.widget.Toast.makeText(MainActivity.this,
                                "没有能打开这个链接的应用", android.widget.Toast.LENGTH_LONG).show();
                    }
                }
            });
        }
    }

    /**
     * 两个入口分开存地址、分开开页面：
     * admin   -> 学校门户 ehall（融合服务平台，课表/宿舍卫生都在里面）
     * student -> WebVPN 应用入口（备用）
     * 先过 LoginActivity 收学工号密码，再由 WebLoginActivity 打开门户并代填。
     */
    private void openJwInternal(String mode) {
        // 注意 repair 必须单独映射：以前漏了它，会落到 student → 点「我的课表」跑进课表里
        launchMode = "admin".equals(mode) ? "admin"
                : ("cx".equals(mode) ? "cx"
                : (("dorm".equals(mode) || "repair".equals(mode) || "study".equals(mode)) ? mode : "student"));
        android.util.Log.i("tgu", "openJw mode=" + mode + " launch=" + launchMode);

        // 学习通自己有「账号密码 / 验证码登录」两种方式，不在我们这边代收账号，
        // 直接打开它自己的登录页，登录完自动抓取；WebView 会记住登录态。
        if ("cx".equals(launchMode)) {
            Intent i = new Intent(this, WebLoginActivity.class);
            i.putExtra(WebLoginActivity.EXTRA_MODE, "cx");
            i.putExtra(WebLoginActivity.EXTRA_AUTO, true);
            startActivityForResult(i, REQ_JW);
            return;
        }

        // 宿舍：进大厅后自动点「学工服务平台 → 宿舍卫生」
        if (("dorm".equals(launchMode) || "repair".equals(launchMode)) && Creds.has(this, Creds.PORTAL)) {
            Intent i = new Intent(this, WebLoginActivity.class);
            i.putExtra(WebLoginActivity.EXTRA_MODE, launchMode);
            i.putExtra(WebLoginActivity.EXTRA_AUTO, true);
            if (prefill != null && !prefill.isEmpty()) {
                i.putExtra(WebLoginActivity.EXTRA_PREFILL, prefill);
                prefill = "";
            }
            startActivityForResult(i, REQ_JW);
            return;
        }

        String realm = Creds.PORTAL;
        // 已经存过门户账号就直接自动登录+抓取，否则先让用户录
        if (Creds.has(this, realm)) {
            Intent i = new Intent(this, WebLoginActivity.class);
            i.putExtra(WebLoginActivity.EXTRA_MODE, launchMode);
            i.putExtra(WebLoginActivity.EXTRA_AUTO, true);
            startActivityForResult(i, REQ_JW);
        } else {
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra("mode", launchMode);
            startActivityForResult(i, REQ_JW);
        }
    }

    private static final int REQ_NICK = 3001;
    private static final int REQ_LOGO = 3002;
    private static final int REQ_CROP = 3003;
    private String nickApplied = "";

    /** 把自定义 logo 以 data URL 形式塞给 H5（「我的」页头像用） */
    private void applyLogo() {
        if (web == null) return;
        final String dataUrl;
        try {
            android.graphics.Bitmap bm = LogoStore.load(MainActivity.this);
            if (bm == null) return;
            int max = 256;
            int w = bm.getWidth(), h = bm.getHeight();
            float sc = Math.min(1f, (float) max / Math.max(w, h));
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(
                    bm, Math.max(1, (int) (w * sc)), Math.max(1, (int) (h * sc)), true);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            small.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, bos);
            dataUrl = "data:image/png;base64,"
                    + android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Throwable t) {
            return;
        }
        web.post(new Runnable() {
            @Override
            public void run() {
                try {
                    web.evaluateJavascript("window.TGU_SETLOGO&&window.TGU_SETLOGO("
                            + org.json.JSONObject.quote(dataUrl) + ")", null);
                } catch (Throwable ignored) { }
            }
        });
    }
    /** App 版本号（取 packageManager 的 versionName），注入给 H5 显示 */
    private void applyVersion() {
        RunLog.i("page loaded: " + (web == null ? "" : web.getUrl()));
        if (web == null) return;
        String v = "1.0.0";
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        final String ver = v == null ? "1.0.0" : v;
        web.post(new Runnable() {
            @Override
            public void run() {
                try {
                    web.evaluateJavascript("window.TGU_SETVER&&window.TGU_SETVER("
                            + org.json.JSONObject.quote(ver) + ")", null);
                } catch (Throwable ignored) { }
            }
        });
    }
    /** 把昵称写进 H5（「好，xxx」那句话） */
    private void applyNick(final String nick) {
        if (nick == null || nick.isEmpty()) return;
        if (web == null) return;
        web.post(new Runnable() {
            @Override
            public void run() {
                try {
                    web.evaluateJavascript("window.TGU_SETNAME&&window.TGU_SETNAME("
                            + org.json.JSONObject.quote(nick) + ")", null);
                } catch (Throwable ignored) { }
            }
        });
    }

    /** 开队列里的下一门课 */
    /** 开队列里的下一门课 */
    void openNextAuto() {
        if (AUTO_INDEX >= AUTO_QUEUE.size()) {
            android.widget.Toast.makeText(MainActivity.this, "全部课程刷完了", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final String[] c = AUTO_QUEUE.get(AUTO_INDEX++);
        android.widget.Toast.makeText(MainActivity.this,
                "第 " + AUTO_INDEX + "/" + AUTO_QUEUE.size() + " 门：" + c[2], android.widget.Toast.LENGTH_SHORT).show();
        try {
            Intent i = new Intent(MainActivity.this, CxWebActivity.class);
            i.putExtra("url", "https://mooc1.chaoxing.com/visit/interaction?courseId=" + c[0] + "&clazzid=" + c[1]);
            i.putExtra("title", c[2]);
            i.putExtra("study", true);
            i.putExtra("mobile", true);
            i.putExtra("rate", AUTO_RATE);
            i.putExtra("course", c[2]);
            i.putExtra("courseId", c[0]);
            startActivity(i);
        } catch (Throwable t) {
            RunLog.w("auto open fail: " + t);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AUTO_PENDING) {
            AUTO_PENDING = false;
            openNextAuto();
        }
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { if (!isFinishing()) pullWidgetFromH5(); }
        }, 1500);
    }

    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_QR) {
            if (resultCode == RESULT_OK && data != null) {
                final String qr = data.getStringExtra(QrScanActivity.EXTRA_RESULT);
                if (qr != null && !qr.isEmpty()) {
                    try {
                        web.evaluateJavascript("window.__pgScanResult&&window.__pgScanResult("
                                + org.json.JSONObject.quote(qr) + ")", null);
                    } catch (Throwable ignored) { }
                }
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LOGO) {
            // 选完图先进裁剪页，让用户自己放大缩小、拖动位置
            if (data != null && data.getData() != null) {
                try {
                    Intent c = new Intent(this, CropActivity.class);
                    c.setData(data.getData());
                    startActivityForResult(c, REQ_CROP);
                } catch (Throwable t) {
                    android.widget.Toast.makeText(this, "这张图读不了，换一张试试",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            }
            return;
        }
        if (requestCode == REQ_CROP) {
            if (resultCode == RESULT_OK) {
                android.widget.Toast.makeText(this, "Logo 已更新",
                        android.widget.Toast.LENGTH_SHORT).show();
                if (web != null) web.reload();
            }
            return;
        }
        if (requestCode == REQ_NICK) {
            String nick = getSharedPreferences("tgu", MODE_PRIVATE)
                    .getString(WelcomeActivity.PREF_NICK, "");
            applyNick(nick);
            maybeStartLogin();
        }
        if (requestCode == REQ_JW && resultCode == RESULT_OK && data != null) {
            String json = data.getStringExtra(WebLoginActivity.EXTRA_RESULT);
            if (json != null && web != null) {
                web.evaluateJavascript(
                        "window.TguSync && window.TguSync(" + JSONObject.quote(json) + ","
                                + JSONObject.quote(launchMode) + ")", null);
            }
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** 小白条沉浸：状态栏 / 导航栏跟 H5 背景同色，去掉白边和 3 键半透明遮罩 */
    private void installImmersiveBars() {
        try {
            boolean night = (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int bg = android.graphics.Color.parseColor(night ? "#0F0F12" : "#F4F4F7");
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            getWindow().setStatusBarColor(bg);
            getWindow().setNavigationBarColor(bg);
            if (Build.VERSION.SDK_INT >= 29) {
                getWindow().setNavigationBarContrastEnforced(false);
                getWindow().setStatusBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
            // 浅色背景用深色图标，暗色背景用浅色图标
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (Build.VERSION.SDK_INT >= 23) {
                if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (night) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        } catch (Throwable t) { }
    }

    private String doHttp(String reqJson) {
        try {
            org.json.JSONObject req = new org.json.JSONObject(reqJson);
            String id = req.optString("id");
            String urlStr = req.optString("url");
            String method = req.optString("method", "GET");
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(urlStr).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestMethod(method);
            org.json.JSONObject hs = req.optJSONObject("headers");
            if (hs != null) {
                java.util.Iterator<String> it = hs.keys();
                while (it.hasNext()) { String k = it.next(); c.setRequestProperty(k, hs.optString(k)); }
            }
            String body = req.optString("body", "");
            if (!"GET".equals(method) && body != null && !body.isEmpty()) {
                c.setDoOutput(true);
                java.io.OutputStream os = c.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.close();
            }
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                sb.append(new String(bo.toByteArray(), "UTF-8"));
            }
            org.json.JSONObject hdrs = new org.json.JSONObject();
            java.util.Map<String, java.util.List<String>> hf = c.getHeaderFields();
            if (hf != null) {
                for (java.util.Map.Entry<String, java.util.List<String>> e : hf.entrySet()) {
                    if (e.getKey() == null || e.getValue() == null) continue;
                    String key = e.getKey().toLowerCase();
                    String val = e.getValue().size() > 0 ? e.getValue().get(0) : "";
                    if (hdrs.has(key)) val = hdrs.optString(key) + "" + val;
                    hdrs.put(key, val);
                }
            }
            c.disconnect();
            org.json.JSONObject out = new org.json.JSONObject();
            out.put("id", id); out.put("status", code); out.put("headers", hdrs); out.put("text", sb.toString());
            return out.toString();
        } catch (Throwable t) {
            return "{\"status\":0,\"headers\":{},\"text\":\"\"}";
        }
    }

}
