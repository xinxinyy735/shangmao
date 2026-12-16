package cn.tgu.schedule.Yxin;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * 学习通纯接口刷课（参考 cxscript / 九七助手）：
 *   章节列表 → mArg（含 attachments + defaults）→ 视频心跳 / 文档任务 → 回写进度
 * 全程不打开网页，状态通过 stateJson() 给 H5 画实时进度。
 */
final class CxStudy {

    private CxStudy() { }

    static final class Chapter {
        final String id;
        final boolean done;
        Chapter(String id, boolean done) { this.id = id; this.done = done; }
    }

    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/118.0.0.0 Safari/537.36";

    private static final String HOST = "https://mooc1.chaoxing.com";

    static volatile String lastResp = "";

    // ---------- 实时状态（H5 每秒读一次） ----------
    private static volatile boolean running;
    private static volatile String runCourse = "";
    private static volatile String runItem = "";
    private static volatile String runKind = "";
    private static volatile int runDone;
    private static volatile int runTotal;

    static void setRun(boolean on, String course, String item, String kind, int done, int total) {
        running = on;
        if (course != null) runCourse = course;
        if (item != null) runItem = item;
        if (kind != null) runKind = kind;
        runDone = done;
        runTotal = total;
    }

    static String stateJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("running", running);
            o.put("course", runCourse);
            o.put("item", runItem);
            o.put("kind", runKind);
            o.put("done", runDone);
            o.put("total", runTotal);
        } catch (Throwable ignored) { }
        return o.toString();
    }

    // ---------- HTTP ----------
    /** 优先用 WebView 的 cookie（登录后最新），没有再退回 tgu_cx 里存的那份 */
    private static String cookies(Context ctx, String url) {
        try {
            String live = android.webkit.CookieManager.getInstance().getCookie(url);
            if (live != null && !live.isEmpty()) return live;
        } catch (Throwable ignored) { }
        return ctx.getSharedPreferences("tgu_cx", Context.MODE_PRIVATE).getString("cookies", "");
    }

    private static String get(String url, String referer, Context ctx) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "text/html,application/json,*/*");
        c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
        if (referer != null) c.setRequestProperty("Referer", referer);
        String ck = cookies(ctx, url);
        if (!ck.isEmpty()) c.setRequestProperty("Cookie", ck);
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        c.disconnect();
        return new String(bo.toByteArray(), "UTF-8");
    }

    /** 打日志用：判断返回的是 JSON 成功、风控页还是登录页 */
    static String describe(String body) {
        if (body == null || body.isEmpty()) return "empty";
        String b = body.replace(" ", "");
        if (b.contains("\"success\":true") || b.contains("\"status\":true") || b.contains("\"isPassed\":true")) return "ok";
        if (body.contains("antispider") || body.contains("9010") || body.contains("验证码")) return "antispider";
        if (body.contains("passport") || body.contains("请先登录") || body.contains("login")) return "login";
        if (b.startsWith("<!doctype") || b.startsWith("<html")) return "html";
        return body.length() > 40 ? body.substring(0, 40) : body;
    }

    static String clip(String s, int n) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ");
        return t.length() <= n ? t : t.substring(0, n);
    }

    static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    static boolean isAntispider(String body) {
        return body != null && (body.contains("antispider") || body.contains("validate") || body.contains("9010"));
    }

    // ---------- 章节 ----------
    static List<Chapter> chapters(Context ctx, String courseId, String clazzid) throws Exception {
        String ref = HOST + "/mycourse/studentstudy?courseId=" + courseId
                + "&clazzid=" + clazzid + "&enc=" + md5(courseId + clazzid).substring(0, 12)
                + "&mooc2=1&openc=" + md5(clazzid).substring(0, 6);
        String html = get(HOST + "/mycourse/studentstudycourselist?courseId=" + courseId
                + "&clazzid=" + clazzid + "&mooc2=1", ref, ctx);
        if (isAntispider(html)) {
            // 被打成爬虫时先用真实页面预热一次，拿新 cookie 再重试
            try { get(ref, HOST + "/", ctx); } catch (Throwable ignored) { }
            try { Thread.sleep(1200); } catch (Throwable ignored) { }
            html = get(HOST + "/mycourse/studentstudycourselist?courseId=" + courseId
                    + "&clazzid=" + clazzid + "&mooc2=1", ref, ctx);
        }
        List<Chapter> out = new ArrayList<Chapter>();
        int i = 0;
        while (true) {
            int p = html.indexOf("\"cur", i);
            if (p < 0) break;
            int start = p + 4;
            int end = start;
            while (end < html.length() && Character.isDigit(html.charAt(end))) end++;
            if (end == start) { i = p + 4; continue; }
            String id = html.substring(start, end);
            int seg = Math.min(html.length(), end + 2600);
            String chunk = html.substring(end, seg);
            boolean done = chunk.contains("icon_Completed");
            out.add(new Chapter(id, done));
            i = end;
        }
        if (out.isEmpty()) RunLog.w("cxstudy chapters empty: " + describe(html) + " | " + clip(html, 200));
        RunLog.i("cxstudy chapters=" + out.size() + " done=" + countDone(out));
        return out;
    }

    private static int countDone(List<Chapter> l) {
        int n = 0;
        for (Chapter c : l) if (c.done) n++;
        return n;
    }

    // ---------- mArg ----------
    /** 章节页里的 mArg：attachments（任务点）+ defaults（cpi/fid/userid/reportUrl） */
    static JSONObject mArg(Context ctx, String courseId, String clazzid, String chapterId) throws Exception {
        String ref = HOST + "/mycourse/studentstudy?courseId=" + courseId
                + "&clazzid=" + clazzid + "&chapterId=" + chapterId + "&mooc2=1";
        String html = get(HOST + "/knowledge/cards?clazzid=" + clazzid + "&courseid=" + courseId
                + "&knowledgeid=" + chapterId + "&num=0&ut=s&cpi=&v=20160407-1", ref, ctx);
        if (html == null || html.isEmpty()) return null;
        int p = html.indexOf("mArg");
        if (p < 0) {
            RunLog.w("cxstudy mArg missing: " + describe(html));
            return null;
        }
        int b = html.indexOf('{', p);
        if (b < 0) return null;
        int depth = 0, e = -1;
        boolean inStr = false, esc = false;
        for (int i = b; i < html.length(); i++) {
            char ch = html.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (ch == '\\') esc = true;
                else if (ch == '"') inStr = false;
                continue;
            }
            if (ch == '"') { inStr = true; continue; }
            if (ch == '{') depth++;
            else if (ch == '}') {
                depth--;
                if (depth == 0) { e = i; break; }
            }
        }
        if (e < 0) return null;
        try {
            return new JSONObject(html.substring(b, e + 1));
        } catch (Throwable t) {
            RunLog.w("cxstudy mArg parse fail: " + t);
            return null;
        }
    }

    private static List<JSONObject> videoAttachments(JSONObject marg) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        JSONArray arr = marg.optJSONArray("attachments");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.optJSONObject(i);
            if (a == null) continue;
            JSONObject p = a.optJSONObject("property");
            String module = p == null ? "" : p.optString("module", "");
            String name = p == null ? "" : p.optString("name", "");
            String kind = (module + "|" + name).toLowerCase();
            if (kind.contains("video") || kind.contains(".mp4") || kind.contains("audio")
                    || kind.contains("voice")) {
                out.add(a);
            }
        }
        return out;
    }

    // ---------- 视频心跳 ----------
    static String reportVideo(Context ctx, String courseId, String clazzid, JSONObject marg,
                              JSONObject att, float rate) throws Exception {
        JSONObject d = marg.optJSONObject("defaults");
        if (d == null) return "";
        String reportUrl = d.optString("reportUrl", "");
        String uid = d.optString("userid", "");
        if (reportUrl.isEmpty() || uid.isEmpty()) return "";
        JSONObject p = att.optJSONObject("property");
        String objectid = p == null ? "" : p.optString("objectid", att.optString("objectId", ""));
        String jobid = att.optString("jobid", p == null ? "" : p.optString("jobid", ""));
        int duration = p == null ? 0 : p.optInt("duration", att.optInt("attDuration", 0));
        if (duration <= 0) duration = att.optInt("attDuration", 0);
        if (duration <= 0) return "";
        String otherInfo = att.optString("otherInfo", "nodeId_" + marg.optString("knowledgeid", "")
                + "-cpi_" + d.optString("cpi", "")) + "&courseId=" + courseId;
        String dtoken = att.optString("dtoken", "");
        String rt = att.optString("rt", "0.9");
        String faceEnc = att.optString("videoFaceCaptureEnc", "");
        String attDurEnc = att.optString("attDurationEnc", "");

        // 参考脚本：dtype 必须是大写 Video；先用 /ananas/status 拿真实的 objectid/duration/dtoken
        String fid = d.optString("fid", "666");
        String module0 = p == null ? "" : p.optString("module", "");
        String dtype = (module0.contains("audio") || module0.contains("voice")) ? "Audio" : "Video";
        String referer = HOST + "/ananas/modules/video/index.html?v=2025-0725-1842";
        try {
            String st = get(HOST + "/ananas/status/" + objectid + "?k=" + fid
                    + "&flag=normal&_dc=" + System.currentTimeMillis(), referer, ctx);
            if (st != null && st.trim().startsWith("{")) {
                JSONObject so = new JSONObject(st);
                if ("success".equals(so.optString("status"))) {
                    String oid2 = so.optString("objectid", "");
                    if (!oid2.isEmpty()) objectid = oid2;
                    int dur2 = so.optInt("duration", 0);
                    if (dur2 > 0) duration = dur2;
                    String dt2 = so.optString("dtoken", "");
                    if (!dt2.isEmpty()) dtoken = dt2;
                    RunLog.i("cxstudy status ok objectid=" + objectid + " duration=" + duration);
                } else {
                    RunLog.w("cxstudy status notready " + so.optString("status"));
                }
            }
        } catch (Throwable t) {
            RunLog.w("cxstudy status fail " + t);
        }

        int step = Math.max(30, Math.round(60 * (rate <= 0 ? 1.5f : rate)));
        String last = "";
        for (int playTime = 0; ; playTime += step) {
            boolean finish = playTime >= duration;
            if (finish) playTime = duration;
            String isdrag = finish ? "4" : "3";
            String encSrc = "[" + clazzid + "][" + uid + "][" + jobid + "][" + objectid + "]["
                    + (playTime * 1000L) + "][d_yHJ!$pdA~5][" + (duration * 1000L) + "][0_" + duration + "]";
            String enc = md5(encSrc);
            StringBuilder u = new StringBuilder(reportUrl);
            String tail = (dtoken == null || dtoken.isEmpty()) ? objectid : dtoken;
            u.append('/').append(tail).append('?')
                    .append("clazzId=").append(clazzid)
                    .append("&playingTime=").append(playTime)
                    .append("&duration=").append(duration)
                    .append("&clipTime=0_").append(duration)
                    .append("&objectId=").append(URLEncoder.encode(objectid, "UTF-8"))
                    .append("&otherInfo=").append(URLEncoder.encode(otherInfo, "UTF-8"))
                    .append("&jobid=").append(URLEncoder.encode(jobid, "UTF-8"))
                    .append("&userid=").append(uid)
                    .append("&isdrag=").append(isdrag)
                    .append("&view=pc")
                    .append("&enc=").append(enc)
                    .append("&rt=").append(rt)
                    .append("&videoFaceCaptureEnc=").append(URLEncoder.encode(faceEnc, "UTF-8"))
                    .append("&dtype=").append(dtype)
                    .append("&_t=").append(System.currentTimeMillis())
                    .append("&attDuration=").append(duration)
                    .append("&attDurationEnc=").append(URLEncoder.encode(attDurEnc, "UTF-8"));
            last = get(u.toString(), referer, ctx);
            RunLog.i("cxstudy report t=" + playTime + "/" + duration + " isdrag=" + isdrag
                    + " kind=" + describe(last) + " resp=" + clip(last, 160));
            if (finish) break;
            try { Thread.sleep(2600); } catch (Throwable ignored) { }
        }
        return last;
    }

    /** 文档任务：一次 GET /ananas/job/document 就记完成（cxscript 同款） */
    private static String documentJob(Context ctx, String courseId, String clazzid,
                                      String chapterId, JSONObject att) throws Exception {
        JSONObject p = att.optJSONObject("property");
        String jobid = att.optString("jobid", p == null ? "" : p.optString("jobid", ""));
        String jtoken = att.optString("jtoken", p == null ? "" : p.optString("jtoken", ""));
        if (jobid == null || jobid.isEmpty()) return null;
        String url = HOST + "/ananas/job/document?jobid=" + URLEncoder.encode(jobid, "UTF-8")
                + "&knowledgeid=" + chapterId
                + "&courseid=" + courseId
                + "&clazzid=" + clazzid
                + "&jtoken=" + URLEncoder.encode(jtoken == null ? "" : jtoken, "UTF-8");
        return get(url, HOST + "/mycourse/studentstudy?chapterId=" + chapterId, ctx);
    }

    private static boolean isPassed(String resp) {
        if (resp == null) return false;
        String b = resp.replace(" ", "");
        return b.contains("\"isPassed\":true") || b.contains("\"success\":true") || "true".equals(b.trim());
    }

    private static boolean isStatusOk(String resp) {
        if (resp == null) return false;
        String b = resp.replace(" ", "");
        return b.contains("\"status\":true") || b.contains("\"success\":true") || "true".equals(b.trim());
    }

    /** 只探测任务点数量，不刷：给「探测任务点」按钮用 */
    static JSONObject probe(Context ctx, String courseId, String clazzid) {
        JSONObject out = new JSONObject();
        int total = 0, passed = 0, chapters = 0;
        try {
            List<Chapter> chs = chapters(ctx, courseId, clazzid);
            chapters = chs.size();
            for (Chapter ch : chs) {
                JSONObject marg = null;
                try { marg = mArg(ctx, courseId, clazzid, ch.id); } catch (Throwable ignored) { }
                if (marg == null) continue;
                JSONArray all = marg.optJSONArray("attachments");
                if (all == null) continue;
                for (int i = 0; i < all.length(); i++) {
                    JSONObject a = all.optJSONObject(i);
                    if (a == null) continue;
                    total++;
                    if (a.optBoolean("isPassed", false)) passed++;
                }
                try { Thread.sleep(250); } catch (Throwable ignored) { }
            }
            out.put("taskDot", total);
            out.put("unfinished", Math.max(0, total - passed));
            out.put("chapters", chapters);
            out.put("chap", total == 0 ? "无任务点" : (total - passed == 0 ? "已完成" : ("剩 " + (total - passed) + " 个任务点")));
            ctx.getSharedPreferences("tgu_prog", Context.MODE_PRIVATE).edit()
                    .putString("p_" + courseId, out.toString())
                    .putLong("t_" + courseId, System.currentTimeMillis())
                    .apply();
        } catch (Throwable t) {
            try { out.put("err", String.valueOf(t)); } catch (Throwable ignored) { }
        }
        return out;
    }
    // ---------- 刷一门课 ----------
    static JSONObject runCourse(Context ctx, String courseId, String clazzid, float rate) throws Exception {

        setRun(true, courseId, "读取章节…", "init", 0, 0);
        List<Chapter> chs = chapters(ctx, courseId, clazzid);
        // 先全量扫一遍任务点：如果这门课已经刷完，直接标「已完成」返回，不再重复刷
        try {
            int preTotal = 0, prePassed = 0;
            for (Chapter c0 : chs) {
                JSONObject m0 = null;
                try { m0 = mArg(ctx, courseId, clazzid, c0.id); } catch (Throwable ignored) { }
                if (m0 == null) continue;
                JSONArray a0 = m0.optJSONArray("attachments");
                if (a0 == null) continue;
                for (int j = 0; j < a0.length(); j++) {
                    JSONObject it = a0.optJSONObject(j);
                    if (it == null) continue;
                    preTotal++;
                    if (it.optBoolean("isPassed", false)) prePassed++;
                    else {
                        JSONObject st = it.optJSONObject("property");
                        if (st != null && "1".equals(st.optString("state", ""))) prePassed++;
                    }
                }
                try { Thread.sleep(220); } catch (Throwable ignored) { }
            }
            if (preTotal > 0 && prePassed >= preTotal) {
            // 扫描拿不到任务点（风控/解析失败）时，别把之前已完成的记录冲掉
            if (preTotal == 0) {
                try {
                    String old = ctx.getSharedPreferences("tgu_prog", Context.MODE_PRIVATE)
                            .getString("p_" + courseId, "");
                    if (!old.isEmpty()) {
                        JSONObject po = new JSONObject(old);
                        if (po.optInt("taskDot", 0) > 0 && po.optInt("unfinished", 0) == 0) {
                            setRun(false, courseId, "已完成（本次没拿到任务点）", "done", 0, 0);
                            RunLog.i("cxstudy keep done " + courseId);
                            JSONObject d2 = new JSONObject(po.toString());
                            d2.put("skipped", true);
                            d2.put("chapters", chs.size());
                            return d2;
                        }
                    }
                } catch (Throwable ignored) { }
            }
                JSONObject done = new JSONObject();
                done.put("chapters", chs.size());
                done.put("taskDot", preTotal);
                done.put("passed", prePassed);
                done.put("unfinished", 0);
                done.put("skipped", true);
                done.put("videos", 0); done.put("docs", 0);
                done.put("okVideo", 0); done.put("okDoc", 0); done.put("failed", 0);
                JSONObject prog = new JSONObject();
                prog.put("taskDot", preTotal);
                prog.put("unfinished", 0);
                prog.put("chapters", chs.size());
                prog.put("chap", "已完成");
                ctx.getSharedPreferences("tgu_prog", Context.MODE_PRIVATE).edit()
                        .putString("p_" + courseId, prog.toString())
                        .putLong("t_" + courseId, System.currentTimeMillis())
                        .apply();
                setRun(false, courseId, "已完成，跳过", "done", prePassed, preTotal);
                RunLog.i("cxstudy skip done " + courseId + " " + prePassed + "/" + preTotal);
                return done;
            }
        } catch (Throwable ignored) { }
        int videos = 0, docs = 0, okVideo = 0, okDoc = 0, failed = 0;
        int totalAtt = 0, passedAtt = 0;

        for (Chapter ch : chs) {
            JSONObject marg = null;
            try { marg = mArg(ctx, courseId, clazzid, ch.id); } catch (Throwable t) { }
            if (marg == null) { try { Thread.sleep(900); } catch (Throwable ignored) { } continue; }

            JSONArray all = marg.optJSONArray("attachments");
            if (all == null) continue;

            for (int i = 0; i < all.length(); i++) {
                JSONObject a = all.optJSONObject(i);
                if (a == null) continue;
                totalAtt++;
                setRun(true, courseId, "任务点 " + passedAtt + "/" + totalAtt, "count", passedAtt, totalAtt);
                if (a.optBoolean("isPassed", false)) { passedAtt++; continue; }

                JSONObject p = a.optJSONObject("property");
                String module = p == null ? "" : p.optString("module", "");
                String name = p == null ? "" : p.optString("name", p.optString("title", ""));
                String kind = (module + "|" + name).toLowerCase();

                if (kind.contains("video") || kind.contains(".mp4") || kind.contains("audio")
                        || kind.contains("voice")) {
                    videos++;
                    setRun(true, courseId, name, "video", passedAtt, totalAtt);
                    RunLog.i("cxstudy video start chapter=" + ch.id + " name=" + name);
                    try {
                        String resp = reportVideo(ctx, courseId, clazzid, marg, a, rate);
                        lastResp = resp;
                        if (isPassed(resp)) {
                            okVideo++;
                            passedAtt++;
                            RunLog.i("cxstudy video ok name=" + name);
                        } else {
                            failed++;
                            RunLog.w("cxstudy video not passed name=" + name + " kind=" + describe(resp));
                        }
                    } catch (Throwable t) {
                        failed++;
                        RunLog.w("cxstudy video fail: " + t);
                    }
                    try { Thread.sleep(1800); } catch (Throwable ignored) { }
                } else if (kind.contains("doc") || kind.contains(".pdf") || kind.contains(".ppt")
                        || kind.contains(".docx") || kind.contains(".xls")) {
                    docs++;
                    setRun(true, courseId, name, "doc", passedAtt, totalAtt);
                    RunLog.i("cxstudy doc start chapter=" + ch.id + " name=" + name);
                    try {
                        String resp = documentJob(ctx, courseId, clazzid, ch.id, a);
                        lastResp = resp;
                        if (isStatusOk(resp)) {
                            okDoc++;
                            passedAtt++;
                            RunLog.i("cxstudy doc ok name=" + name);
                        } else {
                            failed++;
                            RunLog.w("cxstudy doc not done name=" + name + " kind=" + describe(resp));
                        }
                    } catch (Throwable t) {
                        failed++;
                        RunLog.w("cxstudy doc fail: " + t);
                    }
                    try { Thread.sleep(1800); } catch (Throwable ignored) { }
                } else {
                    RunLog.i("cxstudy skip type=" + a.optString("type", "") + " module=" + module + " name=" + name);
                }
            }
        }

        int unfinished = Math.max(0, totalAtt - passedAtt);
        JSONObject out = new JSONObject();
        out.put("chapters", chs.size());
        out.put("taskDot", totalAtt);
        out.put("passed", passedAtt);
        out.put("unfinished", unfinished);
        out.put("videos", videos);
        out.put("docs", docs);
        out.put("okVideo", okVideo);
        out.put("okDoc", okDoc);
        out.put("failed", failed);

        try {
            boolean keepOld = false;
            String oldRaw = ctx.getSharedPreferences("tgu_prog", Context.MODE_PRIVATE)
                    .getString("p_" + courseId, "");
            if (totalAtt == 0 && !oldRaw.isEmpty()) {
                try {
                    JSONObject po = new JSONObject(oldRaw);
                    if (po.optInt("taskDot", 0) > 0 && po.optInt("unfinished", 0) == 0) keepOld = true;
                } catch (Throwable ignored) { }
            }
            if (!keepOld) {
            JSONObject prog = new JSONObject();
            prog.put("taskDot", totalAtt);
            prog.put("unfinished", unfinished);
            prog.put("chapters", chs.size());
            prog.put("chap", totalAtt == 0 ? "无任务点"
                    : (unfinished == 0 ? "已完成" : ("剩 " + unfinished + " 个任务点")));
            ctx.getSharedPreferences("tgu_prog", Context.MODE_PRIVATE).edit()
                    .putString("p_" + courseId, prog.toString())
                    .putLong("t_" + courseId, System.currentTimeMillis())
                    .apply();
            }
        } catch (Throwable ignored) { }

        setRun(false, courseId, "完成", "done", passedAtt, totalAtt);
        RunLog.i("cxstudy done " + out);
        return out;
    }
}
