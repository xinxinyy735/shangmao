package cn.tgu.schedule.Yxin;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 阿里云百炼（DashScope）视觉识别验证码。
 *
 * 走 OpenAI 兼容接口：
 *   POST https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions
 *   Authorization: Bearer <key>
 *   model: qwen-vl-ocr-latest（失败则退 qwen-vl-max-latest）
 *   消息里放 data:image/png;base64,...
 *
 * 返回识别出的字符（只保留字母数字），失败返回 null。
 */
final class AliyunOcr {

    private static final String ENDPOINT =
            "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions";

    /** 默认 key（可在「我的 → 设置」里覆盖，存 prefs tgu_ocr.key） */
    private static final String DEFAULT_KEY =
            "";

    private AliyunOcr() { }

    static String key(Context ctx) {
        String k = ctx.getSharedPreferences("tgu_ocr", Context.MODE_PRIVATE).getString("key", "");
        return (k == null || k.trim().isEmpty()) ? DEFAULT_KEY : k.trim();
    }

    static String recognize(Context ctx, byte[] png) {
        if (png == null || png.length < 100) return null;
        String b64 = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP);
        String[] models = new String[]{"qwen-vl-ocr", "qwen3-vl-plus"};
        for (String model : models) {
            try {
                String out = call(ctx, model, b64);
                String clean = clean(out);
                RunLog.i("ocr(ali) model=" + model + " raw=" + clip(out, 40) + " clean=" + clean);
                if (clean != null && clean.length() >= 4) return clean;
            } catch (Throwable t) {
                RunLog.w("ocr(ali) fail model=" + model + ": " + t);
            }
        }
        return null;
    }

    /** 整页截图：让模型自己找验证码 */
    static String recognizeCaptchaInPage(Context ctx, byte[] png) {
        if (png == null || png.length < 200) return null;
        String b64 = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP);
        String prompt = "这是一张网页截图。请找到页面里的图形验证码（通常在『验证码』输入框旁边，是一张含 4 个扭曲字符的小图），"
                + "只输出这 4 个字符本身，不要解释、不要标点。如果找不到验证码，输出 NONE。";
        String[] models = new String[]{"qwen3-vl-plus", "qwen-vl-ocr"};
        for (String model : models) {
            try {
                String out = callWith(ctx, model, b64, prompt);
                String clean = clean(out);
                RunLog.i("ocr(page) model=" + model + " raw=" + clip(out, 40) + " clean=" + clean);
                if (clean != null && clean.length() >= 4) return clean;
            } catch (Throwable t) {
                RunLog.w("ocr(page) fail model=" + model + ": " + t);
            }
        }
        return null;
    }
    private static String call(Context ctx, String model, String b64) throws Exception {
        return callWith(ctx, model, b64, "识别这张验证码图片里的字符，只输出字符本身，不要任何解释和标点。");
    }

    private static String callWith(Context ctx, String model, String b64, String prompt) throws Exception {
        JSONObject img = new JSONObject();
        img.put("url", "data:image/png;base64," + b64);
        JSONObject imgPart = new JSONObject();
        imgPart.put("type", "image_url");
        imgPart.put("image_url", img);
        JSONObject txtPart = new JSONObject();
        txtPart.put("type", "text");
        txtPart.put("text", prompt);
        JSONArray content = new JSONArray();
        content.put(imgPart);
        content.put(txtPart);
        JSONObject msg = new JSONObject();
        msg.put("role", "user");
        msg.put("content", content);
        JSONArray messages = new JSONArray();
        messages.put(msg);
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("max_tokens", 32);

        HttpURLConnection c = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + key(ctx));
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes("UTF-8"));
        os.close();

        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
        }
        c.disconnect();
        String text = new String(bo.toByteArray(), "UTF-8");
        if (code >= 400) throw new RuntimeException("HTTP " + code + " " + clip(text, 120));
        JSONObject j = new JSONObject(text);
        JSONArray ch = j.optJSONArray("choices");
        if (ch == null || ch.length() == 0) return null;
        JSONObject m0 = ch.optJSONObject(0);
        if (m0 == null) return null;
        JSONObject mm = m0.optJSONObject("message");
        return mm == null ? null : mm.optString("content", "");
    }

    /** 只保留字母数字，去掉模型可能带出的解释 */
    private static String clean(String s) {
        if (s == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) sb.append(c);
        }
        String r = sb.toString();
        if ("NONE".equalsIgnoreCase(r)) return null;
        if (r.length() > 8) r = r.substring(0, 8);
        return r.isEmpty() ? null : r;
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ");
        return s.length() <= n ? s : s.substring(0, n);
    }
}
