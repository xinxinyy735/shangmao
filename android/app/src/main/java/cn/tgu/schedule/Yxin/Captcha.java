package cn.tgu.schedule.Yxin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.InputType;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 验证码弹窗：把页面上的验证码图放大给用户看，输完自动填回并点提交。
 *
 * 学习通 / 学校门户的登录页都用它，免得用户在小框里挤着看那 4 个字母。
 */
final class Captcha {

    private Captcha() { }

    interface OnDone {
        void done(boolean submitted);
    }

    static void prompt(final Activity act, final WebView web, final OnDone cb) {
        if (act == null || web == null || act.isFinishing()) return;
        try {
            web.evaluateJavascript(
                    "(function(){var i=document.querySelector('img[src*=captcha],img[src*=verify],"
                            + "img[src*=vcode],img[src*=random],#captchaImg,.captcha img,.verifyImg');"
                            + "return i?(i.src||''):'';})()",
                    new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            String src = v == null ? "" : v.replace("\"", "").trim();
                            if (src.isEmpty()) {
                                if (cb != null) cb.done(false);
                                return;
                            }
                            load(act, web, src, cb);
                        }
                    });
        } catch (Throwable t) {
            if (cb != null) cb.done(false);
        }
    }

    private static void load(final Activity act, final WebView web, final String src, final OnDone cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                try {
                    java.net.HttpURLConnection c =
                            (java.net.HttpURLConnection) new java.net.URL(src).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("User-Agent", WebKit.UA_MOBILE);
                    String ck = CookieManager.getInstance().getCookie(src);
                    if (ck != null) c.setRequestProperty("Cookie", ck);
                    bmp = BitmapFactory.decodeStream(c.getInputStream());
                } catch (Throwable ignored) { }
                final Bitmap img = bmp;
                act.runOnUiThread(new Runnable() {
                    @Override
                    public void run() { show(act, web, src, img, cb); }
                });
            }
        }).start();
    }

    private static void show(final Activity act, final WebView web, final String src,
                             Bitmap img, final OnDone cb) {
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) (20 * d), (int) (16 * d), (int) (20 * d), (int) (8 * d));

        TextView tip = new TextView(act);
        tip.setText("输入图里的验证码，看不清可以点「换一张」");
        tip.setTextSize(13);
        box.addView(tip);

        ImageView iv = new ImageView(act);
        if (img != null) iv.setImageBitmap(img);
        iv.setAdjustViewBounds(true);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (110 * d));
        ilp.topMargin = (int) (10 * d);
        box.addView(iv, ilp);

        final EditText et = new EditText(act);
        et.setHint("验证码");
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setTextSize(20);
        box.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(act)
                .setTitle("需要验证码")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int w) {
                        String code = et.getText() == null ? "" : et.getText().toString().trim();
                        boolean ok = fill(web, code);
                        RunLog.i("captcha submitted len=" + code.length() + " ok=" + ok);
                        if (cb != null) cb.done(ok);
                    }
                })
                .setNeutralButton("换一张", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int w) {
                        try {
                            web.evaluateJavascript("(function(){var i=document.querySelector("
                                    + "'img[src*=captcha],img[src*=verify],#captchaImg,.captcha img');"
                                    + "if(i){i.src=i.src.split('?')[0]+'?t='+Date.now();}})();", null);
                        } catch (Throwable ignored) { }
                        web.postDelayed(new Runnable() {
                            @Override
                            public void run() { prompt(act, web, cb); }
                        }, 700);
                    }
                })
                .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int w) {
                        if (cb != null) cb.done(false);
                    }
                })
                .show();
    }

    /** 把验证码写回输入框并点提交 */
    static boolean fill(WebView web, String code) {
        if (code == null || code.isEmpty()) return false;
        try {
            String safe = code.replace("'", "").replace("\\", "");
            String js = "(function(){try{var i=document.querySelector('input[name*=verify],"
                    + "input[name*=captcha],#vcode,#verify,#captcha');if(!i)return 0;"
                    + "var d=Object.getOwnPropertyDescriptor(i.__proto__,'value');"
                    + "if(d&&d.set){d.set.call(i,'" + safe + "');}else{i.value='" + safe + "';}"
                    + "i.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "i.dispatchEvent(new Event('change',{bubbles:true}));"
                    + "var b=document.querySelector('#loginBtn,.loginBtn,button[type=submit],input[type=submit]');"
                    + "if(!b){var bs=[].slice.call(document.querySelectorAll('button,a,div,span'));"
                    + "b=bs.filter(function(e){return e.offsetParent&&/^(登录|登 录|确定|提交)$/.test((e.textContent||'').trim());})[0];}"
                    + "if(b){setTimeout(function(){b.click();},500);return 1;}return 2;"
                    + "}catch(e){return -1;}})();";
            web.evaluateJavascript(js, null);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
