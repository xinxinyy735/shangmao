package cn.tgu.schedule.Yxin;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 学习通（超星）只读对接，协议参考 f3ngka0/youwu、gulijushi-svg/nishi（MIT）。
 *
 * 登录：POST passport2.chaoxing.com/fanyalogin
 *       uname / password 用 AES-128-CBC（key=iv="u2oh6Vu^HWe4_AES"）加密后 Base64
 * 课表：POST kb.chaoxing.com/pc/curriculum/getMyLessons   （带 cookie）
 * 通知：POST notice.chaoxing.com/pc/notice/getNoticeList  （带 cookie）
 *
 * Cookie 自己管：登录响应里的 Set-Cookie 全存下来，后续请求整串带上。
 */
final class Cx {

    private static final String PASS_KEY = "u2oh6Vu^HWe4_AES";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/118.0.0.0 Mobile Safari/537.36";
    private static final String PASSPORT = "https://passport2.chaoxing.com";
    private static final String SCHEDULE = "https://kb.chaoxing.com";
    private static final String NOTICE = "https://notice.chaoxing.com";
    private static final String PREF = "tgu_cx";

    private Cx() { }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 给 CxWebActivity 注入 WebView cookie 用 */
    static String cookies(Context c) {
        return sp(c).getString("cookies", "");
    }

    /** 手工登录（带验证码）成功后，把 WebView 里的 cookie 收进本地会话 */
    static void adoptCookies(Context ctx, String header) {
        if (header == null || header.trim().isEmpty()) return;
        java.util.LinkedHashMap<String, String> map = new java.util.LinkedHashMap<String, String>();
        for (String part : header.split(";")) {
            String kv = part.trim();
            int i = kv.indexOf('=');
            if (i <= 0) continue;
            map.put(kv.substring(0, i), kv.substring(i + 1));
        }
        if (!map.containsKey("_uid") && !map.containsKey("UID")) return;
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : map.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        sp(ctx).edit().putString("cookies", sb.toString()).apply();
        RunLog.i("cx cookies adopted from webview, keys=" + map.size());
    }
    static boolean hasSession(Context c) {
        return !sp(c).getString("cookies", "").isEmpty();
    }

    /** 已保存的学习通密码（给登录页自动填充用） */
    static String pass(Context c) {
        return sp(c).getString("pass", "");
    }
    static String user(Context c) {
        return sp(c).getString("user", "");
    }

    /** 学习通登录参数的 AES 加密（和网页端 fanyalogin 一致） */
    static String enc(String text) throws Exception {
        byte[] key = PASS_KEY.getBytes("UTF-8");
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
        return Base64.encodeToString(c.doFinal(text.getBytes("UTF-8")), Base64.NO_WRAP);
    }

    /** 登录；返回 {ok, msg} */
    static JSONObject login(Context ctx, String account, String password) throws Exception {
        // 先访问一次登录页：拿到 route / JSESSIONID，否则服务端会说「参数为空」
        final String page = PASSPORT + "/login?fid=&refer=https%3A%2F%2Fi.chaoxing.com";
        try { get(page, null, ctx); } catch (Throwable ignored) { }
        String body = post(PASSPORT + "/fanyalogin", form(
                "fid", "-1",
                "uname", enc(account),
                "password", enc(password),
                "refer", "https%3A%2F%2Fi.chaoxing.com",
                "t", "true",
                "forbidotherlogin", "0",
                "validate", "",
                "doubleFactorLogin", "0",
                "independentId", "0", "independentNameId", "0"), page, ctx, page);
        JSONObject out = new JSONObject();
        JSONObject j = new JSONObject(body);
        boolean ok = j.optBoolean("status", false);
        String msg = j.optString("msg2", ok ? "登录成功" : "账号或密码错误");
        out.put("ok", ok);
        out.put("msg", msg);
        // 失败原因分类：验证码 / 密码错 / 其它（下面 H5 按 code 决定怎么引导）
        String code = "ok";
        if (!ok) {
            if (msg.contains("验证码") || msg.contains("验证") || msg.contains("vcode")
                    || msg.contains("安全") || msg.contains("滑动")) {
                code = "captcha";
            } else if (msg.contains("密码") || msg.contains("账号") || msg.contains("用户名")) {
                code = "badpass";
            } else if (msg.contains("冻结") || msg.contains("锁定")) {
                code = "locked";
            } else {
                code = "other";
            }
        }
        out.put("code", code);
        if (ok) {
            sp(ctx).edit().putString("user", account.trim())
                    .putString("pass", password).apply();
            RunLog.i("cx login ok user=" + account.trim());
        } else {
            RunLog.w("cx login failed: " + out.optString("msg"));
        }
        return out;
    }

