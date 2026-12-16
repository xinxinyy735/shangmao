package cn.tgu.schedule.Yxin;

import android.app.Activity;
import org.json.JSONObject;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * 学习通作业 / 考试的网页容器。
 *
 * 用途：学习通通知里的 attachment.att_web.url（形如
 * https://mooc1-api.chaoxing.com/examApi/intoexamorwork?taskrefId=…&workOrExam=exam&enc=…）
 * 直接在带登录态的 WebView 里打开，用户就能答题、提交——和官方 App 里点作业一样。
 *
 * 登录态来自 Cx 保存的 cookies，这里按 chaoxing 各子域写入 CookieManager。
 */
public class CxWebActivity extends Activity {

    private WebView web;
    private final android.os.Handler H = new android.os.Handler(android.os.Looper.getMainLooper());

    /** 取页面上的验证码图（canvas 转 base64）交给 OCR */
    private void autoSolveCaptcha() {
        if (web == null) return;
        String js = "(function(){"
                + "var i=document.querySelector('img[src*=verifyCode],img[src*=captcha],img[id*=img],img[src*=validate]');"
                + "if(!i)return 'noimg';"
                + "try{var c=document.createElement('canvas');c.width=i.naturalWidth||i.width;c.height=i.naturalHeight||i.height;"
                + "c.getContext('2d').drawImage(i,0,0);"
                + "var d=c.toDataURL('image/png').split(',')[1];"
                + "if(window.TguCap){window.TguCap.solve(d);return 'sent';}return 'nobridge';}catch(e){return 'err:'+e;}})()";
        web.evaluateJavascript(js, new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { RunLog.i("cx captcha grab " + v); }
        });
    }
    /** 学习通 9010 验证页：自动取图 → 阿里云识别 → 回填并提交 */

    /** 刷课桥：脚本进度直接写进 CxStudy 状态，学习页动画就能跟着动 */
    public class RunBridge {
        @android.webkit.JavascriptInterface
        public void progress(final String json) {
            try {
                org.json.JSONObject o = new org.json.JSONObject(json);
                CxStudy.setRun(true, o.optString("course", ""), o.optString("item", ""),
                        o.optString("kind", ""), o.optInt("done", 0), o.optInt("total", 0));
            } catch (Throwable ignored) { }
        }

        @android.webkit.JavascriptInterface
        public void finish(final String json) {
            try {
                org.json.JSONObject o = new org.json.JSONObject(json);
                int total = o.optInt("total", 0), passed = o.optInt("passed", 0);
                CxStudy.setRun(false, o.optString("course", ""),
                        o.optBoolean("ok", false) ? "完成" : ("失败：" + o.optString("msg", "")),
                        "done", passed, total);
                RunLog.i("cxweb brush finish " + json);
            } catch (Throwable ignored) { }
        }

        @android.webkit.JavascriptInterface
        public void chapterDone(final String json) {
            RunLog.i("cxweb chapter " + json);
        }
    }

    /** 在真实会话页面里注入 cxrun.js 并开刷（页面会自己消失到后台） */
    private void autoBrush(String cid, String name, float rate) {
        if (web == null || cid == null || cid.isEmpty()) return;
        try {
            java.io.InputStream in = getAssets().open("www/cxrun.js");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            String js = new String(bo.toByteArray(), "UTF-8");
            web.evaluateJavascript(js, null);
            String clz = getIntent() == null ? "" : getIntent().getStringExtra("clazzid");
            String run = "(function(){if(window.__tguRunCourse){window.__tguRunCourse("
                    + org.json.JSONObject.quote(cid) + "," + org.json.JSONObject.quote(clz == null ? "" : clz)
                    + "," + rate + "," + org.json.JSONObject.quote(name == null ? "" : name)
                    + ");return 'go';}return 'nofn';})()";
            web.evaluateJavascript(run, null);
            RunLog.i("cxweb brush start " + cid);
            moveTaskToBack(true);
        } catch (Throwable t) {
            RunLog.w("cxweb brush fail " + t);
        }
    }
    public class CaptchaBridge {
        @android.webkit.JavascriptInterface
        public void solve(final String b64) {
            new Thread(new Runnable() {
                @Override public void run() {
                    String code = null;
                    try {
                        byte[] png = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                        code = AliyunOcr.recognize(CxWebActivity.this, png);
                    } catch (Throwable t) { RunLog.w("cx captcha decode fail " + t); }
                    final String c2 = code;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (web == null || c2 == null) return;
                            String js = "(function(){var v=" + org.json.JSONObject.quote(c2) + ";"
                                    + "var i=document.querySelector('input[name*=verify],input[name*=captcha],#verify,#captcha,input[type=text]');"
                                    + "if(i){i.value=v;i.dispatchEvent(new Event('input',{bubbles:true}));}"
                                    + "var b=document.querySelector('input[type=submit],button[type=submit],.btn,input[type=button]');"
                                    + "if(b){b.click();return 'submitted';}return 'filled';})()";
                            web.evaluateJavascript(js, null);
                            RunLog.i("cx captcha solved " + c2);
                        }
                    });
                }
            }).start();
        }
    }

    private FileChooser fileChooser;
    private boolean reloginStarted;
    private String signHome;
    private boolean signReturned;
    private boolean desktopSwitched;
    private boolean mobileNow;
    private int idleTicks;
    private boolean antiShown;
    private String courseName = "";
    private String courseId = "";
    private final android.os.Handler studyHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable studyTicker;
    private static final int REQ_FILE = 4101;

    /** 抓页面自己发出的学习心跳（multimedia/log），用于确定上报参数 */
    private static final String LOG_HOOK_JS =
            "(function(){if(window.__tguLogHook)return 'skip';window.__tguLogHook=1;"
            + "var ox=window.XMLHttpRequest;function wrap(){var x=new ox();var oo=x.open;"
            + "x.open=function(m,u){try{if(String(u).indexOf('multimedia/log')>=0){window.__tguLogs=window.__tguLogs||[];"
            + "window.__tguLogs.push(String(u).slice(0,600));}}catch(e){}return oo.apply(x,arguments);};return x;}"
            + "window.XMLHttpRequest=wrap;"
            + "window.__tguDumpLogs=function(){return JSON.stringify((window.__tguLogs||[]).slice(-3));};"
            + "return 'hooked';})();";
    /** 刷课探针：只做「识别页面 + 播视频 + 报进度」，不碰答题 */
    private static final String STUDY_JS =
            "(function(){try{"
            + "var out={url:location.href.slice(0,60)};"
            + "function walk(w,fn){try{fn(w.document);}catch(e){}"
            + "try{for(var i=0;i<w.frames.length;i++){try{walk(w.frames[i],fn);}catch(e){}}}catch(e){} }"
            + "function vids(w){var a=[];try{a=[].slice.call(w.document.querySelectorAll('video'));}catch(e){}"
            + "try{for(var i=0;i<w.frames.length;i++){try{a=a.concat(vids(w.frames[i]));}catch(e){}}}catch(e){}return a;}"
            + "var vs=vids(window);out.videos=vs.length;"
            // 弹题 / 章节测验：选第一项并提交（每 3 秒检查一次，答过就不再点）
            + "var answered=0,submitted=0;"
            + "walk(window,function(d){"
            + "try{"
            + "var vv=d.querySelector('video');"
            + "if(vv&&!vv.__tguEndHook){vv.__tguEndHook=1;"
            + "vv.addEventListener('ended',function(){try{window.top.__tguEnd=1;}catch(e){}});"
            + "vv.addEventListener('timeupdate',function(){"
            + "try{if(vv.__tguLast&&vv.currentTime<vv.__tguLast-20){window.top.__tguEnd=1;}"
            + "vv.__tguLast=vv.currentTime;}catch(e){}});}"
            + "var opt=d.querySelector('.ans-videoquiz-opt li:not(.ans-videoquiz-opt-sel),.ans-videoquiz-opt label,"
            + ".videoquiz-opt li,.ans-videoquiz .opt,input[type=radio],.choice-item,.answerItem,.stem_answer .answerItem,"
            + ".questionLi li,.stem_answer li,.answerList li,.choiceList li,.answerList dd');"
            + "if(opt&&!(d.body&&d.body.dataset.tguAns)){opt.click();answered++;try{d.body.dataset.tguAns='1';}catch(e){}}"
            + "var sub=d.querySelector('.ans-videoquiz-submit,.videoquiz-submit,.ans-videoquiz-btn,.btnSubmit,"
            + "#submitBtn,.tjBtn,.completeBtn,.ans-job-submit,#answerSheet .submitBtn,.submit-check');"
            + "if(!sub){var sb=[].slice.call(d.querySelectorAll('a,button,div,span,input')).filter(function(e){"
            + "return e.offsetParent&&/^(提交|交卷|保存并提交|提交作业|提交答案|完成测验)$/.test(((e.value||e.textContent)||'').trim());})[0];sub=sb;}"
            + "if(sub&&!(d.body&&d.body.dataset.tguSub)){sub.click();submitted++;try{d.body.dataset.tguSub='1';}catch(e){}}"
            // 「手机浏览器无法记录学习信息」这类劝退弹窗：点继续/知道了/确定
            + "if(d.body&&/手机浏览器无法|为保证学习|请使用客户端/.test(d.body.innerText||'')){"
            // 诊断：把弹窗文字和它里面的按钮都记下来
            + "if(!out.modal){var mt=(d.body.innerText||'').replace(/\\s+/g,' ');"
            + "var mi=mt.indexOf('手机浏览器无法');"
            + "if(mi<0)mi=mt.indexOf('为保证学习');"
            + "out.modal=mt.slice(Math.max(0,mi),mi+90);"
            + "out.modalBtns=[].slice.call(d.querySelectorAll('a,button,div,span')).filter(function(e){"
            + "return e.offsetParent&&(e.textContent||'').trim().length<=6&&/确定|继续|知道|进入|关闭|取消|详情/.test(e.textContent||'');})"
            + ".slice(0,6).map(function(e){return (e.textContent||'').trim();});}"
            + "var dis=[].slice.call(d.querySelectorAll('a,button,div,span')).filter(function(e){"
            + "return e.offsetParent&&/^(继续|知道了|确定|我知道了|仍要继续|确定进入)$/.test((e.textContent||'').trim());})[0];"
            + "if(dis&&!d.body.dataset.tguDis){dis.click();try{d.body.dataset.tguDis='1';}catch(e){}out.dismissed=1;}}"
            // 提交后常弹「确定提交吗？」：顺手点掉
            + "var ok=d.querySelector('.ans-job-confirm,.confirmBtn,#confirmBtn,.popup-btn-ok,.layui-layer-btn0');"
            + "if(!ok){var oks=[].slice.call(d.querySelectorAll('a,button,div,span')).filter(function(e){return e.offsetParent&&/^(确定|确认|确定提交|是)$/.test((e.textContent||'').trim());})[0];ok=oks;}"
            + "if(ok&&d.body&&d.body.dataset.tguSub==='1'&&!d.body.dataset.tguOk){ok.click();try{d.body.dataset.tguOk='1';}catch(e){}}"
            + "}catch(e){}"
            + "});"
            + "out.answered=answered;out.submitted=submitted;"
            // 测验页特征：出现「题量/满分/单元测验/章节测验」就说明是测验，手机 UA 会被劝退 → 换电脑版
            + "try{var qt='';walk(window,function(d){try{qt+=(d.body?d.body.innerText:'').slice(0,400);}catch(e){}});"
            + "out.quiz=/题量|满分|单元测验|章节测验|我的答案/.test(qt)?1:0;}catch(e){}"
            // 一节播完：在顶层文档点「下一节」
            + "try{if(window.__tguEnd){out.done=1;window.__tguEnd=0;"
            + "var nx=[].slice.call(document.querySelectorAll('a,button,div,span'))"
            + ".filter(function(e){return e.offsetParent&&/^(下一节|下一个|下一章)$/.test((e.textContent||'').trim());})[0];"
            + "if(nx){out.next=1;nx.click();}}}catch(e){}"
            + "if(vs.length){var v=vs[0];"
            + "try{v.muted=true;}catch(e){}"
            + "try{v.playbackRate=window.__tguRate||1.5;}catch(e){}"
            + "try{v.play();}catch(e){}"
            + "out.t=Math.round(v.currentTime||0);out.d=Math.round(v.duration||0);out.paused=!!v.paused;"
            + "if(v.duration&&v.currentTime>v.duration-3){window.top.__tguEnd=1;}"
            // 卡在结尾（等最后一次心跳）也算播完：连续 3 次 tick 不动且已到 96%
            + "try{var st=window.__tguStall||{t:-1,n:0};"
            + "if(Math.abs(v.currentTime-st.t)<1&&v.duration&&v.currentTime>v.duration*0.95){st.n++;}else{st.n=0;}"
            + "st.t=v.currentTime;window.__tguStall=st;"
            + "if(st.n>=3){window.top.__tguEnd=1;}}catch(e){}"
            + "setInterval(function(){try{if(v.paused)v.play();}catch(e){}},4000);}"
            + "else{var pb=document.querySelector('.vjs-big-play-button,.play-btn,.video-js,"
            + ".vjs-play-control,.playerBox,#video');"
            + "if(pb){out.playClick=1;pb.click();}}"
            + "out.taskDot=document.querySelectorAll('.icon_Completed,.posCatalog_select,.ans-job-icon').length;"
            + "out.unfinished=document.querySelectorAll('.jobUnfinishCount').length;"
            + "out.chapters=document.querySelectorAll('.posCatalog_select').length;"
            + "var ac=document.querySelector('.posCatalog_active');out.chap=ac?(ac.innerText||'').replace(/\\s+/g,' ').slice(0,20):'';"
            + "if(!vs.length){"
            // 课程首页/空间页：先找直达 studentstudy 的链接
            + "var st=[].slice.call(document.querySelectorAll('a')).filter(function(a){"
            + "return a.offsetParent&&/studentstudy/.test(a.href||'');})[0];"
            + "if(st){out.enterStudy=1;st.click();}"
            // 课程 grid 页：按课程名点卡片（名字由原生通过 __tguCourse 带进来）
            // 优先按 courseId 找卡片链接（href 里带 courseId=…）
            + "if(!st&&window.__tguCid){"
            + "var byId=[].slice.call(document.querySelectorAll('a')).filter(function(a){"
            + "return a.offsetParent&&(a.href||'').indexOf('courseId='+window.__tguCid)>=0;})[0];"
            + "if(byId){out.clickCourseId=1;byId.click();st=byId;}}"
            + "if(!st&&window.__tguCourse){"
            + "var cards=[].slice.call(document.querySelectorAll('li,div,a')).filter(function(e){"
            + "return e.offsetParent&&(e.textContent||'').indexOf(window.__tguCourse)>=0"
            + "&&(e.textContent||'').length<(window.__tguCourse.length+40);});"
            + "if(cards.length){out.clickCourse=1;window.top.__tguTapCard=1;var c=cards[0];"
            + "for(var q=0;q<4&&c;q++){['mousedown','mouseup','click'].forEach(function(t){"
            + "try{c.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}});c=c.parentElement;}}}"
            // 课程首页：点「章节 / 目录」
            // 课程首页：点「章节 / 目录」
            + "if(!st&&!window.__tguCourse){var tab=[].slice.call(document.querySelectorAll('a,span,div,li')).filter(function(e){"
            + "return e.offsetParent&&/^(章节|目录|课程内容)$/.test((e.textContent||'').trim());})[0];"
            + "if(tab){out.openCatalog=1;tab.click();}}"
            + "var go=[].slice.call(document.querySelectorAll('a,span,div,button'))"
            + ".filter(function(e){return e.offsetParent&&/^(去学习|继续学习|开始学习)$/.test((e.textContent||'').trim());})[0];"
            + "if(!go){var layers=[].slice.call(document.querySelectorAll('.posCatalog_select.firstLayer'));"
            + "if(layers.length){layers.forEach(function(l){try{l.click();}catch(e){}});out.expanded=layers.length;}}"
            + "if(go){out.clicked='go';var n=go;for(var k=0;k<4&&n;k++){n.click();n=n.parentElement;}}"
            + "else if(!out.expanded){var items=[].slice.call(document.querySelectorAll('.posCatalog_select'));"
            + "var tgt=items.filter(function(e){return e.querySelector('.jobUnfinishCount');})[0];"
            + "if(tgt){var link=tgt.querySelector('a')||tgt;out.clicked='tree';link.click();}}"
            + "}"
            + "return JSON.stringify(out);"
            + "}catch(e){return 'err:'+e;}})();";

    /** 签到：学习通签到页上找「签到 / 立即签到」并点掉 */
    /** 课程网格页：抓每张卡片的「任务点进度: a/b」——只有带这个的课才需要刷 */
    private static final String GRID_JS =
            "(function(){try{var out=[];"
            + "var els=[].slice.call(document.querySelectorAll('div,li,section,article'));"
            + "for(var i=0;i<els.length;i++){var e=els[i];var t=e.innerText||'';"
            + "if(t.indexOf('任务点进度')<0)continue;"
            + "var m=t.match(/任务点进度[：:]\\s*(\\d+)\\s*\\/\\s*(\\d+)/);if(!m)continue;"
            + "var lines=t.split('\\n').map(function(x){return x.trim();}).filter(Boolean);"
            + "var name=lines[0]||'';if(!name||name.length>40)continue;"
            + "out.push({n:name,a:parseInt(m[1],10),b:parseInt(m[2],10)});}"
            // 去重（保留最外层一张卡）
            + "var seen={},res=[];for(var j=0;j<out.length;j++){var k=out[j].n+'|'+out[j].a+'/'+out[j].b;"
            + "if(seen[k])continue;seen[k]=1;res.push(out[j]);}"
            + "return JSON.stringify(res);}catch(e){return 'err:'+e;}})();";
    private static final String SIGN_JS =
            "(function(){try{"
            + "var out={url:location.href.slice(0,60)};"
            + "var els=[].slice.call(document.querySelectorAll('a,button,div,span,li'));"
            + "var btn=els.filter(function(e){return e.offsetParent&&/^(签到|立即签到|去签到|参加签到|开始签到)$/"
            + ".test((e.textContent||'').trim());})[0];"
            + "if(btn){out.clicked=(btn.textContent||'').trim();btn.click();}"
            + "var done=document.body?(document.body.innerText||''):'';"
            + "out.state=/签到成功|已签到|签到已完成|success/.test(done)?'ok':'wait';"
            + "return JSON.stringify(out);"
            + "}catch(e){return 'err:'+e;}})();";

    private ProgressBar bar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final boolean autofill = getIntent() != null && getIntent().getBooleanExtra("autofill", false);
        final boolean study = getIntent() != null && getIntent().getBooleanExtra("study", false);
        final float rate = getIntent() != null ? getIntent().getFloatExtra("rate", 1.5f) : 1.5f;
        final boolean sms = getIntent() != null && getIntent().getBooleanExtra("sms", false);
        final boolean sign = getIntent() != null && getIntent().getBooleanExtra("sign", false);
        final String cn = getIntent() == null ? "" : getIntent().getStringExtra("course");
        courseName = cn;
        courseId = getIntent() == null ? "" : getIntent().getStringExtra("courseId");
        String url = getIntent() == null ? "" : getIntent().getStringExtra("url");
        String title = getIntent() == null ? "" : getIntent().getStringExtra("title");
        if (url == null || url.isEmpty()) { finish(); return; }
        fileChooser = new FileChooser(this, REQ_FILE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFFF6F7FB);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(0xFFFFFFFF);
        topBar.setPadding(dp(8), dp(10), dp(8), dp(10));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(15);
        back.setTextColor(0xFF2C5BD6);
        back.setPadding(dp(6), dp(4), dp(10), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web != null && web.canGoBack()) web.goBack();
                else finish();
            }
        });
        topBar.addView(back);

        TextView tv = new TextView(this);
        tv.setText(title == null || title.isEmpty() ? "学习通" : title);
        tv.setTextSize(15);
        tv.setSingleLine(true);
        tv.setTextColor(0xFF1A1A22);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topBar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 手机版 / 电脑版切换：门户页面是桌面 SPA，默认电脑版；切手机版后重新加载
        final TextView ua = new TextView(this);
        final boolean mobilePref = getSharedPreferences("tgu_web", MODE_PRIVATE).getBoolean("ua_mobile", false);
        ua.setText(mobilePref ? "电脑版" : "手机版");
        ua.setTextSize(13);
        ua.setTextColor(0xFF2C5BD6);
        ua.setPadding(dp(8), dp(6), dp(8), dp(6));
        ua.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !getSharedPreferences("tgu_web", MODE_PRIVATE).getBoolean("ua_mobile", false);
                getSharedPreferences("tgu_web", MODE_PRIVATE).edit().putBoolean("ua_mobile", next).apply();
                ua.setText(next ? "电脑版" : "手机版");
                if (web != null) {
                    WebKit.tune(web, next);
                    web.reload();
                }
            }
        });
        topBar.addView(ua);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);

        web = new WebView(this);
        try { web.addJavascriptInterface(new CaptchaBridge(), "TguCap"); } catch (Throwable ignored) { }
        final boolean autoRun = getIntent() != null && getIntent().getBooleanExtra("autorun", false);
        final float runRate = getIntent() == null ? 1.5f : getIntent().getFloatExtra("rate", 1.5f);
        final String runName = getIntent() == null ? "" : getIntent().getStringExtra("courseName");
        if (autoRun) {
            web.addJavascriptInterface(new RunBridge(), "TguCxBridge");
            H.postDelayed(new Runnable() {
                @Override public void run() { autoBrush(courseId, runName, runRate); }
            }, 4000);
        }
        boolean forceMobile = getIntent() != null && getIntent().getBooleanExtra("mobile", false);
        boolean mobileUa = forceMobile || getSharedPreferences("tgu_web", MODE_PRIVATE).getBoolean("ua_mobile", false);
        mobileNow = mobileUa;
        WebKit.tune(web, mobileUa);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);
        injectCookies(cm);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String u) {
                return false;
            }

            @Override
            public void onPageFinished(WebView v, String u) {
                WebKit.relaxViewport(v);
                // 9010 验证页：自动取验证码图交给 OCR
                if (u != null && (u.contains("antispider") || u.contains("verify"))) {
                    H.postDelayed(new Runnable() { @Override public void run() { autoSolveCaptcha(); } }, 1200);
                }
                // 单元测验/作业在手机 UA 下会被「手机浏览器无法记录学习信息」拦下 → 自动切电脑版重载
                if ((study || autofill) && !desktopSwitched && u != null && !u.contains("passport2.chaoxing.com")) {
                    v.evaluateJavascript(
                            "(function(){function txt(w){var s='';try{s+=(w.document.body?w.document.body.innerText:'');}catch(e){}"
                                    + "try{s+=(w.document.documentElement?w.document.documentElement.outerHTML.slice(0,8000):'');}catch(e){}"
                                    + "try{for(var i=0;i<w.frames.length;i++)s+=txt(w.frames[i]);}catch(e){}return s;}"
                                    + "var t=txt(window);"
                                    + "return /手机浏览器无法记录|请使用学习通App进行学习|题量|满分|单元测验|章节测验/.test(t)?'1':'0';})()",
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String val) {
                                    if (val != null && val.contains("1")) {
                                        desktopSwitched = true;
                                        RunLog.w("cx quiz needs desktop UA -> switch and reload");
                                        android.widget.Toast.makeText(CxWebActivity.this,
                                                "测验页需要电脑版，已自动切换", android.widget.Toast.LENGTH_SHORT).show();
                                        WebKit.tune(web, false);
                                        web.reload();
                                    }
                                }
                            });
                }
                // 学习通会话失效时页面只回一句「用户信息异常，请登录后再试」：直接带去登录
                if (u != null && !u.contains("passport2.chaoxing.com")) {
                    v.evaluateJavascript(
                            "(function(){var t=document.body?(document.body.innerText||'').slice(0,400):'';"
                                    + "return /用户信息异常|请登录后再试|未登录/.test(t)?'1':'0';})()",
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String val) {
                                    if (val != null && val.contains("1") && !reloginStarted) {
                                        reloginStarted = true;
                                        RunLog.w("cx invalid session page -> go login");
                                        android.widget.Toast.makeText(CxWebActivity.this,
                                                "学习通登录已失效，已打开登录页", android.widget.Toast.LENGTH_LONG).show();
                                        web.loadUrl("https://passport2.chaoxing.com/mlogin?fid=2648"
                                                + "&refer=https%3A%2F%2Fmooc1.chaoxing.com");
                                    }
                                }
                            });
                }
                if (study) {
                // 课程网格页：抓「任务点进度: a/b」，写进 prefs 给学习页用
                if (study && u != null && u.contains("visit/interaction")) {
                    v.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (web == null) return;
                                web.evaluateJavascript(GRID_JS, new ValueCallback<String>() {
                                    @Override
                                    public void onReceiveValue(String val) {
                                        if (val == null || val.length() < 4) return;
                                        String json = val.replace("\\\"", "\"");
                                        if (json.startsWith("\"") && json.endsWith("\"")) json = json.substring(1, json.length() - 1);
                                        if (!json.startsWith("[")) return;
                                        getSharedPreferences("tgu_prog", MODE_PRIVATE).edit()
                                                .putString("grid", json)
                                                .putLong("grid_at", System.currentTimeMillis()).apply();
                                        RunLog.i("cx grid=" + json);
                                    }
                                });
                            } catch (Throwable ignored) { }
                        }
                    }, 3500);
                }

                    v.evaluateJavascript(LOG_HOOK_JS, null);
                }
                // 登录页：自动填好账号密码，只留验证码给用户
                if (study && u != null && !u.contains("passport2.chaoxing.com")) {
                    v.evaluateJavascript(STUDY_JS, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String val) {
                            if (val != null) RunLog.i("cx study: " + val);
                                        try { if (val.contains("\"clickCourse\":1")) nativeTapCourseCard(); } catch (Throwable ignored) { }
                        }
                    });
                }
                // 刷课/答题时如果会话过期被踢到登录页：自动填好账号密码+勾协议，只留验证码
                if ((study || sign) && !autofill && u != null && u.contains("passport2.chaoxing.com")) {
                    android.widget.Toast.makeText(CxWebActivity.this,
                            "学习通会话过期，已填好账号密码，输入验证码即可", android.widget.Toast.LENGTH_LONG).show();
                    RunLog.w("cx session expired -> login, autofill injected");
                }
                if ((autofill || study || sign) && u != null && u.contains("passport2.chaoxing.com")) {
                    String js = "(function(){try{"
                            + "function fill(el,val){if(!el||el.value)return;"
                            + "var d=Object.getOwnPropertyDescriptor(el.__proto__,'value');"
                            + "if(d&&d.set){d.set.call(el,val);}else{el.value=val;}"
                            + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                            + "el.dispatchEvent(new Event('change',{bubbles:true}));}"
                            + "function find(sel){return [].slice.call(document.querySelectorAll(sel))"
                            + ".filter(function(e){return e.offsetParent;})[0];}"
                            // 短信验证码模式：只填手机号；「验证码登录」由用户自己点（自动点会触发重定向循环）
                            + "if(window.__tguSms){var ph=document.querySelector('#phone,input[type=tel],input[placeholder*=\"手机\"]');"
                            + "if(ph&&!ph.value){ph.value=" + JSONObject.quote(Cx.user(CxWebActivity.this)) + ";"
                            + "ph.dispatchEvent(new Event('input',{bubbles:true}));}}"
                            + "var u=document.querySelector('#phone,#uname,input[name=uname],input[name=phone],"
                            + "input[type=tel],input[placeholder*=\"手机\"],input[placeholder*=\"账号\"]');"
                            + "var p=document.querySelector('#pwd,#password,input[name=password],input[type=password]');"
                            + "fill(u," + JSONObject.quote(Cx.user(CxWebActivity.this)) + ");"
                            + "fill(p," + JSONObject.quote(Cx.pass(CxWebActivity.this)) + ");"
                            // 复选框：既改状态也发事件（Vue 表单靠事件同步）
                            + "var cb=document.querySelector('input[type=checkbox]');"
                            + "if(cb&&!cb.checked){cb.checked=true;"
                            + "cb.dispatchEvent(new Event('change',{bubbles:true}));"
                            + "cb.dispatchEvent(new Event('input',{bubbles:true}));}"
                            // 协议勾选是自定义控件：点「我已阅读/同意」那一行里最短的元素
                            + "var cand=[].slice.call(document.querySelectorAll('label,span,div,i,em,a'))"
                            + ".filter(function(e){var t=(e.textContent||'').replace(/\\s+/g,'');"
                            + "return e.offsetParent&&/我已阅读|同意|已阅读/.test(t)&&!/不同意/.test(t)&&t.length<=60;});"
                            + "cand.sort(function(a,b){return (a.textContent||'').length-(b.textContent||'').length;});"
                            + "if(cand[0]){cand[0].click();}"
                            // 兜底：找到「我已阅读」文字最左端，点它左边 14px 处的方框
                            + "var leaf=[].slice.call(document.querySelectorAll('*'))"
                            + ".filter(function(e){return e.offsetParent&&e.children.length===0"
                            + "&&/我已阅读/.test(e.textContent||'');})[0];"
                            + "if(leaf){var r=leaf.getBoundingClientRect();"
                            + "var sq=document.elementFromPoint(Math.max(0,r.left-14),r.top+r.height/2);"
                            + "if(sq){sq.click();}}"
                            + "var box=[].slice.call(document.querySelectorAll('[class*=agree],[class*=check],[class*=checkbox]'))"
                            + ".filter(function(e){return e.offsetParent;})[0];"
                            + "if(box){box.click();}"
                            // 没有验证码就直接点登录；有验证码则交给原生弹窗（放大图 + 输入）
                            + "var needCode=!!document.querySelector('img[src*=captcha],img[src*=verify],input[name*=verify],#vcode');"
                            + "if(!needCode&&u&&p){var btn=document.querySelector('#loginBtn,.loginBtn,button[type=submit],input[type=submit]');"
                            + "if(!btn){var bs=[].slice.call(document.querySelectorAll('button,a,div,span'));"
                            + "btn=bs.filter(function(e){return e.offsetParent&&/^(登录|登 录)$/.test((e.textContent||'').trim());})[0];}"
                            + "if(btn){setTimeout(function(){"
                            // Vue 按钮要完整鼠标序列才认
                            + "['mousedown','mouseup','click'].forEach(function(t){"
                            + "btn.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));});},600);}}"
                            + "return (u?'u':'')+(p?'p':'')+(cb?'c':'')+(cand[0]?'a':'')+(needCode?'N':'')+(btn?'L':'');"
                            + "}catch(e){return 'err:'+e;}})();";
                    v.evaluateJavascript((sms ? "window.__tguSms=true;" : "") + js, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String val) {
                            RunLog.i("cx autofill result=" + val);
                            // 页面按钮常挂着反自动化逻辑：JS 点了没反应就补一次真实触摸
                            if (val != null && val.contains("L")) {
                                v.postDelayed(new Runnable() {
                                    @Override
                                    public void run() { nativeTapLoginButton(); }
                                }, 1200);
                            }
                            if (val != null && val.contains("N")) {
                                // 页面带验证码：弹原生框，放大图、输完自动提交
                                v.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        Captcha.prompt(CxWebActivity.this, v, new Captcha.OnDone() {
                                            @Override
                                            public void done(boolean submitted) {
                                                RunLog.i("cx captcha dialog done=" + submitted);
                                            }
                                        });
                                    }
                                }, 500);
                            }
                        }
                    });
                }
                // 签到页登录完自动回到原签到地址
                if (sign && signHome != null && !signReturned && u != null && !u.contains("passport2.chaoxing.com")) {
                    signReturned = true;
                    v.postDelayed(new Runnable() {
                        @Override
                        public void run() { web.loadUrl(signHome); }
                    }, 800);
                }
                // 登录成功后（离开 passport 域）把 WebView 的 cookie 收回本地会话
                if (u != null && !u.contains("passport2.chaoxing.com")) {
                    try {
                        String ck = CookieManager.getInstance().getCookie("https://i.chaoxing.com");
                        if (ck == null) ck = CookieManager.getInstance().getCookie("https://chaoxing.com");
                        Cx.adoptCookies(CxWebActivity.this, ck);
                    } catch (Throwable ignored) { }
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb,
                                             FileChooserParams params) {
                return fileChooser.show(params, cb);
            }

            @Override
            public void onProgressChanged(WebView v, int p) {
                if (bar != null) {
                    bar.setProgress(p);
                    bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
                }
            }
        });

        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        barLp.topMargin = dp(48);
        root.addView(bar, barLp);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(wrap);

        if (study) {
        if (sign) {
            studyTicker = new Runnable() {
                @Override
                public void run() {
                    try {
                        if (web != null) web.evaluateJavascript(SIGN_JS, new ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String val) {
                                if (val != null) RunLog.i("cx sign: " + val);
                            }
                        });
                    } catch (Throwable ignored) { }
                    studyHandler.postDelayed(this, 5000);
                }
            };
            studyHandler.postDelayed(studyTicker, 2500);
        }
            studyTicker = new Runnable() {
                @Override
                public void run() {
                    try {
                        if (web != null) {
                            web.evaluateJavascript("window.__tguRate=" + rate + ";window.__tguCourse=" + org.json.JSONObject.quote(courseName) + ";window.__tguCid=" + org.json.JSONObject.quote(courseId) + ";" + STUDY_JS,
                                    new ValueCallback<String>() {
                                        @Override
                                        public void onReceiveValue(String val) {
                                            if (val != null) {
                                                RunLog.i("cx study: " + val);
                                                boolean hasCard = val.contains("clickCourse");
                                                saveProgress(val);
                                                if (val.contains("antispiderShowVerify") && !antiShown) {
                                                    antiShown = true;
                                                    RunLog.w("cx antispider verify page");
                                                    android.widget.Toast.makeText(CxWebActivity.this,
                                                            "学习通要求人机验证，请在页面上滑一下", android.widget.Toast.LENGTH_LONG).show();
                                                }
                                                if (hasCard) nativeTapCourseCard();
                                                if (val.contains("\"quiz\":1") && mobileNow) {
                                                    mobileNow = false; desktopSwitched = true;
                                                    RunLog.w("cx quiz -> desktop reload (ticker)");
                                                    WebKit.tune(web, false);
                                                    web.reload();
                                                }
                                            }
                                        }
                                    });
                        }
                    } catch (Throwable ignored) { }
                    studyHandler.postDelayed(this, 3000);
                }
            };
            studyHandler.postDelayed(studyTicker, 3000);
        }
        if (sign) signHome = url;
        web.loadUrl(url);
        RunLog.i("cx web open: " + url);
    }

    /** 把学习通 cookies 写进 CookieManager（按各子域分别写一遍） */
    private void injectCookies(CookieManager cm) {
        String jar = Cx.cookies(this);
        if (jar == null || jar.isEmpty()) return;
        String[] hosts = {
                "https://chaoxing.com", "https://www.chaoxing.com", "https://i.chaoxing.com",
                "https://passport2.chaoxing.com", "https://mooc1.chaoxing.com",
                "https://mooc1-api.chaoxing.com", "https://notice.chaoxing.com",
                "https://kb.chaoxing.com", "https://mooc.chaoxing.com",
                "https://mobilelearn.chaoxing.com", "https://ext.chaoxing.com",
        };
        for (String host : hosts) {
            for (String kv : jar.split("; ")) {
                if (kv.isEmpty()) continue;
                try { cm.setCookie(host, kv + "; path=/"); } catch (Throwable ignored) { }
            }
        }
        cm.flush();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (fileChooser != null && fileChooser.onResult(requestCode, resultCode, data)) return;
    }

    @Override
    protected void onDestroy() {
        if (studyTicker != null) studyHandler.removeCallbacks(studyTicker);
        super.onDestroy();
    }

    /** 用真实触摸事件点「登录」（绕过页面对 synthetic click 的过滤） */
    private void nativeTapLoginButton() {
        if (web == null) return;
        web.evaluateJavascript(
                "(function(){var bs=[].slice.call(document.querySelectorAll('button,a,div,span,input'));"
                        + "var b=bs.filter(function(e){return e.offsetParent&&/^(登录|登 录)$/.test((e.textContent||'').trim());})[0];"
                        + "if(!b)return '';var r=b.getBoundingClientRect();"
                        + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2});})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String val) {
                        try {
                            if (val == null) return;
                            String json = val.replace("\\\"", "\"").replace("\"", "");
                            int xi = json.indexOf("x:"), yi = json.indexOf("y:");
                            if (xi < 0 || yi < 0) { RunLog.w("cx tap login: button not found"); return; }
                            float cx = Float.parseFloat(json.substring(xi + 2, json.indexOf(',', xi)).trim());
                            float cy = Float.parseFloat(json.substring(yi + 2, json.indexOf('}', yi)).trim());
                            float d = getResources().getDisplayMetrics().density;
                            float x = cx * d, y = cy * d + web.getTop();
                            long now = android.os.SystemClock.uptimeMillis();
                            android.view.MotionEvent down = android.view.MotionEvent.obtain(
                                    now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
                            android.view.MotionEvent up = android.view.MotionEvent.obtain(
                                    now, now + 60, android.view.MotionEvent.ACTION_UP, x, y, 0);
                            web.dispatchTouchEvent(down);
                            web.postDelayed(new Runnable() {
                                @Override
                                public void run() { }
                            }, 60);
                            web.dispatchTouchEvent(up);
                            down.recycle();
                            up.recycle();
                            RunLog.i("cx tap login at " + x + "," + y);
                        } catch (Throwable t) {
                            RunLog.w("cx tap login failed: " + t);
                        }
                    }
                });
    }
    /** 用真实触摸点「课程卡片」：页面用 JS 点击无效时的兜底 */
    private void nativeTapCourseCard() {
        RunLog.i("tap card try, name=" + courseName);
        if (web == null || courseName.isEmpty()) return;
        web.evaluateJavascript(
                "(function(){var n=" + org.json.JSONObject.quote(courseName) + ";"
                        + "var els=[].slice.call(document.querySelectorAll('li,div,a,h3,span')).filter(function(e){"
                        + "return e.offsetParent&&(e.textContent||'').indexOf(n)>=0"
                        + "&&(e.textContent||'').length<(n.length+30);});"
                        + "if(!els.length)return '';var r=els[0].getBoundingClientRect();"
                        + "return JSON.stringify({x:r.left+r.width/2,y:r.top+r.height/2});})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String val) {
                        tapAt(val, "courseCard");
                    }
                });
    }

    /** 把 JSON {x,y} 转成真实触摸事件 */
    private void tapAt(String json, String tag) {
        try {
            if (json == null || json.length() < 5) { RunLog.w("tap " + tag + ": not found"); return; }
            String s2 = json.replace("\\\"", "\"").replace("\"", "");
            int xi = s2.indexOf("x:"), yi = s2.indexOf("y:");
            if (xi < 0 || yi < 0) return;
            float cx = Float.parseFloat(s2.substring(xi + 2, s2.indexOf(',', xi)).trim());
            float cy = Float.parseFloat(s2.substring(yi + 2, s2.indexOf('}', yi)).trim());
            float d = getResources().getDisplayMetrics().density;
            float x = cx * d, y = cy * d + web.getTop();
            long now = android.os.SystemClock.uptimeMillis();
            android.view.MotionEvent down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
            web.dispatchTouchEvent(down);
            android.view.MotionEvent up = android.view.MotionEvent.obtain(now, now + 80, android.view.MotionEvent.ACTION_UP, x, y, 0);
            web.dispatchTouchEvent(up);
            down.recycle(); up.recycle();
            RunLog.i("tap " + tag + " at " + x + "," + y);
        } catch (Throwable t) {
            RunLog.w("tap " + tag + " fail: " + t);
        }
    }
    /** 把每次探测结果按课程存起来，供学习页显示进度 */
    private void saveProgress(String val) {
        try {
            if (courseId == null || courseId.isEmpty() || val == null) return;
            getSharedPreferences("tgu_prog", MODE_PRIVATE).edit()
                    .putString("p_" + courseId, val)
                    .putLong("t_" + courseId, System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) { }
    }
    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
