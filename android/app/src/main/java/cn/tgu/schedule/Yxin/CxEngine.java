package cn.tgu.schedule.Yxin;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 隐藏刷课内核：起一个不可见的 WebView 停在 mooc1.chaoxing.com，
 * 逐章打开 studentstudy 页，直接读页面自己渲染出来的 window.mArg，
 * 再跑视频心跳 / 文档任务。请求全部来自页面本身，不跳转、不露 UI。
 */
final class CxEngine {

    private CxEngine() { }

    private static WebView web;
    private static final Handler H = new Handler(Looper.getMainLooper());

    private static String curCourseId = "", curClazzId = "", curName = "";
    private static float curRate = 1.5f;
    private static List<String> chs = new ArrayList<String>();
    private static int idx;
    private static int sumTotal, sumPassed, sumVideo, sumDoc, sumFail;
    private static String enc = "";
    private static boolean booted, finished;

    @SuppressLint("SetJavaScriptEnabled")
    static void start(final Context ctx, final String courseId, final String clazzid,
                      final float rate, final String name) {
        curCourseId = courseId;
        curClazzId = clazzid;
        curName = name == null ? "" : name;
        curRate = rate <= 0 ? 1.5f : rate;
        chs = new ArrayList<String>();
        idx = 0;
        sumTotal = sumPassed = sumVideo = sumDoc = sumFail = 0;
        enc = Long.toHexString(System.currentTimeMillis());
        booted = false;
        finished = false;

        H.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (web == null) {
                        WebView w = new WebView(ctx.getApplicationContext());
                        WebSettings s = w.getSettings();
                        s.setJavaScriptEnabled(true);
                        s.setDomStorageEnabled(true);
                        s.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/118.0.0.0 Safari/537.36");
                        android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                        cm.setAcceptCookie(true);
                        cm.setAcceptThirdPartyCookies(w, true);
                        cm.flush();
                        w.setVisibility(View.INVISIBLE);
                        w.addJavascriptInterface(new Bridge(), "TguCxBridge");
                        w.setWebViewClient(new WebViewClient() {
                            @Override
                            public void onPageFinished(WebView v, String url) {
                                onLoaded(v, url);
                            }
                        });
                        web = w;
                    }
                    CxStudy.setRun(true, curCourseId, "读取章节…", "init", 0, 0);
                    web.loadUrl("https://mooc1.chaoxing.com/mycourse/studentstudy?courseId=" + courseId
                            + "&clazzid=" + clazzid + "&enc=" + enc + "&mooc2=1&openc=" + enc.substring(0, 6));
                } catch (Throwable t) {
                    RunLog.w("cxengine start fail " + t);
                }
            }
        });
    }

    private static void onLoaded(WebView v, String url) {
        try {
            RunLog.i("cxengine loaded " + shortUrl(url));
            if (url == null || !url.contains("chaoxing")) return;
            if (url.contains("antispider") || url.contains("verify")) {
                CxStudy.setRun(false, curCourseId, "学习通要求人机验证", "verify", 0, 0);
                RunLog.w("cxengine antispider " + url);
                try {
                    final MainActivity act = MainActivity.INSTANCE;
                    if (act != null) act.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            try {
                                android.content.Intent i = new android.content.Intent(act, CxWebActivity.class);
                                i.putExtra("url", "https://mooc1.chaoxing.com/visit/courses");
                                i.putExtra("title", "学习通验证");
                                act.startActivity(i);
                            } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable ignored) { }
                return;
            }

            if (!booted) {
                booted = true;
                inject(v);
                v.evaluateJavascript("(function(){return window.__tguChapters ? window.__tguChapters("
                        + JSONObject.quote(curCourseId) + "," + JSONObject.quote(curClazzId)
                        + ") : 0;})()", null);
                H.postDelayed(new Runnable() {
                    @Override
                    public void run() { fetchChapters(); }
                }, 3000);
                return;
            }
            if (chs.size() > 0 && url.contains("chapterId=")) {
                readMargAndRun(v);
            }
        } catch (Throwable t) {
            RunLog.w("cxengine onLoaded fail " + t);
        }
    }

    private static void fetchChapters() {
        if (web == null) return;
        web.evaluateJavascript("(function(){return JSON.stringify(window.__tguChs||[]);})()",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String v) {
                        try {
                            String raw = v;
                            if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                                raw = raw.substring(1, raw.length() - 1).replace("\\\"", "\"");
                            }
                            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
                            chs.clear();
                            for (int i = 0; i < arr.length(); i++) chs.add(arr.optString(i));
                            RunLog.i("cxengine chapters=" + chs.size());
                            nextChapter();
                        } catch (Throwable t) {
                            RunLog.w("cxengine fetchChapters fail " + t);
                        }
                    }
                });
    }

    private static void nextChapter() {
        if (web == null) return;
        if (idx >= chs.size()) {
            if (finished) return;
            finished = true;
            JSONObject o = new JSONObject();
            try {
                o.put("ok", true);
                o.put("course", curName);
                o.put("total", sumTotal);
                o.put("passed", sumPassed);
                o.put("okVideo", sumVideo);
                o.put("okDoc", sumDoc);
                o.put("failed", sumFail);
            } catch (Throwable ignored) { }
            CxStudy.setRun(false, curCourseId, "完成", "done", sumPassed, sumTotal);
            RunLog.i("cxengine finish " + o);
            return;
        }
        String ch = chs.get(idx++);
        CxStudy.setRun(true, curCourseId, "第 " + idx + "/" + chs.size() + " 章", "chapter", sumPassed, sumTotal);
        web.loadUrl("https://mooc1.chaoxing.com/mycourse/studentstudy?courseId=" + curCourseId
                + "&clazzid=" + curClazzId + "&chapterId=" + ch + "&enc=" + enc + "&mooc2=1&openc=" + enc.substring(0, 6));
    }

    private static void readMargAndRun(WebView v) {
        v.evaluateJavascript("(function(){try{return JSON.stringify(window.mArg||null);}catch(e){return 'null';}})()",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String vv) {
                        try {
                            if (vv == null || vv.equals("null") || vv.length() < 10) {
                                nextChapter();
                                return;
                            }
                            String raw = vv;
                            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                                raw = raw.substring(1, raw.length() - 1)
                                        .replace("\\\"", "\"").replace("\\\\", "\\");
                            }
                            if (web == null) return;
                            inject(web);
                            web.evaluateJavascript("(function(){return window.__tguDoChapter ? window.__tguDoChapter("
                                    + JSONObject.quote(raw) + "," + JSONObject.quote(curCourseId) + ","
                                    + JSONObject.quote(curClazzId) + "," + curRate + ","
                                    + JSONObject.quote(curName) + ") : 0;})()", null);
                        } catch (Throwable t) {
                            RunLog.w("cxengine marg fail " + t);
                            nextChapter();
                        }
                    }
                });
    }

    private static void inject(WebView v) {
        try {
            String js = asset(v.getContext(), "www/cxrun.js");
            if (!js.isEmpty()) v.evaluateJavascript(js, null);
        } catch (Throwable t) {
            RunLog.w("cxengine inject fail " + t);
        }
    }

    private static String asset(Context ctx, String path) {
        try {
            InputStream in = ctx.getAssets().open(path);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String shortUrl(String u) {
        if (u == null) return "";
        int q = u.indexOf('?');
        return q > 0 ? u.substring(0, q) : u;
    }

    /** H5 进度回调 */
    public static final class Bridge {
        @JavascriptInterface
        public void progress(String json) {
            try {
                JSONObject o = new JSONObject(json);
                CxStudy.setRun(true, o.optString("course", curName), o.optString("item", ""),
                        o.optString("kind", ""), o.optInt("done", 0), o.optInt("total", 0));
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface
        public void chapterDone(String json) {
            try {
                JSONObject o = new JSONObject(json);
                sumTotal += o.optInt("total", 0);
                sumPassed += o.optInt("passed", 0);
                sumVideo += o.optInt("okVideo", 0);
                sumDoc += o.optInt("okDoc", 0);
                sumFail += o.optInt("failed", 0);
                RunLog.i("cxengine chapter done " + json);
            } catch (Throwable ignored) { }
            H.postDelayed(new Runnable() {
                @Override
                public void run() { nextChapter(); }
            }, 800);
        }
    }
}
