package cn.tgu.schedule.Yxin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * 校内教务系统的「浏览器页」。
 *
 * 学工号 / 密码是在学校自己的登录页里输入的，本类不读取、不保存、不上传这些输入框的值；
 * 这个 WebView 也【没有】挂任何 JavascriptInterface，避免远程页面拿到本地能力。
 * 只有用户点「抓取课表」时，才执行 assets/www/extract.js 读当前页面的表格文本。
 */
public class WebLoginActivity extends Activity {

    public static final String EXTRA_URL = "url";
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_AUTO = "auto";
    public static final String EXTRA_PREFILL = "prefill";
    public static final String EXTRA_RESULT = "courses";

    private static final String PREF = "tgu";
    /** 稳定入口：会先发 GUESTSESSIONID，再 302 到 WebVPN 映射后的「网上办事服务大厅」 */
    private static final String DEFAULT_PORTAL = "https://portal.casb.jsbc.edu.cn:5443/";
    /** 备用入口：ehall 融合服务平台（webvpn 前缀随会话变化，这里回退到门户首页） */
    private static final String DEFAULT_EHALL = DEFAULT_PORTAL;
    /** 学习通（超星）v8 */
    private static final String DEFAULT_CX = "https://v8.chaoxing.com/";
    /** 教务课表（学生课表 xskb，带周次和教室），登录后自动跳过去抓 */
    private static final String TIMETABLE_URL =
            "https://jwglqz.jsbc.edu.cn/jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do";

    private WebView web;
    private FileChooser fileChooser;
    private static final int REQ_FILE = 4102;
    /** 主 WebView 用的 client / chrome，门户弹出来的新窗口也复用它们 */
    private WebViewClient mainClient;
    private WebChromeClient mainChrome;
    /** 换 WebView（门户弹窗）时要用的父容器和布局参数 */
    private LinearLayout rootLayout;
    private LinearLayout.LayoutParams webLp;
    private TextView title;
    private TextView uaBtn;
    private ProgressBar bar;
    private String extractJs;
    private String hookJs;
    /** 门户大厅里的入口定位 / 点击反馈脚本（assets/www/tap.js） */
    private String tapJs;
    /** 报修表单自动填写（assets/www/repair.js） */
    private String repairJs;
    private String mode = "admin";
    private String modeLabel = "学校门户";
    private boolean desktopMode;
    /** 只在内存里待一会儿，填进学校表单后立刻清空 */
    private String loginUser = "";
    private String loginPass = "";
    private boolean submitted;
    private boolean autoMode;
    private boolean autoStarted;
    private boolean jumpedToTimetable;
    private boolean jumpedXskb;
    private boolean preparedTerm;
    private String prefillJson;
    private boolean prefilledRepair;
    private String weekMapJson;

    /** 逐周扫一遍课表：返回 {课程名: [周次...]}，用来补全每门课的真实周次 */
    private static final String SWEEP_JS =
            "(async function(){"
            + "function T(el){return (el.innerText||'').trim();}"
            + "function cn(s){var m={一:1,二:2,三:3,四:4,五:5,六:6,七:7,八:8,九:9,十:10};"
            + " if(/^十[一二三四五六七八九]$/.test(s)) return 10+m[s[1]];"
            + " if(s==='十') return 10;"
            + " if(/^[一二三四五六七八九]十$/.test(s)) return m[s[0]]*10;"
            + " if(/^[一二三四五六七八九]十[一二三四五六七八九]$/.test(s)) return m[s[0]]*10+m[s[2]];"
            + " return m[s]||0;}"
            + "var sel=null;"
            + "var all=document.querySelectorAll('select');"
            + "for(var i=0;i<all.length;i++){"
            + " var opts=[].slice.call(all[i].options).map(function(o){return o.text||'';});"
            + " if(opts.some(function(t){return /第[一二三四五六七八九十]+周/.test(t);})){ sel=all[i]; break; }"
            + "}"
            + "if(!sel) return '';"
            + "var map={};"
            + "var opts=[].slice.call(sel.options);"
            + "for(var k=0;k<opts.length;k++){"
            + " var mt=(opts[k].text||'').match(/第([一二三四五六七八九十]+)周/);"
            + " if(!mt) continue;"
            + " var wk=cn(mt[1]); if(!wk||wk>25) continue;"
            + " sel.selectedIndex=k;"
            + " sel.dispatchEvent(new Event('change',{bubbles:true}));"
            + " await new Promise(function(r){setTimeout(r,1000);});"
            + " var tds=document.querySelectorAll('td');"
            + " for(var t=0;t<tds.length;t++){"
            + "  var s=T(tds[t]); if(!s) continue;"
            + "  var lines=s.split('\\n');"
            + "  var nm=(lines[0]||'').trim();"
            + "  if(!nm||nm.length>20) continue;"
            + "  if(!map[nm]) map[nm]=[];"
            + "  if(map[nm].indexOf(wk)<0) map[nm].push(wk);"
            + " }"
            + "}"
            + "return JSON.stringify(map);})()";

    /** 已切到「全部」后，把每门课缺的周次用扫描结果补上 */
    private String mergeWeekMap(String json, String mapJson) {
        try {
            if (mapJson == null || mapJson.isEmpty() || "null".equals(mapJson)) return json;
            JSONObject map = new JSONObject(mapJson);
            if (map.length() == 0) return json;
            JSONObject root = new JSONObject(json);
            org.json.JSONArray courses = root.optJSONArray("courses");
            if (courses == null) return json;
            for (int i = 0; i < courses.length(); i++) {
                JSONObject c = courses.getJSONObject(i);
                org.json.JSONArray ranges = c.optJSONArray("ranges");
                if (ranges != null && ranges.length() > 0) continue;
                String name = c.optString("name", "");
                org.json.JSONArray weeks = map.optJSONArray(name);
                if (weeks == null || weeks.length() == 0) continue;
                int min = 99, max = 0;
                for (int w = 0; w < weeks.length(); w++) {
                    int v = weeks.getInt(w);
                    if (v < min) min = v;
                    if (v > max) max = v;
                }
                org.json.JSONArray r = new org.json.JSONArray();
                r.put(new org.json.JSONArray().put(min).put(max));
                c.put("ranges", r);
                c.put("weeks", new org.json.JSONArray().put(min).put(max));
            }
            return root.toString();
        } catch (Exception e) {
            return json;
        }
    }

    /** 把「周次」下拉切到「全部」 */
    private static final String PREPARE_JS =
            "(function(){"
            + "var ds=document.querySelectorAll('select');"
            + "for(var i=0;i<ds.length;i++){var s=ds[i];"
            + " for(var j=0;j<s.options.length;j++){var t=s.options[j].text||'';"
            + "  if(t.indexOf('全部')>=0){ if(s.selectedIndex!==j){ s.selectedIndex=j;"
            + "   s.dispatchEvent(new Event('change',{bubbles:true})); return 'set'; } return 'already'; }"
            + " }"
            + "}"
            + "return 'noselect';})()";
    private boolean clickedInHall;
    private int tapTries;
    private boolean triedOtherUA;
    private int clickTries;
    private int autoTries;
    private int autofillTries;
    private final android.os.Handler uiHandler = new android.os.Handler();

    /* ---- 坐标点击的状态 ---- */
    /** tap.js 已经注入到当前页 */
    private boolean tapJsReady;
    /** 正在找入口 / 试探 / 点，别叠加另一次 */
    private boolean tapBusy;
    /** 这一页量过换算比例了（页面缩放变了要重量） */
    private boolean tapCalibrated;
    /** 估出来的「设备像素 / CSS 像素」再乘这个修正系数 */
    private float tapCalK = 1f;
    /** 试探时用的候选系数下标 */
    private int tapStep;
    private float tapX;
    private float tapY;
    private String tapLabel = "";
    private String tapUrlBase = "";
    private int tapOpBase = -1;
    /** 「大厅里没找到入口」只提示一次，免得每页都弹 */
    private boolean warnedNoEntry;
    /** 同一个页面上的同一个入口最多点两次，防止门户原地刷新时来回点 */
    private final java.util.HashMap<String, Integer> tapSeen = new java.util.HashMap<String, Integer>();
    /** 这一页点了 3 下都没反应之后，同一页同一个入口就别再点了 */
    private String tapNote = "";
    /** 页面代号：换页 / 换 WebView 时加一，旧页面排下的定时器一看代号变了就收手 */
    private int pageGen;
    /** JS 直接 click 兜底的次数 */
    private int jsClickTries;
    /** 每步先试「JS 直接点」的次数（学工平台的 tab/卡片吃合成 click） */
    private int jsFirstTries;
    /** 自动流程走了多久（用来判断是不是卡住了） */
    private final long flowStartedAt = SystemClock.elapsedRealtime();
    /** 卡住之后是否已经交给用户手动 */
    private boolean handedOff;
    /** 空结果自动重试次数（用户无感，最多 2 次） */
    private int autoRetries;
    private boolean captchaAsking;
    /** 往右拨 tab 条的次数（宿舍服务 tab 可能被藏起来） */
    private int tabScrollTries;
    /** 连点几步了（门户 SPA 换路由不会触发 onPageFinished） */
    private final java.util.HashSet<String> netSeen = new java.util.HashSet<String>();
    private boolean dormJumped;
    private int navSteps;
    /** 报修/宿舍：按步骤推进（地址没变也允许放过） */
    private boolean stepMode;
    /** 报修类型的选择框只弹一次 */
    private boolean repairTypePicked;
    /** 抓课表时「周次」下拉的文字，写进日志方便定位 */
    private String lastZcText = "";
    /** 为了拿到带周次的课表，最多再跳几次「学期理论课表」 */
    private int theoryJumpTries;
    /** 课表已经抓过一次了（重载/兜底定时器可能重复触发） */
    private boolean timetableGrabbed;
    /** 逐周扫描的代号：JS 回调一直不来时超时兜底 */
    private int sweepGen;
    /** 当前页是一坨 JSON（登录失效之类），点它抓它都没意义 */
    private boolean jsonDeadEnd;

    /** 试探点击的候选换算系数（相对 baseK）；从大到小，落点越界时退一档 */
    private static final float[] PROBE_K = {1f, 0.5f, 0.25f, 2f};

    /** 门户大厅里各模式要点的入口，按优先级排（门户会自己生成 webvpn token 再跳转） */
    private static final String WANTS_ADMIN = "['我的课表','教务管理系统','学生课表信息']";
    private static final String WANTS_DORM = "['宿舍卫生','卫生检查','宿舍卫生检查','卫生','宿舍服务','学工服务平台']";
    private static final String WANTS_REPAIR = "['办事大厅','学工服务','宿舍报修','报修申请','报修']";