    /** 课表：返回课程数组（与 App 自己的课程结构对齐） */
    /** 带返回体的 GET（get() 只用来握 cookie，不返回内容） */
    private static String getText(String url, String referer, Context ctx) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        if (referer != null) c.setRequestProperty("Referer", referer);
        String cookies = sp(ctx).getString("cookies", "");
        if (!cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
        StringBuilder sb = new StringBuilder();
        java.io.InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in != null) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            sb.append(new String(bo.toByteArray(), "UTF-8"));
        }
        c.disconnect();
        return sb.toString();
    }

    /** 我的课程列表（学习通）：name / courseId / clazzid / teacher */
    static org.json.JSONArray courses(Context ctx) throws Exception {
        String body = getText("https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&rss=1",
                "https://mooc1.chaoxing.com/", ctx);
        org.json.JSONArray out = new org.json.JSONArray();
        org.json.JSONObject j = new org.json.JSONObject(body);
        org.json.JSONArray chs = j.optJSONArray("channelList");
        if (chs == null) return out;
        for (int i = 0; i < chs.length(); i++) {
            org.json.JSONObject ch = chs.optJSONObject(i);
            if (ch == null) continue;
            org.json.JSONObject content = ch.optJSONObject("content");
            org.json.JSONObject course = content == null ? null : content.optJSONObject("course");
            org.json.JSONArray data = course == null ? null : course.optJSONArray("data");
            if (data == null) continue;
            for (int k = 0; k < data.length(); k++) {
                org.json.JSONObject d = data.optJSONObject(k);
                if (d == null) continue;
                String name = d.optString("name", "");
                String cid = d.optString("id", "");
                if (name.isEmpty() || cid.isEmpty()) continue;
                String clazzid = "";
                String sq = d.optString("courseSquareUrl", "");
                int ci = sq.indexOf("classId=");
                if (ci >= 0) {
                    int end = sq.indexOf('&', ci);
                    clazzid = end > 0 ? sq.substring(ci + 8, end) : sq.substring(ci + 8);
                }
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("name", name);
                o.put("courseId", cid);
                o.put("clazzid", clazzid);
                o.put("teacher", d.optString("teacherfactor", ""));
                out.put(o);
            }
        }
        RunLog.i("cx courses=" + out.length());
        return out;
    }
    static JSONObject schedule(Context ctx, Integer week) throws Exception {
        String body = post(SCHEDULE + "/pc/curriculum/getMyLessons",
                week == null ? "" : form("week", String.valueOf(week)),
                SCHEDULE + "/pc/curriculum/index", ctx, SCHEDULE + "/pc/curriculum/getMyLessons");
        JSONObject j = new JSONObject(body);
        JSONObject out = new JSONObject();
        if (j.optInt("result", -1) != 1) {
            out.put("ok", false);
            out.put("msg", j.optString("msg", "课表接口返回失败"));
            return out;
        }
        JSONObject data = j.optJSONObject("data");
        if (data == null) data = new JSONObject();
        JSONObject cur = data.optJSONObject("curriculum");
        if (cur == null) cur = new JSONObject();
        JSONArray arr = data.optJSONArray("lessonArray");
        JSONArray courses = new JSONArray();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject it = arr.optJSONObject(i);
                if (it == null) continue;
                String name = clean(it.optString("name", it.optString("courseName", "")));
                if (name.isEmpty()) continue;
                int day = it.optInt("dayOfWeek", 1);
                if (day < 1 || day > 7) day = 1;
                int begin = it.optInt("beginNumber", 1);
                if (begin < 1) begin = 1;
                int len = it.optInt("length", 1);
                if (len < 1) len = 1;
                JSONObject c = new JSONObject();
                c.put("id", "cx" + clean(it.optString("lessonId", it.optString("id", String.valueOf(i)))));
                c.put("name", name);
                c.put("teacher", clean(it.optString("teacherName", "")));
                c.put("room", clean(it.optString("location", "")));
                c.put("day", day);
                c.put("start", begin);
                c.put("span", len);
                c.put("weeks", weeks(it.optString("weeks", ""), week));
                c.put("source", "cx");
                courses.put(c);
            }
        }
        out.put("ok", true);
        out.put("courses", courses);
        out.put("schoolYear", clean(cur.optString("schoolYear", "")));
        out.put("semester", clean(cur.optString("semester", "")));
        out.put("userName", clean(cur.optString("userName", "")));
        out.put("className", clean(cur.optString("className", cur.optString("class_name", ""))));
        out.put("currentWeek", cur.optInt("realCurrentWeek", cur.optInt("currentWeek", 0)));
        out.put("maxWeek", cur.optInt("maxWeek", 20));
        out.put("periods", periodTimes(cur.optJSONArray("lessonTimeConfigArray")));
        RunLog.i("cx schedule ok courses=" + courses.length());
        return out;
    }

    /** 通知/作业列表：返回 [{id,title,content,time,unread}] */
    static JSONObject notices(Context ctx, int maxPages) throws Exception {
        JSONArray all = new JSONArray();
        String lastId = "";
        for (int page = 0; page < Math.max(1, maxPages); page++) {
            String body = post(NOTICE + "/pc/notice/getNoticeList", form(
                    "type", "0", "notice_type", "0", "lastValue", lastId, "sort", "0",
                    "folderUUID", "", "kw", "", "startTime", "", "endTime", "", "gKw", "",
                    "gName", "", "year", "", "tag", "", "fidsCode", "",
                    "filterSenderPuids", "", "filterTags", ""),
                    NOTICE + "/pc/notice/myNotice", ctx, NOTICE + "/pc/notice/getNoticeList");
            if (body.trim().startsWith("<")) throw new Exception("学习通登录已失效");
            JSONObject j = new JSONObject(body);
            if (!j.optBoolean("status", false)) {
                String m = j.optString("msg", "");
                if (m.contains("登录") || m.contains("失效")) throw new Exception("学习通登录已失效");
                throw new Exception(m.isEmpty() ? "通知接口返回失败" : m);
            }
            JSONObject n = j.optJSONObject("notices");
            if (n == null) break;
            JSONArray list = n.optJSONArray("list");
            if (list == null || list.length() == 0) break;
            for (int i = 0; i < list.length() && all.length() < 20; i++) {
                JSONObject it = list.optJSONObject(i);
                if (it == null) continue;
                JSONObject o = new JSONObject();
                o.put("id", it.optString("idCode", it.optString("id", String.valueOf(all.length()))));
                String title = strip(it.optString("title", ""));
                o.put("title", clip(title, 140));
                String noticeBody = strip(it.optString("content", ""));
                o.put("content", clip(noticeBody, 240));
                o.put("sender", strip(it.optString("createrName", "")));
                o.put("time", it.optString("completeTime", ""));
                Object read = it.opt("isread");
                boolean unread = read == null || JSONObject.NULL.equals(read)
                        || "0".equals(String.valueOf(read)) || "false".equals(String.valueOf(read));
                o.put("unread", unread);
                // 作业/考试链接：attachment[0].att_web.url
                String attUrl = "", attKind = "", attTitle = "";
                try {
                    JSONArray att = new JSONArray(it.optString("attachment", "[]"));
                    if (att.length() > 0) {
                        JSONObject web = att.optJSONObject(0) == null ? null
                                : att.optJSONObject(0).optJSONObject("att_web");
                        if (web == null && att.optJSONObject(0) != null) {
                            web = att.optJSONObject(0).optJSONObject("att_clouddisk");
                        }
                        if (web != null) {
                            attUrl = web.optString("url", web.optString("downPath", ""));
                            attKind = web.optString("examOrWork", "");
                            attTitle = web.optString("title", "");
                        }
                    }
                } catch (Throwable ignored) { }
                o.put("url", attUrl);
                o.put("kind", attKind);
                if (!attTitle.isEmpty()) o.put("attTitle", attTitle);
                all.put(o);
            }
            String next = n.optString("lastGetId", "");
            if (n.optBoolean("lastPage", false) || next.isEmpty() || next.equals(lastId)) break;
            lastId = next;
        }
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("list", all);
        RunLog.i("cx notices ok n=" + all.length());
        return out;
    }

    /* ---------------- 底层 ---------------- */

    /** 简单的 GET：只为拿 cookie（登录页的 route / JSESSIONID） */
    private static void get(String url, String referer, Context ctx) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8");
        if (referer != null) c.setRequestProperty("Referer", referer);
        String cookies = sp(ctx).getString("cookies", "");
        if (!cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
        int code = c.getResponseCode();
        saveCookies(ctx, c);
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in != null) {
            byte[] buf = new byte[8192];
            while (in.read(buf) > 0) { /* 只读不存 */ }
            in.close();
        }
        c.disconnect();
    }
    private static String post(String url, String body, String referer, Context ctx, String tag)
            throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        c.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        if (referer != null) c.setRequestProperty("Referer", referer);
        String cookies = sp(ctx).getString("cookies", "");
        if (!cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);

        OutputStream os = c.getOutputStream();
        os.write(body == null ? new byte[0] : body.getBytes("UTF-8"));
        os.close();

        int code = c.getResponseCode();
        saveCookies(ctx, c);
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
        }
        c.disconnect();
        if (code == 302 || code == 301) throw new Exception("学习通登录已失效");
        return sb.toString();
    }

    private static void saveCookies(Context ctx, HttpURLConnection c) {
        try {
            StringBuilder sb = new StringBuilder(sp(ctx).getString("cookies", ""));
            Map<String, List<String>> headers = c.getHeaderFields();
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie")) continue;
                for (String raw : e.getValue()) {
                    if (raw == null) continue;
                    String kv = raw.split(";")[0].trim();
                    if (kv.isEmpty()) continue;
                    String key = kv.contains("=") ? kv.substring(0, kv.indexOf('=')) : kv;
                    List<String> parts = new ArrayList<String>();
                    for (String p : sb.toString().split("; ")) {
                        if (!p.isEmpty() && !p.startsWith(key + "=")) parts.add(p);
                    }
                    parts.add(kv);
                    sb.setLength(0);
                    sb.append(join(parts, "; "));
                }
            }
            sp(ctx).edit().putString("cookies", sb.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private static String form(String... kv) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(kv[i], "UTF-8")).append('=')
                    .append(URLEncoder.encode(kv[i + 1], "UTF-8"));
        }
        return sb.toString();
    }

    /** 截断并清掉控制字符 / 孤立代理项，避免 JSON 传到 JS 后 parse 失败 */
    private static String clip(String s, int max) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 0x20 && cp != '\n' && cp != '\t') continue;
            if (Character.getType(cp) == Character.SURROGATE) continue;
            if (cp == 0xFEFF) continue;
            sb.appendCodePoint(cp);
            if (sb.length() >= max) break;
        }
        return sb.toString();
    }
    private static String clean(String s) {
        return s == null ? "" : s.replace('\u00a0', ' ').trim();
    }

    private static String strip(String s) {
        return clean(s.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replaceAll("\\s+", " "));
    }

    /** "1-3,5,8-9" / "1,2,3" → int 数组 */
    private static JSONArray weeks(String raw, Integer fallback) {
        JSONArray out = new JSONArray();
        java.util.TreeSet<Integer> set = new java.util.TreeSet<Integer>();
        if (raw != null) {
            for (String part : raw.split("[,，;；]")) {
                String s = part.trim();
                if (s.isEmpty()) continue;
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("^(\\d+)\\s*-\\s*(\\d+)$").matcher(s);
                if (m.find()) {
                    int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
                    if (a <= b) for (int i = a; i <= b; i++) set.add(i);
                } else {
                    java.util.regex.Matcher d = java.util.regex.Pattern.compile("\\d+").matcher(s);
                    while (d.find()) set.add(Integer.parseInt(d.group()));
                }
            }
        }
        if (set.isEmpty() && fallback != null) set.add(fallback);
        for (Integer v : set) if (v > 0) out.put(v);
        return out;
    }

    /** ["08:00-08:40", ...] → [{start:"08:00", end:"08:40"}] */
    private static JSONArray periodTimes(JSONArray raw) {
        JSONArray out = new JSONArray();
        if (raw == null) return out;
        java.util.regex.Pattern p = java.util.regex.Pattern
                .compile("(\\d{1,2}:\\d{2})\\s*[-–—]\\s*(\\d{1,2}:\\d{2})");
        for (int i = 0; i < raw.length(); i++) {
            String s = raw.optString(i, "");
            java.util.regex.Matcher m = p.matcher(s);
            if (!m.find()) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("period", i + 1);
                o.put("start", m.group(1));
                o.put("end", m.group(2));
                out.put(o);
            } catch (Exception ignored) { }
        }
        return out;
    }
}
