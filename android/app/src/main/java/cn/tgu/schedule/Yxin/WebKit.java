package cn.tgu.schedule.Yxin;

import android.annotation.SuppressLint;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * WebView 统一调参：缩放、视口、UA（手机版 / 电脑版）、文件上传。
 *
 * 学校门户（学工 / 教务）是桌面端 SPA，默认 UA 保持电脑版；
 * 需要时可在页面里切「手机版」重新加载。
 */
final class WebKit {

    static final String UA_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/118.0.0.0 Safari/537.36";
    static final String UA_MOBILE =
            "Mozilla/5.0 (Linux; Android 14; SM-G9900) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/118.0.0.0 Mobile Safari/537.36";

    /** 放宽视口 + 允许双指缩放：页面自己写了 user-scalable=no 也能放大 */
    static final String VIEWPORT_JS =
            "(function(){try{var c='width=device-width, initial-scale=1, minimum-scale=0.5, "
                    + "maximum-scale=4, user-scalable=yes';var m=document.querySelector('meta[name=viewport]');"
                    + "if(m){m.setAttribute('content',c);}else{var e=document.createElement('meta');"
                    + "e.setAttribute('name','viewport');e.setAttribute('content',c);"
                    + "document.head.appendChild(e);}}catch(e){}})();";

    private WebKit() { }

    @SuppressLint("SetJavaScriptEnabled")
    static void tune(WebView web, boolean mobile) {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        // 缩放：能双指放大，但不显示那对丑陋的 +/-
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        try {
            s.setUserAgentString(mobile ? UA_MOBILE : UA_DESKTOP);
        } catch (Throwable ignored) { }
    }

    /** 页面加载完后放宽视口，解决「不能放大」，并把结果记进运行日志 */
    static void relaxViewport(WebView web) {
        try {
            web.evaluateJavascript(VIEWPORT_JS, null);
            web.evaluateJavascript(
                    "(function(){var m=document.querySelector('meta[name=viewport]');"
                            + "return m?m.getAttribute('content'):'none';})()",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            RunLog.i("viewport: " + v);
                        }
                    });
        } catch (Throwable ignored) { }
    }
}