    /** 后台门户是给电脑做的，手机 UA 进去会拿到残缺的移动版；默认后台用桌面 UA */
    private static final String UA_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) mode = "admin";
        modeLabel = "admin".equals(mode) ? "学校门户"
                : ("cx".equals(mode) ? "学习通"
                : ("dorm".equals(mode) ? "宿舍卫生"
                : ("repair".equals(mode) ? "宿舍报修" : "融合服务平台")));
        // 门户桌面版才有「我的课表」卡片，默认桌面；抓不到会自动切手机版再试
        desktopMode = prefs().getBoolean("desktop_" + mode, !"cx".equals(mode));

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (url == null || url.trim().isEmpty()) {
            url = prefs().getString("url_" + mode, defUrl());
        }
        extractJs = readAsset("www/extract.js");
        hookJs = readAsset("www/hook.js");
        tapJs = readAsset("www/tap.js");
        repairJs = readAsset("www/repair.js");
        loginUser = getIntent().getStringExtra("user") == null ? "" : getIntent().getStringExtra("user");
        loginPass = getIntent().getStringExtra("pass") == null ? "" : getIntent().getStringExtra("pass");
        autoMode = getIntent().getBooleanExtra(EXTRA_AUTO, false);
        prefillJson = getIntent().getStringExtra(EXTRA_PREFILL);
        if (loginUser.isEmpty()) {
            String realm = "cx".equals(mode) ? Creds.CX : Creds.PORTAL;
            loginUser = Creds.user(this, realm);
            if (loginPass.isEmpty()) loginPass = Creds.pass(this, realm);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F4F4F7"));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(6), dp(8), dp(8), dp(8));
        toolbar.setBackgroundColor(Color.parseColor("#FFFFFF"));

        toolbar.addView(button("‹ 返回", 0xCC333333, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBack();
            }
        }));
        title = button(modeLabel, 0xFF17171B, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editUrl();
            }
        });
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(tp);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(title);
        uaBtn = button(desktopMode ? "手机" : "桌面", 0xCC333333, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                desktopMode = !desktopMode;
                prefs().edit().putBoolean("desktop_" + mode, desktopMode).apply();
                applyUA();
                uaBtn.setText(desktopMode ? "手机" : "桌面");
                web.reload();
            }
        });
        toolbar.addView(uaBtn);
        toolbar.addView(button("⟳", 0xCC333333, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                web.reload();
            }
        }));
        TextView grab = button("获取", 0xFFFFFFFF, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                grab();
            }
        });
        grab.setBackgroundColor(Color.parseColor("#16161A"));
        grab.setPadding(dp(12), dp(7), dp(12), dp(7));
        toolbar.addView(grab);
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        initNavTodo();
        web = new WebView(this);
        WebKit.tune(web, false);   // 缩放 / 视口 / 文件访问；UA 由 applyUA() 覆盖
        applyUA();
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        mainClient = new WebViewClient() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest req) {
                try {
                    String u = req.getUrl() == null ? "" : req.getUrl().toString();
                    if (u.contains("casb") && (u.contains("/api") || u.contains("service") || u.contains("app"))) {
                        if (netSeen.add(u)) RunLog.i("net " + u);
                        // 顺手把当前会话的 webvpn 前缀记下来（宿舍直跳要用）
                        try {
                            if ("dorm".equals(mode) && u.indexOf("/http/webvpn") > 0) {
                                int a = u.indexOf("/http/webvpn");
                                int b2 = u.indexOf("/", a + 6);
                                if (b2 > 0) {
                                    String pre = u.substring(0, b2 + 1);
                                    getSharedPreferences("tgu_dorm", MODE_PRIVATE).edit().putString("base", pre).apply();
                                }
                            }
                        } catch (Throwable ignored) { }
                    }
                } catch (Throwable ignored) { }
                return null;
            }
            @Override
            public void onPageStarted(WebView v, String u, android.graphics.Bitmap favicon) {
                // 门户用 window.open 打开业务系统（webvpn 那套流程要靠原页面继续跑完拿 cookie），
                // 所以不能把 window.open 改成当前页跳转；等新窗口有真内容了，把它换上来
                if (web != null && v != web && u != null && !u.startsWith("about:")) {
                    adoptPopup(v);
                }
            }

            @Override
            public void onPageFinished(WebView v, String u) {
            if ("dorm".equals(mode) && !dormJumped && tapJsReady) {
                String du = dormUrl();
                if (!du.isEmpty() && (u == null || u.indexOf("sswsapp") < 0)) {
                    dormJumped = true;
                    RunLog.i("dorm direct: " + shortUrl(du));
                    v.loadUrl(du);
                }
            }
                if (v != web) return;
            // 宿舍：用户在页面里手点进了「宿舍卫生」，就把那个地址记下来，下次直接跳
            try {
                if ("dorm".equals(mode) && u != null && u.indexOf("/http/webvpn") > 0) {
                    int i2 = u.indexOf("/http/webvpn");
                    int j2 = u.indexOf("/", i2 + 6);
                    String prefix = u.substring(0, j2 + 1);
                    getSharedPreferences("tgu_dorm", MODE_PRIVATE).edit().putString("base", prefix).apply();
                }
                if ("dorm".equals(mode) && u != null && u.indexOf("/xsfw/sys/") >= 0
                        && u.indexOf("index.do") < 0 && u.indexOf("/public/") < 0) {
                    getSharedPreferences("tgu_dorm", MODE_PRIVATE).edit().putString("url", u).apply();
                    RunLog.i("dorm url saved: " + shortUrl(u));
                    // 拿到当前会话的 webvpn 前缀后，直接跳宿舍卫生，不再靠点导航
                    if (!dormJumped) {
                        String du = dormUrl();
                        if (!du.isEmpty() && (u == null || u.indexOf("sswsapp") < 0)) {
                            dormJumped = true;
                            RunLog.i("dorm direct: " + shortUrl(du));
                            v.loadUrl(du);
                        }
                    }
                }
            } catch (Throwable ignored) { }
                pageGen++;
                if (title != null) title.setText(modeLabel + " · " + shortTitle(u));
                // 有的接口直接把 JSON 当页面显示（门户登录失效就是 {"flag1":2,"msgContent":"请先登录系统"}），
                // 这种页面没法点也没法抓，至少要把话说清楚
                checkJsonBody(v);
                // 单页应用的数据在接口里，页面加载完后挂钩子旁听本页请求
                if (hookJs != null && !hookJs.isEmpty()) v.evaluateJavascript(hookJs, null);
                // 入口定位 / 点击反馈 + 接管 window.open（卡片就是用它打开教务的）
                injectTap(v);
                WebKit.relaxViewport(v);
                if (autoMode) checkCaptcha(v);
                tapJsReady = true;
                tapBusy = false;
                tapCalibrated = false;
                tapCalK = 1f;
                tapStep = 0;
                tapTries = 0;
                tapOpBase = -1;

                if (autoMode) setProgress(40, "正在打开页面");
                boolean isLoginPage = u != null && u.contains("authserver/login");
                if (isLoginPage) {
                    autofillOnce();
                    return;
                }

                // 学习通：登录后如果页面上有成绩表/作业表就顺手抽一次，结果写日志（成绩主要在这里，不在正方）
                if ("cx".equals(mode) && u != null && (u.contains("chaoxing") || u.contains("fanya"))
                        && !cxGrabbed) {
                    cxGrabbed = true;
                    v.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (web == null) return;
                            web.evaluateJavascript(extractJs, new android.webkit.ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    String json = unwrap(value);
                                    int ns = 0, nh = 0;
                                    try {
                                        JSONObject o = new JSONObject(json);
                                        JSONArray a = o.optJSONArray("scores");
                                        JSONArray b = o.optJSONArray("homework");
                                        ns = a == null ? 0 : a.length();
                                        nh = b == null ? 0 : b.length();
                                    } catch (Exception ignored) { }
                                    android.util.Log.i("tgu", "cx url=" + shortUrl(web.getUrl())
                                            + " scores=" + ns + " homework=" + nh);
                                }
                            });
                        }
                    }, 2500);
                }

                // 学习页：进到正方后直接去「成绩查询」，把成绩表抓下来（考试安排同理再跳一次）
                if (autoMode && "study".equals(mode) && u != null && u.contains("/jsxsd/")) {
                    if (!u.contains("/kscj/")) {
                        jumpToScores();
                    } else {
                        grabScores();
                    }
                    return;
                }

                // 已经进到正方：个人中心默认只显示“本周课表”，没有周次区间。
                // 换成「培养管理 → 学期理论课表」那张总表（xskb_list），才有 6-18(周) 这种数据。
                if (autoMode && "admin".equals(mode) && u != null
                        && u.contains("/jsxsd/") && !u.contains("xskb_list.do") && !jumpedXskb) {
                    jumpedXskb = true;
                    String prefix = u.substring(0, u.indexOf("/jsxsd/"));
                    progressMsg("切到「学期理论课表」抓全部周次");
                    v.loadUrl(prefix + "/jsxsd/xskb/xskb_list.do");
                    return;
                }

                // 学期理论课表：单元格里本来就带「6-18(周)」，所以先直接抓，抓不到周次才去逐周扫。
                // 注意这页几个 select 的 onchange 都是 Form1.submit()，切周次等于整页重载，
                // 以前「先切全部再逐周扫」会被这次重载打断，最后什么都抓不到。
                if (autoMode && u != null && u.contains("xskb_list")) {
                    if (!preparedTerm) {
                        preparedTerm = true;
                        v.evaluateJavascript(PREPARE_JS, new android.webkit.ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                String r = unwrap(value);
                                if (r != null && r.startsWith("already")) {
                                    grabTimetable();          // 已经是「(全部)」，直接抓
                                } else {
                                    progressMsg("已切到「全部」周次，等页面重载");
                                    uiHandler.postDelayed(new Runnable() {
                                        @Override
                                        public void run() {
                                            grabTimetable();      // 万一没触发重载，4 秒后照样抓
                                        }
                                    }, 4000);
                                }
                            }
                        });
                        // 切周次会触发提交，回调可能来不及回来：重载后的 onPageFinished 会再进来
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                grabTimetable();
                            }
                        }, 6000);
                        return;
                    }
                    grabTimetable();
                    return;
                }

                // 报修：直达模式。只有 H5 真带了预填内容时才帮它写进去，其它什么都不做
                //（以前这里会注入自动填 + 弹「选报修类型」，现在改成让用户在门户的树里自己选）
                if ("repair".equals(mode) && !prefilledRepair
                        && prefillJson != null && !prefillJson.isEmpty()) {
                    prefilledRepair = true;
                    final String pj = prefillJson;
                    uiHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (web == null) return;
                            injectRepairFill(pj);
                            progressMsg("报修信息已自动填入，检查后点提交");
                            uiHandler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    reportRepairPicked();
                                }
                            }, 2600);
                        }
                    }, 3000);
                }

                // 每一页加载完都重新尝试：大厅是 SPA，页面可能分几次渲染
                if (autoMode) {
                    clickTries = 0;
                    autoClickEntry();
                    // 报修是表单页，没有数据可抓，自动跳过去就停
                    if (!"repair".equals(mode)) scheduleAutoGrab();
                }
            }
        };
        web.setWebViewClient(mainClient);
        // 门户常用 window.open 打开业务系统：这里给它们开真窗口，再换上来看
        web.getSettings().setSupportMultipleWindows(true);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(true);
        mainChrome = new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb,
                                             FileChooserParams params) {
                if (fileChooser == null) fileChooser = new FileChooser(WebLoginActivity.this, REQ_FILE);
                return fileChooser.show(params, cb);
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                          android.os.Message resultMsg) {
                WebView tmp = newPopup();
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }
        };
        web.setWebChromeClient(mainChrome);

        rootLayout = root;
        webLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(web, webLp);

        setContentView(root);
        if (autoMode) {
            // 进度面板只是装饰，任何异常都不能把获取打断
            try {
                showProgress("repair".equals(mode) ? "正在打开报修"
                        : ("dorm".equals(mode) ? "正在获取宿舍卫生" : "正在获取课表"));
                setProgress(12, "正在登录门户");
            } catch (Throwable t) {
                android.util.Log.w("tgu", "progress overlay failed: " + t);
                progressOverlay = null;
            }
        }
        web.loadUrl(url);
    }

    /** 门户 window.open 出来的窗口：配置和主 WebView 一致，事件走同一个 client */
    private WebView newPopup() {
        WebView tmp = new WebView(this);
        WebSettings ts = tmp.getSettings();
        ts.setJavaScriptEnabled(true);
        ts.setDomStorageEnabled(true);
        ts.setDatabaseEnabled(true);
        ts.setSupportZoom(true);
        ts.setBuiltInZoomControls(true);
        ts.setDisplayZoomControls(false);
        ts.setTextZoom(100);
        ts.setSupportMultipleWindows(true);
        ts.setJavaScriptCanOpenWindowsAutomatically(true);
        if (web != null) {
            WebSettings ms = web.getSettings();
            try {
                ts.setUserAgentString(ms.getUserAgentString());
                ts.setUseWideViewPort(desktopMode);
                ts.setLoadWithOverviewMode(desktopMode);
            } catch (Throwable ignored) { }
        }
        try { CookieManager.getInstance().setAcceptThirdPartyCookies(tmp, true); } catch (Throwable ignored) { }
        tmp.setWebViewClient(mainClient);
        tmp.setWebChromeClient(mainChrome);
        return tmp;
    }

    /** 把门户弹出来的窗口换到界面位置上，旧的收掉 */
    private void adoptPopup(WebView v) {
        if (v == null || v == web || rootLayout == null) return;
        pageGen++;
        WebView old = web;
        try { if (old != null) rootLayout.removeView(old); } catch (Throwable ignored) { }
        web = v;
        try { rootLayout.addView(web, webLp); } catch (Throwable ignored) { }
        if (old != null && old != v) {
            try {
                old.stopLoading();
                old.loadUrl("about:blank");
                old.destroy();
            } catch (Throwable ignored) { }
        }
        // 新窗口是新页面：入口定位、抓取都从头来
        clickTries = 0;
        tapBusy = false;
        tapJsReady = false;
        tapCalibrated = false;
        tapCalK = 1f;
        tapTries = 0;
        autoStarted = false;
        autoTries = 0;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private TextView button(String text, int color, View.OnClickListener l) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(color);
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        tv.setOnClickListener(l);
        return tv;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String shortTitle(String url) {
        try {
            String host = android.net.Uri.parse(url).getHost();
            return host == null ? "教务系统" : host;
        } catch (Exception e) {
            return "教务系统";
        }
    }

    private void onBack() {
        if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    @Override
    public void onBackPressed() {
        onBack();
    }

    private String defUrl() {
        // 宿舍：之前手点进过「宿舍卫生」就直接去那个地址，省得再走一遍导航
        if ("dorm".equals(mode)) {
            String saved = getSharedPreferences("tgu_dorm", MODE_PRIVATE).getString("url", "");
            if (saved != null && saved.indexOf("/xsfw/sys/") >= 0) return saved;
        }
        if ("cx".equals(mode)) return DEFAULT_CX;
        if ("admin".equals(mode) || "dorm".equals(mode) || "repair".equals(mode)) return DEFAULT_PORTAL;
        return DEFAULT_EHALL;
    }

    /** 宿舍卫生：用户给的真实入口（生活服务 sswsapp 的 hash 路由） */
    private static final String DORM_PATH = "/xsfw/sys/sswsapp/*default/index.do#/dorm_health_student";


    /** 用当前门户前缀拼出宿舍卫生地址；没有前缀就先回门户拿一次 */
    private String dormUrl() {
        try {
            String base = getSharedPreferences("tgu_dorm", MODE_PRIVATE).getString("base", "");
            if (base != null && base.contains("/http/webvpn")) {
                if (!base.endsWith("/")) base = base + "/";
                String u = base + "xsfw/sys/sswsapp/*default/index.do#/dorm_health_student";
                while (u.contains("//xsfw/")) u = u.replace("//xsfw/", "/xsfw/");
                RunLog.i("dorm direct url: " + u);
                return u;
            }
        } catch (Throwable ignored) { }
        return "";   // 没有本会话前缀就先回门户，抓到前缀后再跳
    }
    /** 桌面 UA 让后台门户按 PC 版渲染（它本来就不是给手机做的） */
    private void applyUA() {
        WebSettings s = web.getSettings();
        if (desktopMode) {
            s.setUserAgentString(UA_DESKTOP);
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(true);
        } else {
            s.setUserAgentString(null);
            s.setUseWideViewPort(false);
            s.setLoadWithOverviewMode(false);
        }
        s.setTextZoom(100);
    }

    /** 长按标题可以改地址（WebVPN 的链接经常带一次性 token） */
    private void editUrl() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(prefs().getString("url_" + mode, defUrl()));
        input.setSelection(input.getText().length());
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);

        new AlertDialog.Builder(this)
                .setTitle(modeLabel + " 地址")
                .setMessage("把「" + modeLabel + "」的完整链接粘进来（带 webvpn 的那条）。")
                .setView(input)
                .setPositiveButton("打开", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String u = input.getText().toString().trim();
                        if (u.isEmpty()) return;
                        if (!u.startsWith("http")) u = "https://" + u;
                        prefs().edit().putString("url_" + mode, u).apply();
                        web.loadUrl(u);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void grab() {
        if (extractJs == null || extractJs.isEmpty()) {
            progressMsg("缺少解析脚本");
            return;
        }
        progressMsg("正在识别…");
        // 记住这次能用的页面地址（SPA 的 hash 路由会变），下次直接开到这一页
        try {
            String cur = web.getUrl();
            if (cur != null && cur.startsWith("http")) {
                prefs().edit().putString("url_" + mode, cur).apply();
            }
        } catch (Exception ignored) { }
        web.evaluateJavascript(extractJs, new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                onExtracted(value);
            }
        });
    }

    /**
     * 在「学期理论课表」页直接抓：单元格里已经带周次区间，抓到了就收工。
     *
     * 但必须先确认「这页是不是全部周次」：个人中心那张「本周课表」也有课程，
     * 格子却没写周次——抓回来会变成「只有本周有课、而且被当成 1-18 周」，
     * 正是「本期课程对了但未来课程没有、周次还乱」的原因。所以：
     *   · 大部分课程没有周次区间 → 不当成功，跳到学期理论课表重来；
     *   · 真跳不过去才逐周扫（那一步会触发整页重载，只作兜底）。
     */
    private void grabTimetable() {
        if (web == null || timetableGrabbed) return;
        setProgress(72, "正在解析课表");
        timetableGrabbed = true;
        final int gen = pageGen;
        // 先看一眼「周次」下拉当前是什么，日志里有它就能判断抓的是不是全部周次
        web.evaluateJavascript("(function(){var ss=document.querySelectorAll('select');"
                + "for(var i=0;i<ss.length;i++){var s=ss[i];if(!s.options||!s.options.length)continue;"
                + "var hasAll=false;for(var j=0;j<s.options.length;j++){"
                + " if(String(s.options[j].text||'').indexOf('全部')>=0){hasAll=true;break;}}"
                + "if(!hasAll)continue;var o=s.options[s.selectedIndex];"
                + "return o?String(o.text||'').trim():'';}return '';})()",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String zv) {
                        if (web == null || gen != pageGen) { timetableGrabbed = false; return; }
                        lastZcText = unwrap(zv);
                        web.evaluateJavascript(extractJs, new android.webkit.ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                onTimetableExtracted(gen, unwrap(value));
                            }
                        });
                    }
                });
    }

    private void onTimetableExtracted(int gen, String json) {
        if (web == null) return;
        if (gen != pageGen) { timetableGrabbed = false; return; }
        int[] c = countCourses(json);
        android.util.Log.i("tgu", "tt url=" + shortUrl(web.getUrl())
                + " courses=" + c[0] + " withRange=" + c[1] + " zc=" + lastZcText);
        if (c[0] == 0) {
            timetableGrabbed = false;
            jumpToTheoryTable("这页没有课表");
            return;
        }
        // 少于一半的课带周次 → 抓的是「本周课表」那种页，不能就这么同步
        if (c[1] * 2 < c[0]) {
            timetableGrabbed = false;
            jumpToTheoryTable("这页没写周次（" + c[1] + "/" + c[0] + "）");
            return;
        }
        finishWith(json);
    }

    /** 数一下 courses 数量，以及其中带周次区间的数量 */
    private int[] countCourses(String json) {
        int total = 0, withRange = 0;
        try {
            JSONArray cs = new JSONObject(json).optJSONArray("courses");
            if (cs != null) {
                total = cs.length();
                for (int i = 0; i < cs.length(); i++) {
                    JSONArray r = cs.getJSONObject(i).optJSONArray("ranges");
                    if (r != null && r.length() > 0) withRange++;
                }
            }
        } catch (Exception ignored) { }
        return new int[]{total, withRange};
    }

    /** 跳到「学期理论课表」；已经在这页还跳，就退回逐周扫 */
    /** 学习页：切到正方「成绩查询」 */
    private boolean jumpedScores;
    private boolean scoresGrabbed;
    /** 学习通页面是否已经抽过一次 */
    private boolean cxGrabbed;

    private void jumpToScores() {
        if (web == null || jumpedScores) return;
        String u = web.getUrl() == null ? "" : web.getUrl();
        int at = u.indexOf("/jsxsd/");
        if (at < 0) return;
        jumpedScores = true;
        web.loadUrl(u.substring(0, at) + "/jsxsd/kscj/cjcx_list");
    }

    /** 抓成绩：直接复用 extract.js（它里面有 parseScores），只把 scores 数出来写日志 */
    private void grabScores() {
        if (web == null || scoresGrabbed) return;
        scoresGrabbed = true;
        final int gen = pageGen;
        web.evaluateJavascript(extractJs, new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (web == null) return;
                if (gen != pageGen) { scoresGrabbed = false; return; }
                String json = unwrap(value);
                int n = 0;
                try {
                    JSONObject o = new JSONObject(json);
                    JSONArray a = o.optJSONArray("scores");
                    n = a == null ? 0 : a.length();
                } catch (Exception ignored) { }
                android.util.Log.i("tgu", "scores url=" + shortUrl(web.getUrl()) + " n=" + n);
                if (n == 0) {
                    scoresGrabbed = false;
                    progressMsg("这页没有成绩表，先留在教务里手动看一眼");
                    return;
                }
                finishWith(json);
            }
        });
    }
    private void jumpToTheoryTable(String why) {
        if (web == null) return;
        String u = web.getUrl() == null ? "" : web.getUrl();
        if (theoryJumpTries >= 2) {
            progressMsg(why + "，逐周扫一遍");
            sweepWeeks();
            return;
        }
        int at = u.indexOf("/jsxsd/");
        if (at < 0) {
            progressMsg(why + "，没找到教务入口，请手动进「学期理论课表」");
            return;
        }
        theoryJumpTries++;
        String prefix = u.substring(0, at);
        progressMsg(why + "，切到「学期理论课表」重新抓");
        preparedTerm = false;       // 新页面上再确认一次「(全部)」
        jumpedXskb = true;
        web.loadUrl(prefix + "/jsxsd/xskb/xskb_list.do");
    }

    private String shortUrl(String u) {
        if (u == null) return "";
        int q = u.indexOf('?');
        String s = q > 0 ? u.substring(0, q) : u;
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    private boolean hasWeekRanges(String json) {
        return countCourses(json)[1] > 0;
    }

    /** 逐周扫一遍（补全每门课的真实周次），扫完再正式抓 */    private void sweepWeeks() {
        if (web == null) { scheduleAutoGrab2(); return; }
        // 先把课表滚到屏幕中央、并整体缩放适配宽度，省得用户自己拖
        web.evaluateJavascript(
                "(function(){try{"
                + "var t=document.querySelector('table');if(t){t.scrollIntoView({block:'center'});}"
                + "var w=document.documentElement.scrollWidth||0, vw=window.innerWidth||360;"
                + "if(w>vw*1.15){document.documentElement.style.zoom=(vw/w*0.98).toFixed(3);}"
                + "}catch(e){}})()", null);
        progressMsg("正在逐周核对课表…");
        // 切「周次」下拉有两种实现：页面自己刷新表格，或者整页提交重载。
        // 后者会让下面这个 JS 连同页面一起消失、回调永远不来——加一道超时，别把整个流程卡死在这儿。
        final int gen = ++sweepGen;
        web.evaluateJavascript(SWEEP_JS, new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (gen != sweepGen) return;
                weekMapJson = unwrap(value);
                sweepGen++;
                scheduleAutoGrab2();
            }
        });
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (gen != sweepGen) return;   // 回调已经回来了
                sweepGen++;
                weekMapJson = null;            // 没扫到：按页面自带的周次来
                progressMsg("周次没扫完（切周次像整页刷新），直接抓当前页");
                scheduleAutoGrab2();
            }
        }, 15000);
    }


    /* ================= 获取进度（对齐开源 FetchProgressScreen：图标 + 标题 + 细进度条 + 日志卡） ================= */

    private static final int SAGE_BG = 0xFFF6F8F1;
    private static final int CARD_WHITE = 0xFFFFFFFF;
    private static final int INK_DARK = 0xFF1B211C;
    private static final int INK_MID = 0xFF6E7A6B;
    private static final int BRAND_GREEN = 0xFF3E7C4B;
    private static final int BRAND_SOFT = 0xFFE6EFE3;
    private static final int TRACK = 0xFFE8ECDF;
    private static final int DANGER = 0xFFD64545;
    private static final int DANGER_SOFT = 0xFFFDECEC;

    private View progressOverlay;
    private TextView progressIcon;
    private TextView progressTitle;
    private TextView progressSub;
    private TextView progressLog;
    private TextView progressPct;
    private android.widget.ProgressBar progressBar;
    private android.widget.ScrollView progressScroll;
    private android.widget.ProgressBar progressSpin;
    private LinearLayout progressActions;
    private LinearLayout progressCard;
    private int progressTarget;
    private int progressShown;
    private boolean progressFailed;
    private final java.util.ArrayList<String> logLines = new java.util.ArrayList<String>();
    private final android.os.Handler progressHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (progressOverlay == null) return;
            if (progressShown < progressTarget) {
                // 慢慢追上去，看起来一直在前进
                int step = Math.max(1, (progressTarget - progressShown) / 12);
                progressShown = Math.min(progressTarget, progressShown + step);
                progressBar.setProgress(progressShown);
                progressHandler.postDelayed(this, 90);
            } else {
                progressHandler.postDelayed(this, 240);
            }
        }
    };

    private void showProgress(String title) {
        if (progressOverlay != null) {
            progressTitle.setText(title);
            return;
        }
        progressFailed = false;
        logLines.clear();

        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackgroundColor(SAGE_BG);
        wrap.setClickable(true);
        wrap.setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        progressCard = new LinearLayout(this);
        progressCard.setOrientation(LinearLayout.VERTICAL);
        progressCard.setGravity(Gravity.CENTER_HORIZONTAL);
        progressCard.setPadding(dp(24), dp(24), dp(24), dp(24));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(CARD_WHITE);
        progressCard.setBackground(bg);

        // 顶部圆形图标（56dp，浅绿底，绿色图标）
        progressIcon = new TextView(this);
        progressIcon.setText("⬇");
        progressIcon.setTextSize(26);
        progressIcon.setTextColor(BRAND_GREEN);
        progressIcon.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable cir = new android.graphics.drawable.GradientDrawable();
        cir.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        cir.setColor(BRAND_SOFT);
        progressIcon.setBackground(cir);
        progressCard.addView(progressIcon, new LinearLayout.LayoutParams(dp(56), dp(56)));

        progressTitle = new TextView(this);
        progressTitle.setText(title);
        progressTitle.setTextColor(INK_DARK);
        progressTitle.setTextSize(20);
        progressTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        progressTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(14);
        progressCard.addView(progressTitle, tlp);

        progressSub = new TextView(this);
        progressSub.setText("正在从系统同步最新数据，请稍候");
        progressSub.setTextColor(INK_MID);
        progressSub.setTextSize(13);
        progressSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        progressCard.addView(progressSub, slp);

        // 细进度条（4dp，绿色，浅绿轨道）
        progressBar = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal) {
            @Override
            public synchronized void setProgress(int p) {
                super.setProgress(p);
                progressShown = p;
                if (progressPct != null) progressPct.setText(p + "%");
            }
        };
        progressBar.setMax(100);
        progressBar.setProgress(0);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{
                        roundRect(TRACK, dp(3)),
                        clipWrap(roundRect(BRAND_GREEN, dp(3)))
                });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        progressBar.setProgressDrawable(ld);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        blp.topMargin = dp(18);
        progressCard.addView(progressBar, blp);

        progressPct = new TextView(this);
        progressPct.setTextColor(BRAND_GREEN);
        progressPct.setTextSize(11.5f);
        progressPct.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(8);
        progressCard.addView(progressPct, plp);

        // 日志卡：132dp，等宽小字，只留最近 8 行，最新一行加粗
        progressLog = new TextView(this);
        progressLog.setTextColor(INK_MID);
        progressLog.setTextSize(11);
        progressLog.setLineSpacing(dp(3), 1f);
        progressLog.setTypeface(android.graphics.Typeface.MONOSPACE);
        progressLog.setPadding(dp(12), dp(10), dp(12), dp(10));
        progressLog.setBackground(roundRect(SAGE_BG, dp(14)));

        progressScroll = new android.widget.ScrollView(this);
        progressScroll.addView(progressLog);
        LinearLayout.LayoutParams loglp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(132));
        loglp.topMargin = dp(14);
        progressCard.addView(progressScroll, loglp);

        // 底部：转圈（loading）/ 两个按钮（失败）
        progressSpin = new android.widget.ProgressBar(this);
        progressSpin.setIndeterminate(true);
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(dp(22), dp(22));
        splp.topMargin = dp(16);
        progressCard.addView(progressSpin, splp);

        progressActions = new LinearLayout(this);
        progressActions.setOrientation(LinearLayout.HORIZONTAL);
        progressActions.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(18);
        progressCard.addView(progressActions, alp);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.min((int) (screenW * 0.92f), dp(420));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        wrap.addView(progressCard, clp);

        ViewGroup content = findViewById(android.R.id.content);
        content.addView(wrap, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        progressOverlay = wrap;
        progressShown = 0;
        progressTarget = 0;
        progressHandler.post(progressTicker);
        setProgress(8, "启动获取引擎");
    }

    /** 失败态：图标变红、进度条变红、底部换成「跳过进入 / 重试」 */
    private void progressFailed(final String reason) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (progressOverlay == null) return;
                progressFailed = true;
                progressTitle.setText("获取失败");
                progressSub.setText(reason == null || reason.isEmpty()
                        ? "请检查网络与账号密码后重试" : reason);
                android.graphics.drawable.GradientDrawable bg =
                        (android.graphics.drawable.GradientDrawable) progressIcon.getBackground();
                bg.setColor(DANGER_SOFT);
                progressIcon.setTextColor(DANGER);
                progressIcon.setText("!");
                android.graphics.drawable.LayerDrawable ldF = new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{
                                roundRect(TRACK, dp(3)),
                                clipWrap(roundRect(DANGER, dp(3)))
                        });
                ldF.setId(0, android.R.id.background);
                ldF.setId(1, android.R.id.progress);
                progressBar.setProgressDrawable(ldF);
                progressBar.setProgress(100);
                progressPct.setText("100%");
                progressSpin.setVisibility(View.GONE);
                progressActions.removeAllViews();
                progressActions.setVisibility(View.VISIBLE);

                TextView skip = new TextView(WebLoginActivity.this);
                skip.setText("跳过进入");
                skip.setTextSize(14);
                skip.setGravity(Gravity.CENTER);
                skip.setTextColor(INK_MID);
                skip.setPadding(0, dp(13), 0, dp(13));
                android.graphics.drawable.GradientDrawable sb = new android.graphics.drawable.GradientDrawable();
                sb.setCornerRadius(dp(14));
                sb.setStroke(dp(1), 0xFFDCE3D6);
                sb.setColor(0x00FFFFFF);
                skip.setBackground(sb);
                skip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) { hideProgress(); finish(); }
                });
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp1.rightMargin = dp(12);
                progressActions.addView(skip, lp1);

                TextView retry = new TextView(WebLoginActivity.this);
                retry.setText("重试");
                retry.setTextSize(14);
                retry.setGravity(Gravity.CENTER);
                retry.setTextColor(0xFFFFFFFF);
                retry.setPadding(0, dp(13), 0, dp(13));
                android.graphics.drawable.GradientDrawable rb = new android.graphics.drawable.GradientDrawable();
                rb.setCornerRadius(dp(14));
                rb.setColor(BRAND_GREEN);
                retry.setBackground(rb);
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        progressFailed = false;
                        progressTarget = 0;
                        progressBar.setProgress(0);
                        progressTitle.setText("正在获取");
                        progressSub.setText("正在从系统同步最新数据，请稍候");
                        android.graphics.drawable.GradientDrawable bg2 =
                                (android.graphics.drawable.GradientDrawable) progressIcon.getBackground();
                        bg2.setColor(BRAND_SOFT);
                        progressIcon.setTextColor(BRAND_GREEN);
                        progressIcon.setText("⬇");
                        progressActions.setVisibility(View.GONE);
                        progressSpin.setVisibility(View.VISIBLE);
                        autoRetries = 0;
                        handedOff = false;
                        if (web != null) web.reload();
                        scheduleAutoGrab();
                    }
                });
                progressActions.addView(retry, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
        });
    }

    private android.graphics.drawable.GradientDrawable roundRect(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private android.graphics.drawable.Drawable clipWrap(android.graphics.drawable.Drawable inner) {
        android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
                inner, Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        return clip;
    }

    /** 更新百分比（进度条会自己慢慢追上去） */
    private void setProgress(final int pct, final String label) {
        progressTarget = Math.max(progressTarget, Math.max(0, Math.min(100, pct)));
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (progressOverlay == null) return;
                if (progressFailed) return;
                progressPct.setText(progressTarget + "%");
                if (label != null && !label.isEmpty()) {
                    progressSub.setText(label);
                    logProgress(label);
                }
            }
        });
    }

    /** 往日志区追加一行（只留最近 8 行，最新一行加粗） */
    private void logProgress(final String msg) {
        if (msg == null || msg.isEmpty()) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (progressLog == null) return;
                String t = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA)
                        .format(new java.util.Date());
                logLines.add(t + "  " + progressTarget + "%  " + msg);
                while (logLines.size() > 8) logLines.remove(0);
                android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
                for (int i = 0; i < logLines.size(); i++) {
                    boolean last = i == logLines.size() - 1;
                    int start = sb.length();
                    sb.append(logLines.get(i));
                    if (last) {
                        sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                                start, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new android.text.style.ForegroundColorSpan(INK_DARK),
                                start, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    if (!last) sb.append('\n');
                }
                progressLog.setText(sb);
                progressScroll.post(new Runnable() {
                    @Override
                    public void run() {
                        if (progressScroll != null) progressScroll.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
        });
    }

    /** 有进度面板时写进日志，没有时才用 toast */
    private void progressMsg(String msg) {
        if (progressOverlay != null) {
            logProgress(msg);
        } else {
            Toast.makeText(this, msg == null ? "" : msg, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (fileChooser != null && fileChooser.onResult(requestCode, resultCode, data)) return;
    }
    private void hideProgress() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                progressHandler.removeCallbacks(progressTicker);
                if (progressOverlay == null) return;
                ViewGroup parent = (ViewGroup) progressOverlay.getParent();
                if (parent != null) parent.removeView(progressOverlay);
                progressOverlay = null;
                progressFailed = false;
                logLines.clear();
            }
        });
    }

    private void finishWith(String json) {
        setProgress(100, "完成");
        hideProgress();
        json = mergeWeekMap(json, weekMapJson);
        try {
            JSONObject o = new JSONObject(json);
            JSONArray c = o.optJSONArray("courses");
            JSONArray d = o.optJSONArray("dorm");
            int withRange = 0;
            if (c != null) {
                for (int i = 0; i < c.length(); i++) {
                    JSONArray r = c.getJSONObject(i).optJSONArray("ranges");
                    if (r != null && r.length() > 0) withRange++;
                }
            }
            RunLog.i("finish courses=" + (c == null ? 0 : c.length())
                    + " withRange=" + withRange + " dorm=" + (d == null ? 0 : d.length()));
            // 全是单周课 → 抓的是「本周课表」，未来周次不全，去跳学期理论课表
            try {
                int oneWeek = 0;
                if (c != null) for (int i = 0; i < c.length(); i++) {
                    if (c.getJSONObject(i).optBoolean("oneWeek", false)) oneWeek++;
                }
                if (c != null && c.length() >= 3 && oneWeek * 2 > c.length()) {
                    timetableGrabbed = false;
                    jumpToTheoryTable("这页只有本周的课（" + oneWeek + "/" + c.length() + "）");
                    return;
                }
            } catch (Throwable ignored) { }
            try {
                Object dump = o.opt("ttDump");
                if (dump != null) RunLog.i("ttdump " + dump.toString());
                RunLog.i("ttsimple n=" + o.optInt("simpleN", -99) + " err=" + o.optString("simpleErr", ""));
            } catch (Throwable ignored) { }
            try {
                JSONArray cc2 = o.optJSONArray("courses");
                if (cc2 != null) for (int i = 0; i < Math.min(cc2.length(), 40); i++) {
                    JSONObject it = cc2.optJSONObject(i);
                    if (it != null) RunLog.i("ttcourse " + it.optString("name") + " day=" + it.optInt("day")
                            + " s=" + it.optInt("start") + " e=" + it.optInt("end") + " src=" + it.optString("source")
                            + " wk=" + it.optJSONArray("ranges") + " room=" + it.optString("room"));
                }
            } catch (Throwable ignored) { }
        } catch (Exception ignored) { }

        // 一个都没抓到：自动重试（不用用户管），最多 2 次
        int gotCourses = 0, gotDorm = 0;
        try {
            JSONObject oo = new JSONObject(json);
            JSONArray cc = oo.optJSONArray("courses");
            JSONArray dd = oo.optJSONArray("dorm");
            gotCourses = cc == null ? 0 : cc.length();
            gotDorm = dd == null ? 0 : dd.length();
        } catch (Exception ignored) { }
        if (autoMode && gotCourses == 0 && gotDorm == 0
                && (("dorm".equals(mode) && autoRetries < 10) || autoRetries < 2)) {
            // 宿舍页是 SPA：数据在 XHR 回来之后才渲染，先多等几轮再判失败
            autoRetries++;
            RunLog.i("dorm wait rows " + autoRetries);
            setProgress(45 + Math.min(40, autoRetries * 4), "等页面把数据渲染出来…");
            uiHandler.postDelayed(new Runnable() {
                @Override public void run() { autoGrabOnce(); }
            }, 1600);
            return;
        }
        // 宿舍等满了还没数据：给失败态，别一直转圈
        if ("dorm".equals(mode) && gotDorm == 0) {
            progressFailed("没抓到宿舍卫生数据：点重试，或点「跳过进入」自己点一下宿舍卫生");
            return;
        }

        // 把页面自己发过的接口地址写进日志（以后要改成「直连接口」时用得上）
        try {
            JSONArray caps = new JSONObject(json).optJSONArray("caps");
            for (int i = 0; caps != null && i < caps.length() && i < 6; i++) {
                JSONObject cap = caps.optJSONObject(i);
                if (cap != null) android.util.Log.i("tgu", "cap " + shortUrl(cap.optString("u", "")));
            }
        } catch (Throwable ignored) { }

        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, json);
        setResult(RESULT_OK, data);
        finish();
    }

    /** 自动抓取：每 2.5 秒试一次，最多 8 次；抓到东西就回传，最后一次仍为空也回传（交给 H5 提示） */
    private void scheduleAutoGrab() {
        if (!autoMode || autoStarted) return;
        autoStarted = true;
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                autoGrabOnce();
            }
        }, 2500);
    }

    private void autoGrabOnce() {
        if (captchaHandling) {   // 正在处理验证码，别让抓取流程重载页面
            if (web == null || isFinishing()) return;
            web.postDelayed(new Runnable() { @Override public void run() { autoGrabOnce(); } }, 3000);
            return;
        }
        if (isFinishing() || web == null) return;
        autoTries++;
        // 宿舍/报修交给手动之后还要继续轮询，轮询次数给大一点
        final int autoCap = ("dorm".equals(mode) || "repair".equals(mode)) ? 150 : 40;
        final boolean last = autoTries >= autoCap;
        if (autoTries == 1) { progressMsg("正在获取最新数据…"); RunLog.i("auto grab start mode=" + mode); }
        web.evaluateJavascript(extractJs, new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                String json = unwrap(value);
                boolean hasData = false, onLogin = false;
                int courseN = 0, withRange = 0;
                try {
                    JSONObject o = new JSONObject(json);
                    JSONArray cs = o.optJSONArray("courses");
                    courseN = cs == null ? 0 : cs.length();
                    if (cs != null) {
                        for (int i = 0; i < cs.length(); i++) {
                            JSONArray r = cs.getJSONObject(i).optJSONArray("ranges");
                            if (r != null && r.length() > 0) withRange++;
                        }
                    }
                    // 只有真正的数据才算成功；只拿到用户名不算（那可能只是壳子渲染了一半）
                    hasData = courseN > 0
                            || (o.optJSONArray("dorm") != null && o.optJSONArray("dorm").length() > 0)
                            || (o.optJSONArray("scores") != null && o.optJSONArray("scores").length() > 0)
                            || (o.optJSONArray("homework") != null && o.optJSONArray("homework").length() > 0);

                    String raw = o.optString("raw", "");
                    String ttl = o.optString("title", "");
                    onLogin = raw.contains("统一身份认证") || raw.contains("账号登录")
                            || ttl.contains("统一身份认证");
                } catch (Exception ignored) { }

                // 有课但几乎都没周次：这是「本周课表」那类页，同步进去会变成「所有周都有、未来课没有」，
                // 宁可不同步，先去学期理论课表拿带周次的那张
                boolean weak = courseN > 0 && withRange * 2 < courseN;
                if (weak) {
                    android.util.Log.i("tgu", "grab skip: courses=" + courseN + " withRange=" + withRange);
                    if (!last) {
                        if (autoTries >= 3) jumpToTheoryTable("课表没带周次（" + withRange + "/" + courseN + "）");
                        else retryAutoGrab();
                        return;
                    }
                }

                // 宿舍卫生：大厅/学工首页上也常有一两条卫生摘要，行太少就当还没到那一页，
                // 继续等（真页面一般十几条，且都带检查日期）
                int dormN = 0, dormWithDate = 0;
                try {
                    JSONArray ds = new JSONObject(json).optJSONArray("dorm");
                    if (ds != null) {
                        dormN = ds.length();
                        for (int i = 0; i < ds.length(); i++) {
                            String dt = ds.getJSONObject(i).optString("date", "");
                            if (dt != null && dt.length() >= 8) dormWithDate++;
                        }
                    }
                } catch (Exception ignored) { }
                // 到了「宿舍卫生」页（navTodo 走完）就按实际条数收；还在大厅里时行数太少才当没到
                boolean arrivedDorm = navTodo.isEmpty();
                if ("dorm".equals(mode) && dormN > 0
                        && ((dormN < 3 && !arrivedDorm) || dormWithDate * 2 < dormN)) {
                    android.util.Log.i("tgu", "dorm skip: rows=" + dormN + " withDate=" + dormWithDate
                            + " arrived=" + arrivedDorm);
                    if (!last) { retryAutoGrab(); return; }
                }

                if (hasData && !weak) { finishWith(json); return; }
                // 还停在登录页：不算失败，继续等；但提示用户检查账号
                if (onLogin && !last) {
                    if (autoTries == 6 && !submitted) progressMsg("还停在登录页，检查账号密码");
                    retryAutoGrab();
                    return;
                }
                if (last) { finishWith(json); return; }
                retryAutoGrab();
            }
        });
    }

    /** tap.js 读不到时的最小垫片：只把 window.open 换成当前页跳转，并记下地址 */
    private static final String FALLBACK_SHIM =
            "(function(){var T=window;try{T=window.top||window;}catch(e){}"
            + "if(!T.__OP)T.__OP=[];"
            + "function hook(w){try{w.open=function(u){if(u){T.__OP.push(String(u));"
            + "try{w.location.href=u;}catch(e){}}return null;};}catch(e){}}"
            + "hook(window);"
            + "function walk(doc,d){if(!doc||d>3)return;try{var fs=doc.querySelectorAll('iframe,frame');"
            + "for(var i=0;i<fs.length;i++){try{hook(fs[i].contentWindow);walk(fs[i].contentDocument,d+1);}catch(e){}}}catch(e){}}"
            + "walk(document,0);})()";

    /**
     * 页面正文要是 JSON（门户/网关的接口错误页），把里面的提示读出来告诉用户。
     * 常见的两种：{"flag1":2,"msgContent":"请先登录系统"}、{"errmsg":"请求失败"}。
     */
    private void checkJsonBody(WebView v) {
        if (v == null) return;
        jsonDeadEnd = false;
        v.evaluateJavascript("(function(){"
                + "var b=document.body;if(!b)return '';"
                + "var t=String(b.innerText||b.textContent||'').replace(/\\s+/g,' ').trim();"
                + "if(t.charAt(0)!=='{')return '';"
                + "var m=t.match(/\"(?:msgContent|errmsg|msg|message|error)\"\\s*:\\s*\"([^\"]{1,80})\"/);"
                + "if(m)return m[1];"
                + "return t.slice(0,60);"
                + "})()", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                String msg = unwrap(value);
                if (msg == null || msg.isEmpty() || "null".equals(msg)) return;
                jsonDeadEnd = true;
                clickTries = 15;
                String show = fixMojibake(msg);
                if (show.length() > 46) show = show.substring(0, 46) + "…";
                if (show.matches(".*(登录|登陆|login|Login).*")) {
                    toastLong("门户说：" + show + "（重进一次门户登录后再试）");
                } else {
                    toastLong("门户返回：" + show);
                }
            }
        });
    }

    /**
     * 学校有些接口 Content-Type 不写 charset，UTF-8 的中文会被按 GBK 读成「璇峰厛鐧诲綍绯荤粺」。
     * 这里按 GBK 取回字节再按 UTF-8 读一遍，能还原成「请先登录系统」。
     */
    private String fixMojibake(String s) {
        if (s == null) return "";
        if (!s.matches(".*[\\u00c0-\\u00ff\\u4e00-\\u9fa5].*")) return s;
        try {
            byte[] raw = s.getBytes("GBK");
            String fixed = new String(raw, "UTF-8");
            if (fixed.indexOf('\uFFFD') < 0 && fixed.matches(".*[\\u4e00-\\u9fa5].*")) return fixed;
        } catch (Exception ignored) { }
        return s;
    }

    /** 注入 tap.js：定位入口 / 量落点 / 记录 window.open 的地址（不改门户的弹窗流程） */
    private void injectTap(WebView v) {
        if (v == null) return;
        if (tapJs != null && !tapJs.isEmpty()) {
            v.evaluateJavascript(tapJs + "\n;__TGU_TAP.shim()", null);
        } else {
            v.evaluateJavascript(FALLBACK_SHIM, null);
        }
    }

    /** 大厅里要依次点开的入口（点过一个就划掉，避免 SPA 导航栏里的同名文字重复命中） */
    private final java.util.ArrayList<String> navTodo = new java.util.ArrayList<String>();

    private void initNavTodo() {
        navTodo.clear();
        if ("repair".equals(mode)) {
            // 首页就有「学工服务」，不用先去办事大厅；进了报修应用还要点「我要报修 / 新增报修」
            navTodo.add("学工服务");
            navTodo.add("宿舍服务");
            navTodo.add("宿舍报修");
            navTodo.add("我要报修");
            navTodo.add("新增报修");
            navTodo.add("报修申请");
            navTodo.add("申请报修");
        } else if ("dorm".equals(mode)) {
            // 学工平台里「宿舍卫生」不一定在收藏应用里，要走「宿舍服务」这个 tab 才找得到
            navTodo.add("学工服务");
            navTodo.add("宿舍服务");
            navTodo.add("宿舍卫生");
            navTodo.add("卫生检查");
            navTodo.add("宿舍卫生检查");
        } else {
            navTodo.add("我的课表");
            navTodo.add("教务管理系统");
            navTodo.add("学生课表信息");
        }
    }

    private String wantsJs() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < navTodo.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append("'").append(navTodo.get(i).replace("'", "\\'")).append("'");
        }
        return sb.append("]").toString();
    }
    private String wantsForMode() {
        if ("dorm".equals(mode)) return WANTS_DORM;
        if ("repair".equals(mode)) return WANTS_REPAIR;
        if ("study".equals(mode)) return WANTS_ADMIN;
        return WANTS_ADMIN;
    }

    private String entryName() {
        if ("dorm".equals(mode)) return "宿舍卫生";
        if ("repair".equals(mode)) return "宿舍报修";
        return "我的课表";
    }

    /** 教务 / 学习通页面里没有大厅那种卡片，别在那儿白点 */
    private boolean hallLike(String u) {
        if (u == null) return false;
        if (u.contains("authserver/login")) return false;
        if (u.contains("/jsxsd/")) return false;
        if (u.contains("chaoxing") || u.contains("fanya")) return false;
        return true;
    }

    /**
     * 在大厅里替用户点「我的课表 / 宿舍卫生 / 校园报修」。
     * 不能用 el.click()：门户卡片只认真实输入，合成 click 的 isTrusted=false，
     * 有的还绑在 pointerdown 上。所以这里让 tap.js 报出坐标，原生侧发真实触摸事件，
     * 门户自己的处理函数才会跑，才会生成 webvpn token 再跳转。
     */
    private void autoClickEntry() {
        if (web == null || tapBusy) return;
        if (navTodo.isEmpty()) return;   // 该点的都点过了
        android.util.Log.i("tgu", "nav step -> " + navTodo.toString());
        // 到站就停：报修看表单字段，宿舍卫生看表头（页面里全是「宿舍服务/宿舍报修」这种字，到了还点会误点）
        if ("repair".equals(mode) || "dorm".equals(mode)) {
            final String probe = "repair".equals(mode)
                    ? "(function(){var t=document.body?document.body.innerText:'';"
                      + "return (t.indexOf('问题描述')>=0||t.indexOf('报修类型')>=0||t.indexOf('报修人')>=0)?'1':'0';})()"
                    : "(function(){var t=document.body?document.body.innerText:'';"
                      + "return (t.indexOf('检查日期')>=0||t.indexOf('宿舍楼')>=0||t.indexOf('当日分数')>=0)?'1':'0';})()";
            web.evaluateJavascript(probe,
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if ("\"1\"".equals(value)) {
                                navTodo.clear();
                                progressMsg("已经到目标页了");
                                if ("dorm".equals(mode)) {
                                    web.evaluateJavascript("(function(){var out=[];try{var perf=performance.getEntriesByType('resource');for(var i=0;i<perf.length;i++){var u=perf[i].name;if(u.indexOf('dorm_health_student')>=0&&u.indexOf('.do')>=0)out.push(u);}}catch(e){}return JSON.stringify(out);})()",
                                            new android.webkit.ValueCallback<String>() {
                                                @Override public void onReceiveValue(String v) { RunLog.i("dorm endpoints " + v); }
                                            });
                                }
                            } else {
                                clickStep();
                            }
                        }
                    });
            return;
        }
        clickStep();
    }

    /** 真正去大厅里找下一个入口并点 */
    /** 学工平台是 SPA，卡片藏在搜索里：找不到「宿舍卫生」时用页面搜索框查一次并点结果 */
    private void dormSearch() {
        if (web == null) return;
        String js = "(function(){var kw='宿舍卫生';"
                + "var ins=document.querySelectorAll('input[type=text],input:not([type])');"
                + "var box=null;for(var i=0;i<ins.length;i++){var ph=(ins[i].placeholder||'')+' '+(ins[i].className||'');if(ph.indexOf('搜索')>=0||ph.indexOf('search')>=0){box=ins[i];break;}}"
                + "if(!box&&ins.length)box=ins[0];if(!box)return 'noinput';"
                + "box.focus();box.value=kw;box.dispatchEvent(new Event('input',{bubbles:true}));"
                + "box.dispatchEvent(new KeyboardEvent('keydown',{bubbles:true,key:'Enter',keyCode:13}));"
                + "return 'typed';})()";
        try {
            web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                @Override
                public void onReceiveValue(String v) {
                    RunLog.i("dorm search: " + v);
                    uiHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (web == null) return;
                            web.evaluateJavascript(jsClickExpr("宿舍卫生"), new android.webkit.ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String r) {
                                    RunLog.i("dorm search click: " + r);
                                    tapLabel = "宿舍卫生";
                                    if (r != null && r.indexOf("clicked") >= 0) tapSucceeded();
                                }
                            });
                        }
                    }, 2600);
                }
            });
        } catch (Throwable t) { RunLog.w("dorm search fail: " + t); }
    }

    private void clickStep() {
        if (dormJumped && "dorm".equals(mode)) return;   // 已经直跳到宿舍卫生页，不要再点导航（会误点进别的模块）
        if (web == null || tapBusy || navTodo.isEmpty()) return;
        if (jsonDeadEnd) return;
        if (!hallLike(web.getUrl())) return;
            if ("dorm".equals(mode) && clickTries == 10) {
                try {
                    String cur = web.getUrl();
                    int cut = cur == null ? -1 : cur.indexOf("/xsfw/");
                    String root = cut > 0 ? cur.substring(0, cut) : (cur == null ? "" : cur);
                    final String js2 = "(function(){var root=" + org.json.JSONObject.quote(root) + ";"
                            + "var u=root+'/xsfw/sys/xggzptapp/modules/xszm/getCyfw.do';"
                            + "var x=new XMLHttpRequest();x.open('GET',u,false);x.send(null);"
                            + "return (x.responseText||'').slice(0,1500);})()";
                    web.evaluateJavascript(js2, new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            RunLog.i("dorm cyfw: " + (v == null ? "" : v));
                        }
                    });
                } catch (Throwable t) { RunLog.w("dorm cyfw fail: " + t); }
            }
        if (clickTries >= 15) {
            // 宿舍：连着两步找不到入口时，改用页面搜索框
            if ("dorm".equals(mode) && clickTries >= 6) { dormSearch(); return; }
            if (clickTries == 6 && "dorm".equals(mode)) {
                try {
                    web.evaluateJavascript("(function(){var o=[document.location.href];"
                            + "function walk(w,d,n){try{for(var i=0;i<w.frames.length&&n<3;i++){"
                            + "var f=w.frames[i];try{var u=f.location.href;o.push('F|'+u);}catch(e){o.push('F|blocked');}"
                            + "try{var es=f.document.querySelectorAll('a,li,div,span,button');var c=0;"
                            + "for(var j=0;j<es.length&&c<25;j++){var t=(es[j].innerText||'').trim();"
                            + "if(t&&t.length<14&&o.indexOf('T|'+t)<0){o.push('T|'+t);c++;}}}catch(e){}"
                            + "walk(f,d+1,n+1);}catch(e){}}}"
                            + "walk(window,0,0);return o.join(' ~ ');})()",
                            new android.webkit.ValueCallback<String>() { public void onReceiveValue(String v) {
                                RunLog.i("dorm frames: " + (v == null ? "" : v)); } });
                } catch (Throwable ignored) { }
            }
            if (clickTries == 6) {
                try {
                    web.evaluateJavascript("(function(){var o=[];var as=document.querySelectorAll('a[href]');"
                            + "for(var i=0;i<as.length&&o.length<25;i++){var h=as[i].getAttribute('href')||'';"
                            + "if(h&&h!='#'&&o.indexOf(h)<0)o.push(h);}return o.join(' ');})()",
                            new android.webkit.ValueCallback<String>() { public void onReceiveValue(String v) {
                                RunLog.i("dorm links: " + v); } });
                } catch (Throwable ignored) { }
            }
            // 报修最终会停在表单页，那页本来就没有入口，别多嘴
            if (!warnedNoEntry && !"repair".equals(mode)) {
                warnedNoEntry = true;
                progressMsg("大厅里没自动找到「" + entryName() + "」，手动点它一下");
                // 诊断：把当前页可点的文字全打进日志，下一次就能按真实文案改关键词
                try {
                    web.evaluateJavascript("(function(){var o=[];var es=document.querySelectorAll('a,button,div,span,p,li');"
                            + "for(var i=0;i<es.length&&o.length<40;i++){var t=(es[i].innerText||'').trim();"
                            + "if(t&&t.length<18&&o.indexOf(t)<0)o.push(t);}return o.join(' | ');})()",
                            new android.webkit.ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String v) {
                                    RunLog.i("dorm clickable: " + (v == null ? "" : v));
                                }
                            });
                } catch (Throwable ignored) { }
            }
        }
        // 学工平台的分类 tab 和卡片：先用 JS 直接点（它们都是 Vue 元素，吃合成 click）。
        // 坐标点在这类页面上很容易因为翻页/重排而落空——落空了我们又乐观地当成功，就走了空步。
        boolean stepMode = "dorm".equals(mode) || "repair".equals(mode);
        if (stepMode && jsFirstTries < 4) {
            jsFirstTries++;
            final String want = navTodo.get(0);
            if (!tapJsReady) { tapJsReady = true; injectTap(web); }
            web.evaluateJavascript(jsClickExpr(want),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (value != null && value.indexOf("clicked") >= 0) {
                                tapLabel = want;
                                android.util.Log.i("tgu", "js click: " + want);
                                uiHandler.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        tapSucceeded();
                                    }
                                }, 2200);
                            } else {
                                clickByPoint();
                            }
                        }
                    });
            return;
        }
        clickByPoint();
    }

    /**
     * 按文字找到入口，再顺着卡片找「真正可点」的元素去 click。
     * 学工平台的卡片是：文字在 .p_card_name 里，可点的却是旁边带 data-yyid 的
     * span.click-goTo-Url —— 直接点文字那个 div 什么都不会发生。
     */
    private String jsClickExpr(String want) {
        String w = org.json.JSONObject.quote(want);
        // 以前的实现只在顶层 document 里找；学工平台把 tab 内容塞进 iframe，
        // 于是「宿舍服务」点开了却永远找不到里面的「宿舍卫生」。
        // 现在递归进同源 iframe 找，并且优先点带 data-yyid / 链接的元素。
        return "(function(w){"
                + "function pick(n){"
                + " if(!n||!n.querySelector)return null;"
                + " if(n.matches&&n.matches('[data-yyid],a[href],.click-goTo-Url,[onclick]'))return n;"
                + " var c=n.querySelector('[data-yyid],a[href],.click-goTo-Url,[onclick]');"
                + " return c||null;}"
                + "function fire(el){var e1=new MouseEvent('pointerdown',{bubbles:true});"
                + " var e2=new MouseEvent('mousedown',{bubbles:true});"
                + " var e3=new MouseEvent('mouseup',{bubbles:true});"
                + " try{el.dispatchEvent(e1);el.dispatchEvent(e2);el.dispatchEvent(e3);}catch(e){}"
                + " try{el.click();}catch(e){}}"
                + "function docsOf(win,out,depth){"
                + " if(!win||depth>3)return out;"
                + " try{ if(win.document) out.push(win.document); }catch(e){ return out; }"
                + " try{ for(var i=0;i<win.frames.length;i++){ try{ docsOf(win.frames[i],out,depth+1); }catch(e){} } }catch(e){}"
                + " return out;}"
                + "var docs=docsOf(window,[],0), d=0, i, hit=null;"
                + "for(d=0; d<docs.length && !hit; d++){"
                + " var doc=docs[d];"
                + " var els=doc.querySelectorAll('div,span,p,a,li,strong,b,button,label,[data-yyid]');"
                + " for(i=0;i<els.length;i++){var t=(els[i].innerText||'').trim();if(t===w){hit=els[i];break;}}"
                + " if(!hit){for(i=0;i<els.length;i++){var u=(els[i].innerText||'').trim();"
                + "  if(u.indexOf(w)>=0&&u.length<20){hit=els[i];break;}}}"
                + "}"
                + "if(!hit)return 'none';"
                + "var target=pick(hit);"
                + "if(!target){var p=hit.parentElement;for(var k=0;k<4&&p;k++){var c=pick(p);if(c){target=c;break;}p=p.parentElement;}}"
                + "fire(target||hit);"
                + "return 'clicked';})(" + w + ")";
    }
    private void clickByPoint() {
        if (web == null || tapBusy || navTodo.isEmpty()) return;
        clickTries++;

        // evaluateJavascript 是排队执行的，先注脚本再查，顺序有保证
        if (!tapJsReady) {
            tapJsReady = true;
            injectTap(web);
        }
        final String wants = wantsJs();
        web.evaluateJavascript("__TGU_TAP.find(" + wants + ")", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                onEntry(unwrap(value));
            }
        });
    }

    /** tap.js 报回来的入口位置 */
    private void onEntry(String json) {
        android.util.Log.i("tgu", "find -> " + (json == null ? "null" : (json.length() > 200 ? json.substring(0, 200) : json)));
        float x, y;
        String label;
        try {
            JSONObject o = new JSONObject(json);
            if (o.optInt("ok") != 1) { retryFind(); return; }
            // hb!=0：入口没真正露出来（被遮罩盖着，或者被「翻页箭头」藏起来了）→ 去翻页/等渲染
            if (o.optInt("hb") != 0) { retryFind(); return; }
            x = (float) o.optDouble("x", 0);
            y = (float) o.optDouble("y", 0);
            label = o.optString("label", "");
            if (x < 1 || y < 1) { retryFind(); return; }
        } catch (Exception e) {
            retryFind();
            return;
        }
        tapX = x;
        tapY = y;
        tapLabel = label;
        tapNote = "";

        tapBusy = true;
        tapTries = 0;
        // 探路那一下有透明罩子挡着，不会真的点到页面；用它量出来的比例比估算准得多
        if (tapCalibrated) realTap(); else startProbe();
    }

    private String pathOf(String u) {
        if (u == null) return "";
        int a = u.indexOf('#');
        if (a >= 0) u = u.substring(0, a);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        return u;
    }

    /**
     * 宿舍/报修这类要在门户里点好几层的流程，如果 20 秒还没走出去，
     * 就把页面交还给用户（撤掉进度面板、清空待点队列），让他自己点进去。
     * 抓取轮询还在跑，用户手动点到目标页之后照样会自动同步。
     */
    private boolean handOffToManual() {
        if (handedOff) return true;
        if (!("dorm".equals(mode) || "repair".equals(mode))) return false;
        long el = SystemClock.elapsedRealtime() - flowStartedAt;
        // 学工平台要连点三级（学工服务 → 宿舍服务 → 宿舍卫生），20 秒不够
        if (el < 90000) return false;
        handedOff = true;
        navTodo.clear();
        android.util.Log.i("tgu", "hand off to manual: mode=" + mode + " elapsed=" + el + "ms url="
                + shortUrl(web == null ? "" : web.getUrl()));
        RunLog.w("hand off to manual: mode=" + mode + " elapsed=" + el + "ms");
        // 不直接撤掉面板：切到「获取失败」态，给用户 跳过进入 / 重试 两个选择
        progressFailed("自动没走通，可以自己点进页面后再试");
        return true;
    }
    /** 学校登录页如果要求验证码：提示用户输入，并撤掉自动进度（不再空转） */
    private void checkCaptcha(WebView v) {
        try {
            v.evaluateJavascript(
                    "(function(){var s=document.body?document.body.innerText:'';"
                            + "var hasInput=!!document.querySelector('input[name*=verify],input[name*=captcha],"
                            + "#verify,#captcha,#vcode,.captcha,.verify');"
                            + "var hasWord=/验证码|安全验证|滑动验证/.test(s);"
                            + "return (hasInput||hasWord)?'1':'0';})()",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String val) {
                            if (val != null && val.contains("1")) {
                                RunLog.w("portal captcha detected: " + mode);
                                captchaHandling = true;
                                // 页面全程盖在进度动画下面：需要验证码时用我们自己的弹窗，不把网页露出来
                                setProgress(35, "需要验证码，正在识别…");
                                startLoginWatch();
                                askCaptcha();
                            }
                        }
                    });
        } catch (Throwable ignored) { }
    }
    /** 把页面上的验证码图取下来放大，让用户输 4 位，再自动填回并点登录 */
    private byte[] lastCaptchaBytes;
    private boolean zoomTried;
    private boolean captchaHandling;

    /** 用户手动登录期间：每 4 秒看一次地址栏，跳走就恢复自动抓取 */
    private final Runnable loginWatchTask = new Runnable() { @Override public void run() { startLoginWatch(); } };
    private void startLoginWatch() {
        if (web == null || isFinishing() || !captchaHandling) return;
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!captchaHandling || isFinishing()) return;
                try {
                    String js = "(function(){var t=document.body?document.body.innerText:'';"
                            + "var f=t.indexOf('请输入密码')>=0||t.indexOf('请输入验证码')>=0;"
                            + "return JSON.stringify({u:location.href,f:f});})()";
                    web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            String raw = v == null ? "" : v;
                            if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() > 2) {
                                raw = raw.substring(1, raw.length() - 1).replace("\\\"", "\"");
                            }
                            String u = "";
                            boolean hasForm = true;
                            try {
                                org.json.JSONObject o = new org.json.JSONObject(raw);
                                u = o.optString("u", "");
                                hasForm = o.optBoolean("f", true);
                            } catch (Throwable ignored) { }
                            boolean stillLogin = u.isEmpty() || hasForm
                                    || u.contains("authserver") || u.contains("passport")
                                    || u.contains("/login") || u.contains("cas");
                            if (stillLogin) {
                                web.postDelayed(loginWatchTask, 4000);
                            } else {
                                captchaHandling = false;
                                RunLog.i("manual login done, url=" + (u.length() > 70 ? u.substring(0, 70) : u));
                                if (progressOverlay != null) progressOverlay.setVisibility(android.view.View.VISIBLE);
                                setProgress(45, "已登录，继续抓取…");
                                scheduleAutoGrab();
                            }
                        }
                    });
                } catch (Throwable ignored) { }
            }
        }, 4000);
    }
    private static byte[] toPng(android.graphics.Bitmap b) {
        try {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo);
            return bo.toByteArray();
        } catch (Throwable t) { return null; }
    }
    /** 先截屏幕上验证码那一块（图取不出来的可靠兜底），再走阿里云识别 */
    private void askCaptcha() {
        if (captchaAsking) return;
        captchaAsking = true;
        try {
            web.evaluateJavascript(
                    "(function(){function find(w,ox,oy){try{var i=w.document.querySelector("
                            + "'img[src*=captcha],img[src*=verify],img[src*=code],#captchaImg,.captcha img,#imgVerify');"
                            + "if(i){var r=i.getBoundingClientRect();if(r.width>20&&r.height>12)"
                            + "return JSON.stringify({x:ox+r.left,y:oy+r.top,w:r.width,h:r.height});}}catch(e){}"
                            + "try{for(var k=0;k<w.frames.length;k++){var f=w.frames[k],fe=f.frameElement,"
                            + "r2=fe?fe.getBoundingClientRect():{left:0,top:0};"
                            + "var s=find(f,ox+(r2.left||0),oy+(r2.top||0));if(s)return s;}}catch(e){}"
                            + "return '';}return find(window,0,0);})()",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            String js = v == null ? "" : v;
                            if (js.startsWith("\"") && js.endsWith("\"") && js.length() > 2) {
                                js = js.substring(1, js.length() - 1).replace("\\\"", "\"");
                            }
                            if (js.contains("\"x\"")) {
                                captureRectAndOcr(js);
                            } else {
                                // 跨域 iframe 读不到 DOM：直接整屏截图，让视觉模型自己找验证码
                                RunLog.w("portal captcha rect not found, capture whole view");
                                captureWholeAndOcr();
                            }
                        }
                    });
        } catch (Throwable t) {
            captchaAsking = false;
            askCaptchaFallback();
        }
    }

    /** 按元素矩形截图 → 裁剪 → 识别 */
    /** OCR 必须走后台线程（网络不能跑主线程） */
    private void runOcrAsync(final byte[] png, final boolean pageMode) {
        final Context ctx = this;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String code = null;
                RunLog.i("ocr start page=" + pageMode + " bytes=" + (png == null ? 0 : png.length));
                try {
                    code = pageMode ? AliyunOcr.recognizeCaptchaInPage(ctx, png) : AliyunOcr.recognize(ctx, png);
                } catch (Throwable t) {
                    RunLog.w("ocr(ali) " + t);
                }
                if (code == null) {
                    try { code = TemplateOcr.recognize(ctx, png); } catch (Throwable ignored) { }
                }
                RunLog.i("ocr end code=" + code);
                final String c = code;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        captchaAsking = false;
                        if (c != null && c.length() >= 4) {
                            toastLong("识别到验证码：" + c + "，已自动提交");
                            submitCaptcha(c);
                            web.postDelayed(new Runnable() { @Override public void run() { captchaHandling = false; } }, 14000);
                        } else {
                            if (pageMode && !zoomTried) {
                                zoomTried = true;
                                toastLong("页面上找不到验证码，缩小页面重试…");
                                try { web.setInitialScale(45); web.reload(); } catch (Throwable ignored) { }
                            } else {
                                // 识别不出来就把截到的图放进我们自己的弹窗，页面仍然盖着不动
                                android.graphics.Bitmap capBmp = null;
                                try {
                                    byte[] pb = lastCaptchaBytes;
                                    if (pb != null) capBmp = android.graphics.BitmapFactory
                                            .decodeByteArray(pb, 0, pb.length);
                                } catch (Throwable ignored) { }
                                if (capBmp != null) {
                                    showCaptchaDialog("", capBmp);
                                } else {
                                    toastLong("验证码没识别出来，请点重试");
                                }
                            }
                        }
                    }
                });
            }
        }).start();
    }
    /** 整屏截图交给视觉模型（跨域 iframe 也能用） */
    private void captureWholeAndOcr() {
        // 先把进度面板藏起来，否则截到的是我们自己的遮罩
        final android.view.View overlay = progressOverlay;
        if (overlay != null) overlay.setVisibility(android.view.View.INVISIBLE);
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                doCaptureWhole();
                if (overlay != null) overlay.setVisibility(android.view.View.VISIBLE);
            }
        }, 350);
    }

    private void doCaptureWhole() {
        try {
            int w = Math.max(1, web.getWidth()), h = Math.max(1, web.getHeight());
            android.graphics.Bitmap full = android.graphics.Bitmap.createBitmap(w, h,
                    android.graphics.Bitmap.Config.ARGB_8888);
            web.draw(new android.graphics.Canvas(full));
            if (w > 900) {
                int nw = 900, nh = Math.max(1, h * nw / w);
                full = android.graphics.Bitmap.createScaledBitmap(full, nw, nh, true);
            }
            byte[] png = toPng(full);
            lastCaptchaBytes = png;
            try { java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "cap_full.png")); fo.write(png); fo.close(); } catch (Throwable ignored) { }
            RunLog.i("captcha full shot " + full.getWidth() + "x" + full.getHeight()
                    + " bytes=" + (png == null ? 0 : png.length));
            try { formBands = measureLoginForm(full); } catch (Throwable t) { RunLog.w("measure fail " + t); }
            runOcrAsync(png, true);
        } catch (Throwable t) {
            captchaAsking = false;
            RunLog.w("full shot fail: " + t);
        }
    }

    private void captureRectAndOcr(String rectJson) {
        try {
            org.json.JSONObject r = new org.json.JSONObject(rectJson);
            float d = getResources().getDisplayMetrics().density;
            int x = Math.max(0, (int) (r.optDouble("x") * d));
            int y = Math.max(0, (int) (r.optDouble("y") * d) + web.getTop());
            int w = Math.max(1, (int) (r.optDouble("w") * d));
            int h = Math.max(1, (int) (r.optDouble("h") * d));
            android.graphics.Bitmap full = android.graphics.Bitmap.createBitmap(
                    Math.max(1, web.getWidth()), Math.max(1, web.getHeight()),
                    android.graphics.Bitmap.Config.ARGB_8888);
            web.draw(new android.graphics.Canvas(full));
            if (x + w > full.getWidth()) w = full.getWidth() - x;
            if (y + h > full.getHeight()) h = full.getHeight() - y;
            if (w <= 0 || h <= 0) { captchaAsking = false; askCaptchaFallback(); return; }
            // web.draw 是相对 WebView 自身的坐标，这里已含 web.getTop()
            int yy = Math.max(0, y - web.getTop());
            android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(full, x, yy, w, h);
            byte[] png = toPng(crop);
            lastCaptchaBytes = png;
            RunLog.i("portal captcha crop " + w + "x" + h + " bytes=" + (png == null ? 0 : png.length));
            runOcrAsync(png, false);
        } catch (Throwable t) {
            captchaAsking = false;
            RunLog.w("captcha crop fail: " + t);
        }
    }

    /** 老路：按 img.src 下载图片（保留给能拿到图的门户） */
    private void askCaptchaFallback() {
        if (captchaAsking) return;
        captchaAsking = true;
        try {
            web.evaluateJavascript(
                    "(function(){var q='img[src*=captcha],img[src*=verify],img[src*=code],#captchaImg,.captcha img,#imgVerify';"
                            // 门户常把页面塞进 iframe（WebVPN），要连子文档一起找
                            + "function find(w){var r='';try{var d=w.document;"
                            + "var i=d.querySelector(q);if(i&&i.src)return i.src;"
                            + "var c=d.querySelector('canvas');"
                            + "if(c&&c.toDataURL){try{r=c.toDataURL('image/png');if(r&&r.length>200)return r;}catch(e){}}"
                            + "var bg=d.querySelector('.captcha,#captchaImg,.verifyImg');"
                            + "if(bg){var st=w.getComputedStyle(bg).backgroundImage||'';"
                            + "var m=st.match(/url\\(\"?(.*?)\"?\\)/);if(m&&m[1])return m[1];}}catch(e){}"
                            + "try{for(var k=0;k<w.frames.length;k++){var s2=find(w.frames[k]);if(s2)return s2;}}catch(e){}"
                            + "return r;}"
                            + "return find(window);})()",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            String src = v == null ? "" : v.trim();
                            if (src.startsWith("\"") && src.endsWith("\"") && src.length() > 2) {
                                src = src.substring(1, src.length() - 1).replace("\\/", "/");
                            }
                            RunLog.i("portal captcha src len=" + src.length()
                                    + " head=" + (src.length() > 40 ? src.substring(0, 40) : src));
                            if (src.isEmpty()) {
                                captchaAsking = false;
                                toastLong("验证码图取不到，请直接在上面的页面输入");
                                progressFailed("需要验证码，请在上面的页面输入后点重试");
                                return;
                            }
                            loadCaptchaImage(src);
                        }
                    });
        } catch (Throwable t) {
            captchaAsking = false;
        }
    }

    private void loadCaptchaImage(final String src) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                android.graphics.Bitmap bmp = null;
                try {
                    if (src.startsWith("data:image")) {
                        int comma = src.indexOf(',');
                        if (comma > 0) {
                            byte[] raw = android.util.Base64.decode(src.substring(comma + 1), android.util.Base64.DEFAULT);
                            bmp = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
                        }
                    }
                } catch (Throwable ignored) { }
                try {
                    if (bmp != null) throw new RuntimeException("skip");
                    java.net.URL u = new java.net.URL(src);
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", WebKit.UA_DESKTOP);
                    String ck = CookieManager.getInstance().getCookie(src);
                    if (ck != null) c.setRequestProperty("Cookie", ck);
                    bmp = android.graphics.BitmapFactory.decodeStream(c.getInputStream());
                } catch (Throwable ignored) { }
                final android.graphics.Bitmap img = bmp;
                final byte[] png = bmp == null ? null : toPng(bmp);
                lastCaptchaBytes = png;
                if (bmp != null) {
                    RunLog.i("portal captcha img " + bmp.getWidth() + "x" + bmp.getHeight()
                            + " bytes=" + (png == null ? 0 : png.length));
                    try {
                        java.io.FileOutputStream fo = new java.io.FileOutputStream(
                                new java.io.File(getFilesDir(), "cap_last.png"));
                        fo.write(png);
                        fo.close();
                    } catch (Throwable ignored) { }
                }
                // 先用阿里云视觉识别（优先），失败再退回本地模板
                String guess = null;
                try { if (png != null) guess = AliyunOcr.recognize(WebLoginActivity.this, png); } catch (Throwable ignored) { }
                if (guess == null) {
                    try { if (png != null) guess = TemplateOcr.recognize(WebLoginActivity.this, png); } catch (Throwable ignored) { }
                }
                if (guess != null && guess.length() >= 4) {
                    final String g = guess;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            toastLong("已识别验证码：" + g + "，自动提交");
                            submitCaptcha(g);
                        }
                    });
                    return;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { showCaptchaDialog(src, img); }
                });
            }
        }).start();
    }

    private void showCaptchaDialog(final String src, final android.graphics.Bitmap bmp) {
        captchaAsking = false;
        if (bmp == null) {
            toastLong("验证码图没取到，请直接在上面的页面输入");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));
        TextView tip = new TextView(this);
        tip.setText("输入图里的验证码（看不清可以点「换一张」）");
        tip.setTextSize(13);
        tip.setTextColor(0xFF6E7A6B);
        box.addView(tip);
        ImageView iv = new ImageView(this);
        if (bmp != null) iv.setImageBitmap(bmp);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(90));
        ilp.topMargin = dp(10);
        box.addView(iv, ilp);
        final EditText et = new EditText(this);
        et.setHint("验证码");
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setTextSize(18);
        box.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("需要验证码")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String code = et.getText() == null ? "" : et.getText().toString().trim();
                        submitCaptcha(code);
                    }
                })
                .setNeutralButton("换一张", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            web.evaluateJavascript("(function(){var i=document.querySelector('img[src*=captcha],"
                                    + "#captchaImg,.captcha img');if(i){i.src=i.src.split('?')[0]+'?t='+Date.now();}})();", null);
                        } catch (Throwable ignored) { }
                        web.postDelayed(new Runnable() {
                            @Override
                            public void run() { askCaptcha(); }
                        }, 600);
                    }
                })
                .setNegativeButton("取消", null);
        b.show();
    }

    /** 把验证码填回页面并提交 */
    /* ---------- 跨域 iframe 里的表单只能用「真实点击 + 按键」 ---------- */

    private void tapView(float x, float y) {
        try {
            web.requestFocus();
            long t = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t,
                    android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            d.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(d);
            android.view.MotionEvent m = android.view.MotionEvent.obtain(t, t + 40,
                    android.view.MotionEvent.ACTION_MOVE, x + 1, y + 1, 0);
            m.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(m);
            android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 90,
                    android.view.MotionEvent.ACTION_UP, x + 1, y + 1, 0);
            u.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(u);
            d.recycle();
            m.recycle();
            u.recycle();
        } catch (Throwable ignored) { }
    }
    private static int keyCodeFor(char c) {
        if (c >= '0' && c <= '9') return android.view.KeyEvent.KEYCODE_0 + (c - '0');
        char l = Character.toLowerCase(c);
        if (l >= 'a' && l <= 'z') return android.view.KeyEvent.KEYCODE_A + (l - 'a');
        if (c == '@') return android.view.KeyEvent.KEYCODE_AT;
        if (c == '.') return android.view.KeyEvent.KEYCODE_PERIOD;
        if (c == '_') return android.view.KeyEvent.KEYCODE_MINUS;
        return -1;
    }

    private void typeText(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int code = keyCodeFor(c);
            if (code < 0) continue;
            boolean shift = Character.isUpperCase(c);
            int meta = shift ? android.view.KeyEvent.META_SHIFT_ON : 0;
            long t = android.os.SystemClock.uptimeMillis();
            web.dispatchKeyEvent(new android.view.KeyEvent(t, t,
                    android.view.KeyEvent.ACTION_DOWN, code, 0, meta));
            web.dispatchKeyEvent(new android.view.KeyEvent(t, t + 20,
                    android.view.KeyEvent.ACTION_UP, code, 0, meta));
        }
    }

    private void clearField() {
        long t = android.os.SystemClock.uptimeMillis();
        web.dispatchKeyEvent(new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_DOWN,
                android.view.KeyEvent.KEYCODE_A, 0, android.view.KeyEvent.META_CTRL_ON));
        web.dispatchKeyEvent(new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_UP,
                android.view.KeyEvent.KEYCODE_A, 0, android.view.KeyEvent.META_CTRL_ON));
        web.dispatchKeyEvent(new android.view.KeyEvent(t, t + 30, android.view.KeyEvent.ACTION_DOWN,
                android.view.KeyEvent.KEYCODE_DEL, 0, 0));
        web.dispatchKeyEvent(new android.view.KeyEvent(t, t + 30, android.view.KeyEvent.ACTION_UP,
                android.view.KeyEvent.KEYCODE_DEL, 0, 0));
    }

    /** 按截图上登录框的位置，用真实触摸+按键完成一次登录 */
    private int[] formBands = new int[]{-1, -1, -1, -1};

    /** 在当前页面上找三个白底输入框和蓝色登录按钮的 y 中心（按像素统计，抗缩放/位移） */
    private int[] measureLoginForm(android.graphics.Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int x0 = (int) (w * 0.12), x1 = (int) (w * 0.98);
        int need = Math.max(8, (x1 - x0) / 12);
        java.util.List<int[]> runs = new java.util.ArrayList<int[]>();
        int start = -1;
        for (int y = (int) (h * 0.20); y < (int) (h * 0.85); y++) {
            int white = 0;
            for (int x = x0; x < x1; x += 2) {
                int p = b.getPixel(x, y);
                int r = (p >> 16) & 0xFF, gg = (p >> 8) & 0xFF, bb = p & 0xFF;
                if (r > 218 && gg > 218 && bb > 218) white++;
            }
            if (white >= need) {
                if (start < 0) start = y;
            } else if (start >= 0) {
                if (y - start >= 14 && y - start <= 60) runs.add(new int[]{start, y - 1});
                start = -1;
            }
        }
        int[] out = new int[]{-1, -1, -1, -1, -1, -1, -1, -1};
        for (int i = 0; i + 2 < runs.size(); i++) {
            int y1 = (runs.get(i)[0] + runs.get(i)[1]) / 2;
            int y2 = (runs.get(i + 1)[0] + runs.get(i + 1)[1]) / 2;
            int y3 = (runs.get(i + 2)[0] + runs.get(i + 2)[1]) / 2;
            int g1 = y2 - y1, g2 = y3 - y2;
            if (g1 >= 28 && g1 <= 80 && g2 >= 28 && g2 <= 80 && Math.abs(g1 - g2) <= 25) {
                out[0] = y1; out[1] = y2; out[2] = y3;
                out[4] = whiteCenter(b, y1, x0, x1);
                out[5] = whiteCenter(b, y2, x0, x1);
                out[6] = whiteCenter(b, y3, x0, x1);
                break;
            }
        }
        if (out[2] > 0) {
            for (int y = out[2] + 18; y < Math.min(h - 1, out[2] + 130); y++) {
                int blueStart = -1, blueEnd = -1;
                for (int x = x0; x < x1; x += 2) {
                    int p = b.getPixel(x, y);
                    int r = (p >> 16) & 0xFF, gg = (p >> 8) & 0xFF, bb = p & 0xFF;
                    boolean isBlue = bb > 55 && bb > r + 20 && gg < 140;
                    if (isBlue) { if (blueStart < 0) blueStart = x; blueEnd = x; }
                    else if (blueStart >= 0 && x - blueEnd > 40) break;
                }
                if (blueStart >= 0 && blueEnd - blueStart > 60) {
                    out[3] = y + 12;
                    out[7] = (blueStart + blueEnd) / 2;
                    break;
                }
            }
        }
        RunLog.i("measureLoginForm runs=" + runs.size() + " a=" + out[0] + "/" + out[4]
                + " p=" + out[1] + "/" + out[5] + " c=" + out[2] + "/" + out[6]
                + " btn=" + out[3] + "/" + out[7] + " size=" + w + "x" + h);
        return out;
    }

    /** 某一行里最长一段白像素的中点 */
    private int whiteCenter(android.graphics.Bitmap b, int y, int x0, int x1) {
        int bestS = -1, bestE = -1, s = -1;
        for (int x = x0; x < x1; x += 2) {
            int p = b.getPixel(x, y);
            int r = (p >> 16) & 0xFF, gg = (p >> 8) & 0xFF, bb = p & 0xFF;
            boolean white = r > 218 && gg > 218 && bb > 218;
            if (white) { if (s < 0) s = x; }
            else if (s >= 0) { if (bestS < 0 || x - s > bestE - bestS) { bestS = s; bestE = x; } s = -1; }
        }
        if (s >= 0 && (bestS < 0 || x1 - s > bestE - bestS)) { bestS = s; bestE = x1; }
        return bestS < 0 ? -1 : (bestS + bestE) / 2;
    }
    private void nativeLogin(final String code) {
        try {
            // 先把自己那块遮罩藏起来，否则点到的都是面板
            if (progressOverlay != null) progressOverlay.setVisibility(android.view.View.INVISIBLE);
            final int w = web.getWidth(), h = web.getHeight();
            final float sx = w / 900f, sy = h / 1444f;   // 以 900x1444 截图坐标为基准
            final String user = Creds.user(this, Creds.PORTAL);
            final String pass = Creds.pass(this, Creds.PORTAL);
            // 先量出当前页面上三个输入框与登录按钮的位置（页面缩放会变，固定坐标会点歪）
            // 截图阶段已经量好位置（那时页面才真正可见），这里直接用
            int[] ys = formBands;
            if (ys == null || ys[0] <= 0 || ys[1] <= 0 || ys[2] <= 0) {
                try {
                    android.graphics.Bitmap b0 = android.graphics.Bitmap.createBitmap(Math.max(1, web.getWidth()), Math.max(1, web.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
                    web.draw(new android.graphics.Canvas(b0));
                    ys = measureLoginForm(b0);
                    formBands = ys;
                } catch (Throwable t) { RunLog.w("measure fail " + t); }
            }
            final int ax = ys[4] > 0 ? ys[4] : (int) (w * 0.36);
            final int px2 = ys[5] > 0 ? ys[5] : (int) (w * 0.36);
            final int cx = ys[6] > 0 ? ys[6] : (int) (w * 0.33);
            final int bx = ys[7] > 0 ? ys[7] : w / 2;
            final int ay = ys[0] > 0 ? ys[0] : (int) (h * 0.372);
            final int py = ys[1] > 0 ? ys[1] : (int) (h * 0.401);
            final int cy = ys[2] > 0 ? ys[2] : (int) (h * 0.430);
            final int by = ys[3] > 0 ? ys[3] + 18 : (int) (h * 0.477);
            post(400, new Runnable() { @Override public void run() { tapView(ax, ay); } });
            post(1000, new Runnable() { @Override public void run() { clearField(); } });
            post(1500, new Runnable() { @Override public void run() { typeText(user); } });
            post(2100, new Runnable() { @Override public void run() { tapView(px2, py); } });
            post(2700, new Runnable() { @Override public void run() { clearField(); } });
            post(3200, new Runnable() { @Override public void run() { typeText(pass); } });
            post(3800, new Runnable() { @Override public void run() { tapView(cx, cy); } });
            post(4400, new Runnable() { @Override public void run() { typeText(code); } });
            post(5000, new Runnable() { @Override public void run() { tapView(bx, by); } });
            post(11500, new Runnable() { @Override public void run() { if (progressOverlay != null) progressOverlay.setVisibility(android.view.View.VISIBLE); } });
            RunLog.i("portal native login: user=" + (user == null ? "" : user.length())
                    + " pass=" + (pass == null ? 0 : pass.length()) + " code=" + code);
        } catch (Throwable t) {
            RunLog.w("portal native login fail: " + t);
        }
    }

    private void post(long delay, final Runnable r) {
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                try { r.run(); } catch (Throwable ignored) { }
            }
        }, delay);
    }
    private void submitCaptcha(String code) {
        if (code == null || code.isEmpty()) return;
        try {
            // 提交前再补一次账号密码（SPA 有时会把已填的框重置）
            String u2 = Creds.user(this, Creds.PORTAL);
            String p2 = Creds.pass(this, Creds.PORTAL);
            String fillJs = "(function(){try{"
                    + "function set(el,v){if(!el||!v)return;var d=Object.getOwnPropertyDescriptor(el.__proto__,'value');"
                    + "if(d&&d.set){d.set.call(el,v);}else{el.value=v;}"
                    + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "el.dispatchEvent(new Event('change',{bubbles:true}));}"
                    + "set(document.querySelector('input[name*=user],input[name*=account],input[type=text],#username'),'" + (u2 == null ? "" : u2.replace("'", "")) + "');"
                    + "set(document.querySelector('input[type=password],#password'),'" + (p2 == null ? "" : p2.replace("'", "")) + "');"
                    + "return 'ok';}catch(e){return 'err';}})();";
            web.evaluateJavascript(fillJs, null);
            // 手动登录模式：不再自动填表
            String js = "(function(){try{var i=document.querySelector('input[name*=captcha],input[name*=verify],"
                    + "#captcha,#verify,#vcode');if(!i)return 'noinput';"
                    + "var d=Object.getOwnPropertyDescriptor(i.__proto__,'value');"
                    + "if(d&&d.set){d.set.call(i,'" + code.replace("'", "") + "');}else{i.value='" + code.replace("'", "") + "';}"
                    + "i.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "i.dispatchEvent(new Event('change',{bubbles:true}));"
                    + "var b=document.querySelector('button[type=submit],input[type=submit],#loginBtn,.login-btn');"
                    + "if(b){b.click();return 'ok';}return 'filled';}catch(e){return 'err';}})();";
            web.evaluateJavascript(js, null);
            RunLog.i("portal captcha submitted len=" + code.length());
            try { if (lastCaptchaBytes != null) TemplateOcr.learn(WebLoginActivity.this, lastCaptchaBytes, code); } catch (Throwable ignored) { }
        } catch (Throwable ignored) { }
    }
    private void retryFind() {
        if (handOffToManual()) return;
        // 学工平台：先试「JS 直接点这个文字」——tab 和卡片都是 Vue 元素，吃合成 click，
        // 比坐标点更稳（坐标一旦偏一点就打到隔壁 tab 上）
        if (("dorm".equals(mode) || "repair".equals(mode)) && navTodo.size() > 0 && jsClickTries < 6) {
            jsClickTries++;
            final String want = navTodo.get(0);
            web.evaluateJavascript(jsClickExpr(want), null);
            uiHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    autoClickEntry();
                }
            }, 1400);
            return;
        }
        // 兜底二：把 tab 条往右拨一拨再找
        if (("dorm".equals(mode) || "repair".equals(mode)) && tabScrollTries < 8) {
            tabScrollTries++;
            web.evaluateJavascript("(function(){"
                    + "var sels=['.tab-more-right','.tab-more-right:not(.disabled)','[class*=arrowright]','[class*=ArrowRight]','.icon-keyboardarrowright'];"
                    + "for(var s=0;s<sels.length;s++){var a=document.querySelector(sels[s]);"
                    + " if(a&&!/disabled/.test(String(a.className))){a.click();return 'arrow';}}"
                    + "var it=document.querySelectorAll('.p_items,.xszm-yyfz-tab-container,.p_header');"
                    + "for(var i=0;i<it.length;i++){"
                    + " if(it[i].scrollWidth>it[i].clientWidth+4){it[i].scrollLeft+=it[i].clientWidth*0.8;return 'scroll';}"
                    + "}return 'none';})()", null);
        }
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                autoClickEntry();
            }
        }, 1600);
    }

    /* ------------------------------------------------------------------
     * 先量一次：盖一层透明罩子，罩住这次点击，读回它落在页面上的 CSS 坐标，
     * 就能反推出「设备像素 / CSS 像素」到底是多少（页面缩放、UA 切换都会影响它）。
     * 罩子会吞掉这次点击，所以不会有副作用。
     * ---------------------------------------------------------------- */

    private void startProbe() {
        tapStep = 0;
        // 记下探路前的位置：探路的那一下万一把卡片真点开了（罩子没盖住），
        // 后面几个候选值就不该再往新页面上点
        tapUrlBase = web == null || web.getUrl() == null ? "" : web.getUrl();
        doProbe();
    }

    private boolean urlMoved() {
        String now = web == null ? null : web.getUrl();
        return now != null && tapUrlBase != null && !now.equals(tapUrlBase);
    }

    private void doProbe() {
        if (web == null) return;
        // 页面已经跳走了：刚才那一下其实点成了
        if (urlMoved()) { tapSucceeded(); return; }
        if (tapStep >= PROBE_K.length) {
            tapCalibrated = true;
            tapCalK = 1f;
            realTap();
            return;
        }
        final float k = baseK() * PROBE_K[tapStep];
        final int gen = pageGen;
        web.evaluateJavascript("__TGU_TAP.probeBegin(" + px(tapX) + "," + px(tapY) + ")",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (web == null || gen != pageGen) return;
                        tapAt(tapX, tapY, k);
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (gen != pageGen) return;
                                readProbe();
                            }
                        }, 400);
                    }
                });
    }

    private void readProbe() {
        if (web == null) return;
        web.evaluateJavascript("__TGU_TAP.probeRead()", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                boolean hit = false;
                float ox = 0, oy = 0;
                try {
                    JSONObject o = new JSONObject(unwrap(value));
                    hit = o.optInt("hit") == 1;
                    ox = (float) o.optDouble("x", 0);
                    oy = (float) o.optDouble("y", 0);
                } catch (Exception ignored) { }
                if (web != null) web.evaluateJavascript("__TGU_TAP.probeEnd()", null);

                // 没接到落点、但页面动了：说明罩子没盖住，那一下真点开了
                if (!hit && urlMoved()) { tapSucceeded(); return; }

                if (hit) {
                    tapCalK = clampK(PROBE_K[tapStep] * ratio(tapX, ox, tapY, oy));
                    tapCalibrated = true;
                    tapNote = "";
                    realTap();
                } else if (tapStep + 1 < PROBE_K.length) {
                    tapStep++;
                    doProbe();
                } else {
                    // 怎么试都没落点：用估算值直接点，至少不会卡在这里
                    tapCalibrated = true;
                    tapCalK = 1f;
                    tapNote = "触摸没进到网页";
                    realTap();
                }
            }
        });
    }

    /** 想让点击落在 ix，实际落在 ox，两者的比值就是换算系数的修正量 */
    private float ratio(float ix, float ox, float iy, float oy) {
        float rx = ox > 4 ? ix / ox : 0;
        float ry = oy > 4 ? iy / oy : 0;
        float r = (rx > 0 && ry > 0) ? (rx + ry) / 2f : (rx > 0 ? rx : (ry > 0 ? ry : 1f));
        if (!(r > 0.05f) || r > 20f) r = 1f;
        return r;
    }

    private float clampK(float v) {
        return Math.max(0.05f, Math.min(4f, v));
    }

    /**
     * 点之前重新量一次位置：大厅会懒加载、会滚动，几百毫秒前的坐标可能已经偏了。
     * 量不到入口就停手（页面多半已经跳走了），绝不拿旧坐标硬点。
     */
    private void realTap() {
        if (web == null) return;
        tapTries++;
        final int gen = pageGen;
        web.evaluateJavascript("__TGU_TAP.find(" + wantsJs() + ")",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (web == null || gen != pageGen) return;
                        try {
                            JSONObject o = new JSONObject(unwrap(value));
                            float x = (float) o.optDouble("x", 0);
                            float y = (float) o.optDouble("y", 0);
                            if (o.optInt("ok") != 1 || x < 1 || y < 1) { abortTap(); return; }
                            // 位置挪得太远，说明已经不是刚才那张卡片了
                            if (Math.abs(x - tapX) > 140 || Math.abs(y - tapY) > 140) { abortTap(); return; }
                            tapX = x;
                            tapY = y;
                        } catch (Exception e) {
                            abortTap();
                            return;
                        }
                        doRealTap();
                    }
                });
    }

    private void abortTap() {
        tapBusy = false;
        tapUrlBase = web == null || web.getUrl() == null ? "" : web.getUrl();
        retryFind();
    }

    private void doRealTap() {
        if (web == null) return;
        final int gen = pageGen;

        // 同一页同一入口最多点两轮（一轮里可能重试 3 下），防止门户原地刷新时来回点
        if (tapTries == 1) {
            String key = tapLabel + "@" + pathOf(web.getUrl());
            Integer seen = tapSeen.get(key);
            int n = seen == null ? 0 : seen.intValue();
            if (n >= 2) {
                tapBusy = false;
                clickTries = 15;
                return;
            }
            tapSeen.put(key, Integer.valueOf(n + 1));
        }

        tapUrlBase = web.getUrl() == null ? "" : web.getUrl();
        web.evaluateJavascript("__TGU_TAP.fbArm();__TGU_TAP.fbClear()", null);
        web.evaluateJavascript("__TGU_TAP.opLen()", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                try {
                    tapOpBase = Integer.parseInt(unwrap(value).trim());
                } catch (Exception e) {
                    tapOpBase = -1;
                }
                if (web == null || gen != pageGen) return;
                tapAt(tapX, tapY, baseK() * tapCalK);
                // 报修/宿舍：门户是 SPA，换路由时地址比对不一定及时，点完就直接走下一步
                stepMode = "repair".equals(mode) || "dorm".equals(mode);
                final boolean stepwise = stepMode;
                uiHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        // 连点几步的流程：点完就认为这一步完成，直接走下一步。
                        // 注意不能在这里判 gen——路由一换 WebView 会再报一次 onPageFinished，gen 变了就把这一步丢了。
                        if (stepwise) { tapSucceeded(); return; }
                        if (gen != pageGen) return;
                        verifyTap();
                    }
                }, stepwise ? 2000 : 1300);
            }
        });
    }

    private void verifyTap() {
        if (web == null) return;
        web.evaluateJavascript("__TGU_TAP.state()", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                String url = "";
                int op = -1;
                boolean fbHit = false;
                float fx = 0, fy = 0;
                try {
                    JSONObject o = new JSONObject(unwrap(value));
                    url = o.optString("u", "");
                    op = o.optInt("o", -1);
                    JSONObject f = o.optJSONObject("f");
                    if (f != null && f.optInt("hit") == 1) {
                        fbHit = true;
                        fx = (float) f.optDouble("x", 0);
                        fy = (float) f.optDouble("y", 0);
                    }
                } catch (Exception ignored) { }
                android.util.Log.i("tgu", "verify url=" + shortUrl(url) + " base=" + shortUrl(tapUrlBase));
                boolean moved = (!url.isEmpty() && !url.equals(tapUrlBase))
                        || (tapOpBase >= 0 && op > tapOpBase);
                if (moved) { tapSucceeded(); return; }
                // 报修/宿舍这种连点几步的：点了 3 次还没换路由也先把这一步放过，别把整条流程卡死
                if (stepMode && tapTries >= 3) { tapSucceeded(); return; }

                // 点到了页面、但落点偏了：只有「两个轴按同一比例偏」才是换算系数不对；
                // 只偏一个轴多半是页面滚了，再按比例改反而会越改越歪，那种情况交给重试里的重新定位
                if (fbHit && tapTries < 3) {
                    float off = Math.max(Math.abs(fx - tapX), Math.abs(fy - tapY));
                    if (off > 12f) {
                        float rx = fx > 4 ? tapX / fx : 0;
                        float ry = fy > 4 ? tapY / fy : 0;
                        boolean scaleLike = rx > 0.2f && ry > 0.2f
                                && Math.max(rx, ry) / Math.min(rx, ry) < 1.35f;
                        if (scaleLike) {
                            tapCalK = clampK(tapCalK * (rx + ry) / 2f);
                            tapCalibrated = true;
                            tapNote = "落点偏 " + Math.round(off) + " px";
                        } else {
                            tapNote = "落点偏 " + Math.round(off) + " px（页面滚动）";
                        }
                    } else {
                        tapNote = "点中了但门户没反应";
                    }
                } else if (!fbHit && tapTries < 3) {
                    tapNote = "这一下没落到网页上";
                }
                if (tapTries < 3) { realTap(); return; }
                // 三次真实点击都没反应，退回合成 click 试一次（有的页面其实认）
                jsClickFallback();
            }
        });
    }

    private void tapSucceeded() {
        tapBusy = false;
        String who = (tapLabel == null || tapLabel.isEmpty()) ? entryName() : tapLabel;
        // 这一步点开了：从待办里划掉（连同它之前的），避免导航栏里的同名文字再被点一次
        for (int i = navTodo.size() - 1; i >= 0; i--) {
            String w = navTodo.get(i);
            if (who.indexOf(w) >= 0 || w.indexOf(who) >= 0) { navTodo.subList(0, i + 1).clear(); break; }
        }
        // 门户的「首页 → 办事大厅 → 学工服务」是 SPA 路由，换路由不会触发 onPageFinished，
        // 所以报修/宿舍这种要连点几步的，这里自己接着走（最多 4 步），别点一下就停。
        navSteps++;
        jsFirstTries = 0;
        jsClickTries = 0;
        android.util.Log.i("tgu", "tap ok: " + tapLabel + ", left " + navTodo.toString());
        boolean multi = ("repair".equals(mode) || "dorm".equals(mode));
        if (multi && navSteps < 8) {
            clickTries = 0;
            progressMsg("已点开「" + who + "」，继续往里走");
            uiHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    autoClickEntry();
                }
            }, 2500);
            return;
        }
        clickTries = 15;
        progressMsg("已点开「" + who + "」，等它跳转");
    }

    private void jsClickFallback() {
        if (web == null) {
            tapBusy = false;
            return;
        }
        web.evaluateJavascript("__TGU_TAP.click(" + wantsJs() + ")",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        final String label = unwrap(value);
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (web == null) return;
                                String now = web.getUrl();
                                if (now != null && !now.equals(tapUrlBase)) {
                                    tapSucceeded();
                                } else {
                                    giveUp(label);
                                }
                            }
                        }, 1800);
                    }
                });
    }

    private void giveUp(String label) {
        tapBusy = false;
        clickTries = 15;
        String who = (label != null && !label.isEmpty() && !"null".equals(label)) ? label : tapLabel;
        if (who == null || who.isEmpty() || "null".equals(who)) who = entryName();
        String why = (tapNote == null || tapNote.isEmpty()) ? "" : "（" + tapNote + "）";
        progressMsg("「" + who + "」需要手动点一下" + why);
    }

    /** 设备像素 / CSS 像素 的估算值：屏幕密度 × WebView 页面缩放 */
    private float baseK() {
        float d = 1f;
        try {
            d = getResources().getDisplayMetrics().density;
        } catch (Throwable ignored) { }
        float s = 1f;
        try {
            float g = web == null ? 1f : web.getScale();
            if (g > 0.05f && g < 10f) s = g;
        } catch (Throwable ignored) { }
        float k = d * s;
        if (!(k > 0.05f) || k > 20f) k = 1f;
        return k;
    }

    private String px(float v) {
        return String.valueOf(Math.round(v));
    }

    /**
     * 用真实触摸事件点这个 CSS 坐标。
     * dispatchTouchEvent 用的是 View 自己的坐标系：CSS px × k，不加工具栏高度；
     * k 由 probe 量出来（tapCalK 是修正系数），所以页面缩放变了也不会点歪。
     */
    private void tapAt(float cssX, float cssY, float k) {
        if (web == null) return;
        try {
            float x = cssX * k;
            float y = cssY * k;
            long t = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
            down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(down);
            down.recycle();
            MotionEvent up = MotionEvent.obtain(t, t + 55, MotionEvent.ACTION_UP, x, y, 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(up);
            up.recycle();
        } catch (Throwable ignored) { }
    }

    /** 已经点过入口之后再抓（不受 autoStarted 限制） */
    private void scheduleAutoGrab2() {
        if ("repair".equals(mode)) return;
        autoStarted = false;
        autoTries = 0;
        scheduleAutoGrab();
    }

    /**
     * 报修表单用的一段脚本：
     *  1) 有预填内容就写进对应的输入框；
     *  2) 下拉框按「瀑布流」补：用户选了「水电工」这类父项后，后面还空着的子项自动选第一个有效值，
     *     子项一变又可能带出下一级，所以监听 change / DOM 变化，连着补几轮。
     * 只填空着的、可见的、没禁用的下拉，不覆盖用户已经选好的东西。
     */
    /** 报修页的自动填写脚本在 assets/www/repair.js（单独一个文件，方便在浏览器里验） */
    private void injectRepairFill(String prefill) {
        if (web == null) return;
        if (repairJs == null || repairJs.isEmpty()) return;
        String pj = (prefill == null || prefill.isEmpty()) ? "{}" : prefill;
        web.evaluateJavascript(repairJs + "\n;__TGU_REPAIR_FILL(" + pj + ")", null);
    }
    /**
     * 报修类型是「某某类-什么工 → 具体问题」两级，得让人自己选：
     * 先从门户的代码表里把选项读出来，弹两个列表（先选类-工，再选问题），选完写回页面。
     * 只处理还空着的「报修类型」；用户已经选过就不打扰。
     */
    private void pickRepairType() {
        if (web == null || repairTypePicked) return;
        web.evaluateJavascript("__TGU_REPAIR_LOAD_OPTIONS()", null);
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (web == null) return;
                web.evaluateJavascript("JSON.stringify(window.__tguTrees||null)",
                        new android.webkit.ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                onRepairOptions(unwrap(value));
                            }
                        });
            }
        }, 1600);
    }

    private void onRepairOptions(String json) {
        if (web == null || repairTypePicked) return;
        JSONArray trees;
        try {
            trees = new JSONArray(json);
        } catch (Exception e) {
            return;
        }
        JSONObject target = null;
        for (int i = 0; i < trees.length(); i++) {
            JSONObject t = trees.optJSONObject(i);
            if (t == null) continue;
            String cap = t.optString("cap", "") + t.optString("name", "");
            if (!cap.matches(".*(类型|项目).*") && !cap.contains("XMDM")) continue;
            String cur = t.optString("text", "");
            if (cur != null && !cur.isEmpty() && !cur.contains("请选择")) continue;  // 已经选过
            target = t;
            break;
        }
        if (target == null) return;
        JSONArray leaves = target.optJSONArray("leaves");
        if (leaves == null || leaves.length() == 0) return;

        repairTypePicked = true;
        final String cap = target.optString("cap", "");
        // 按「某某类-什么工」分组：路径的第一段
        final java.util.LinkedHashMap<String, java.util.List<JSONObject>> groups =
                new java.util.LinkedHashMap<String, java.util.List<JSONObject>>();
        for (int i = 0; i < leaves.length(); i++) {
            JSONObject l = leaves.optJSONObject(i);
            if (l == null) continue;
            String path = l.optString("path", l.optString("name", ""));
            String[] seg = path.split("/");
            String head = seg.length > 1 ? seg[0] : "其他";
            java.util.List<JSONObject> list = groups.get(head);
            if (list == null) { list = new java.util.ArrayList<JSONObject>(); groups.put(head, list); }
            list.add(l);
        }
        final String[] heads = groups.keySet().toArray(new String[0]);
        if (heads.length == 0) return;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(WebLoginActivity.this)
                        .setTitle("选报修类型（1/2）：哪一类")
                        .setItems(heads, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                showRepairProblems(cap, heads[which], groups.get(heads[which]));
                            }
                        })
                        .setNegativeButton("我自己点", null)
                        .show();
            }
        });
    }

    private void showRepairProblems(final String cap, String head,
                                    final java.util.List<JSONObject> list) {
        final String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            JSONObject l = list.get(i);
            String path = l.optString("path", l.optString("name", ""));
            int p = path.lastIndexOf('/');
            labels[i] = p >= 0 ? path.substring(p + 1) : path;
        }
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(WebLoginActivity.this)
                        .setTitle("选报修类型（2/2）：" + head)
                        .setItems(labels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                JSONObject l = list.get(which);
                                final String id = l.optString("id", "");
                                final String name = l.optString("name", "");
                                if (web == null || id.isEmpty()) return;
                                web.evaluateJavascript("__TGU_REPAIR_SET(" + JSONObject.quote(cap) + ","
                                        + JSONObject.quote(id) + "," + JSONObject.quote(name) + ")", null);
                                progressMsg("报修类型已选：" + labels[which]);
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
    }

    /** 报修页填完之后，把「报了哪一类、选了哪个子项」回读出来提示用户 */
    private void reportRepairPicked() {
        if (web == null) return;
        web.evaluateJavascript("(function(){var a=window.__tguRepairPicked||[];"
                + "return a.length?JSON.stringify(a):'';})()",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        String s = unwrap(value);
                        if (s == null || s.isEmpty() || "null".equals(s) || "[]".equals(s)) return;
                        try {
                            JSONArray arr = new JSONArray(s);
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < arr.length(); i++) {
                                if (sb.length() > 0) sb.append("；");
                                sb.append(arr.getString(i));
                            }
                            toastLong("已按宿舍报修自动选好：" + sb);
                        } catch (Exception ignored) { }
                    }
                });
    }

    private void retryAutoGrab() {
        // 注意：交给手动之后轮询必须继续——用户自己点进宿舍卫生页，靠的就是这个轮询去抓
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                autoGrabOnce();
            }
        }, 2500);
    }

    private void onExtracted(String value) {
        String json = unwrap(value);
        try {
            new JSONObject(json);
        } catch (Exception e) {
            json = "{\"ok\":false,\"courses\":[],\"dorm\":[],\"raw\":\"\",\"caps\":[]}";
        }
        // 无论抓到什么都带回 H5，由界面决定是「已导入」还是「把原文发我」
        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, json);
        setResult(RESULT_OK, data);
        finish();
    }

    /**
     * 把学工号 / 密码填进学校自己的登录表单并提交。
     * 门户是 SPA + 302 链，登录框常常晚一步才出现，所以最多重试 12 次（每次 1.6s）。
     * 只读登录框、只写登录框；提交成功后立刻把内存里的密码清掉。
     */
    private void autofillOnce() {
        if (submitted || loginUser.isEmpty() || loginPass.isEmpty()) return;
        if (autofillTries >= 12) return;
        autofillTries++;

        final String u = loginUser;
        final String p = loginPass;

        String js = "(function(u,p){try{"
                + "var f=document.querySelector('#username')||document.querySelector('input[name=username]')"
                + "||document.querySelector('input[name=account]')||document.querySelector('input[id=account]')"
                + "||document.querySelector('input[type=text]');"
                + "var w=document.querySelector('#password')||document.querySelector('input[type=password]');"
                + "if(!f||!w)return 'noform';"
                + "f.value=u;w.value=p;"
                + "['input','change'].forEach(function(t){"
                + "f.dispatchEvent(new Event(t,{bubbles:true}));"
                + "w.dispatchEvent(new Event(t,{bubbles:true}));});"
                + "var vis=function(el){if(!el)return false;var s=getComputedStyle(el);return s.display!=='none'&&s.visibility!=='hidden'&&el.getBoundingClientRect().width>2;};"
                + "if(vis(document.querySelector('#captcha,input[name=captcha],input[name=verifyCode],input[name=validateCode]'))||vis(document.querySelector('#captchaImg')))return 'captcha';"
                + "var b=document.querySelector('#login_submit,.login-btn,#fm1 input[type=submit],input[type=submit],button[type=submit],.btn-submit');"
                + "if(b){b.click();return 'click';}"
                + "if(w.form){w.form.submit();return 'form';}return 'noform';"
                + "}catch(e){return 'err';}})(" + JSONObject.quote(u) + "," + JSONObject.quote(p) + ")";

        web.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                String r = unwrap(value);
                if ("noform".equals(r)) {
                    uiHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            autofillOnce();
                        }
                    }, 1600);
                } else if ("captcha".equals(r)) {
                    progressMsg("这页有验证码，填完验证码再点登录");
                    loginPass = "";
                } else if ("click".equals(r) || "form".equals(r)) {
                    submitted = true;
                    loginPass = "";
                    progressMsg("已填入并提交，等页面跳转");
                    if (autoMode) scheduleAutoGrab();
                } else if ("err".equals(r)) {
                    progressMsg("自动填写被拦，请手动登录");
                    loginPass = "";
                }
            }
        });
    }

    /** evaluateJavascript 回传的是 JSON 字面量，字符串会多一层引号 */
    private String unwrap(String value) {
        if (value == null) return "{}";
        String v = value.trim();
        if (v.length() >= 2 && v.charAt(0) == '"' && v.charAt(v.length() - 1) == '"') {
            try {
                return new JSONArray("[" + v + "]").getString(0);
            } catch (Exception ignored) {
                return v;
            }
        }
        return v;
    }

    private void copy(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("tgu-page", text));
        progressMsg("已复制，发给我就行");
    }

    private void toastLong(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private String readAsset(String name) {
        try {
            InputStream in = getAssets().open(name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    protected void onDestroy() {
        captchaHandling = false;
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
