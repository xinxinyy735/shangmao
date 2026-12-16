package cn.tgu.schedule.Yxin;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 胖乖生活（qiekj）洗衣机状态查询。
 * 参考：Night-stars-1/wash 的 SigningInterceptor + 233576/pangguai-ios README + HEUdbh/pg_hono。
 *
 * 签名：sha256("appSecret=<secret>&channel=android_app&timestamp=<ms>&token=<token>&version=<v>&<path>")
 * 头：Authorization / Version / channel / timestamp / sign
 * 说明：查设备只要求 token 非空（官方拿任意串都进业务逻辑），所以没登录也能看状态。
 */
final class PgWash {

    private PgWash() { }

    private static final String BASE = "https://userapi.qiekj.com";
    private static final String APP_SECRET = "nFU9pbG8YQoAe1kFh+E7eyrdlSLglwEJeA0wwHB1j5o=";
    private static final String CHANNEL = "android_app";
    private static final String VERSION = "1.151.1";
    private static final String CATEGORY = "wash";
    private static final String APP_ID = "44efec05494c4ca3a4a7ada47722a1a8";
    private static final String UA =
            "QEUser/" + VERSION + " (com.qiekj.user; build:402; Android 13; userChannel:android_app; version:"
                    + VERSION + ") OkHttp/4.12.0";
    private static final String[] RISK_PATHS = {"/trade/create", "/goods/water/unlock", "/goods/shower/unlock"};
    private static final String LAT = "39.903179";
    private static final String LNG = "116.397755";

    private static boolean isRiskPath(String path) {
        for (String p : RISK_PATHS) if (p.equals(path)) return true;
        return false;
    }

    static String token(Context ctx) {
        String t = ctx.getSharedPreferences("tgu_pg", Context.MODE_PRIVATE).getString("token", "");
        if (t == null || t.trim().isEmpty()) t = "guest";
        return t.trim();
    }

    static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static JSONObject call(Context ctx, String path, Map<String, String> fields) throws Exception {
        String token = token(ctx);
        String ts = String.valueOf(System.currentTimeMillis());
        String sign = sha256("appSecret=" + APP_SECRET + "&channel=" + CHANNEL
                + "&timestamp=" + ts + "&token=" + token + "&version=" + VERSION + "&" + path);

        StringBuilder body = new StringBuilder();
        boolean hasToken = false;
        if (fields != null) {
            for (Map.Entry<String, String> e : fields.entrySet()) {
                if (body.length() > 0) body.append('&');
                if ("token".equals(e.getKey())) hasToken = true;
                body.append(URLEncoder.encode(e.getKey(), "UTF-8"))
                        .append('=')
                        .append(URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), "UTF-8"));
            }
        }
        // 新版客户端把 token 也放在表单里
        if (!hasToken) {
            if (body.length() > 0) body.append('&');
            body.append("token=").append(URLEncoder.encode(token, "UTF-8"));
        }
        byte[] bytes = body.toString().getBytes("UTF-8");

        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", token);
        c.setRequestProperty("Version", VERSION);
        c.setRequestProperty("channel", CHANNEL);
        c.setRequestProperty("timestamp", ts);
        c.setRequestProperty("sign", sign);
        c.setRequestProperty("phoneBrand", "Xiaomi");
        c.setRequestProperty("deviceId", "tgu-" + Math.abs((token + path).hashCode()));
        c.setRequestProperty("imei", "tgu-imei");
        c.setRequestProperty("categoryCode", CATEGORY);
        c.setRequestProperty("lat", LAT);
        c.setRequestProperty("lng", LNG);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");

        // 风控签名（下单/出水三条路径）
        if (isRiskPath(path)) {
            String riskRaw = "appSecret=" + APP_SECRET
                    + "&categoryCode=" + CATEGORY
                    + "&channel=" + CHANNEL
                    + "&imei=tgu-imei"
                    + "&lat=" + LAT
                    + "&lng=" + LNG
                    + "&timestamp=" + ts
                    + "&token=" + token
                    + "&version=" + VERSION
                    + "&" + path;
            c.setRequestProperty("orderRiskSign", sha256(riskRaw));
            c.setRequestProperty("orderRiskTimestamp", ts);
        }
        c.setFixedLengthStreamingMode(bytes.length);
        OutputStream os = c.getOutputStream();
        os.write(bytes);
        os.close();
        InputStream in = c.getResponseCode() >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        c.disconnect();
        String text = new String(bo.toByteArray(), "UTF-8");
        try {
            return new JSONObject(text);
        } catch (Throwable t) {
            RunLog.w("pg bad json: " + (text.length() > 120 ? text.substring(0, 120) : text));
            return null;
        }
    }

    /** 发短信验证码（登录用） */
    static JSONObject sendCode(Context ctx, String phone) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("phone", phone);
            f.put("template", "1");
            JSONObject r = call(ctx, "/common/sms/sendCode", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ok ? "已发送" : "发送失败"));
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "发送失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 手机号 + 验证码登录，成功后存 token */
    static JSONObject login(Context ctx, String phone, String verify) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("channel", CHANNEL);
            f.put("phone", phone);
            f.put("verify", verify);
            JSONObject r = call(ctx, "/user/reg", f);
            JSONObject d = r == null ? null : r.optJSONObject("data");
            String tok = d == null ? "" : d.optString("token", "");
            if (r != null && r.optInt("code", -1) == 0 && !tok.isEmpty()) {
                ctx.getSharedPreferences("tgu_pg", Context.MODE_PRIVATE).edit()
                        .putString("token", tok).putString("phone", phone).apply();
                out.put("ok", true);
                out.put("msg", "登录成功");
                out.put("token", tok);
            } else {
                out.put("ok", false);
                out.put("msg", r == null ? "没返回" : r.optString("msg", "登录失败"));
            }
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "登录失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    static boolean hasToken(Context ctx) {
        String t = ctx.getSharedPreferences("tgu_pg", Context.MODE_PRIVATE).getString("token", "");
        return t != null && !t.trim().isEmpty();
    }
    /** 只查详情（监控剩余时间用，不走扫码） */
    static JSONObject detailOnly(Context ctx, String goodsId) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("goodsId", goodsId);
            JSONObject det = call(ctx, "/goods/normal/details", f);
            JSONObject dd = det == null ? null : det.optJSONObject("data");
            if (dd == null) { out.put("ok", false); out.put("msg", "查不到设备"); return out; }
            String errCode = String.valueOf(dd.opt("deviceErrorCode") == null ? "" : dd.opt("deviceErrorCode"));
            int remain = Math.max(0, dd.optInt("remainTime", 0));
            String kind;
            if (errCode.isEmpty() && remain == 0) kind = "idle";
            else if ("2".equals(errCode) || remain > 0) kind = "running";
            else if ("7".equals(errCode)) kind = "reserved";
            else if ("4111".equals(errCode)) kind = "disabled";
            else if ("4204".equals(errCode) || "99".equals(errCode)) kind = "offline";
            else if ("-100".equals(errCode) || "4000".equals(errCode)
                    || "4107".equals(errCode) || "5023".equals(errCode)) kind = "fault";
            else kind = "unknown";
            out.put("ok", true);
            out.put("goodsId", goodsId);
            out.put("name", dd.optString("name", ""));
            out.put("status", kind);
            out.put("remain", remain);
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", String.valueOf(t)); } catch (Throwable ignored) { }
        }
        return out;
    }
    // ---------- 下单 / 支付 / 订单 ----------

    /** 下单：promotions + items 两个 JSON 字符串（照 pangguai-ios 的 PGClient） */
    static JSONObject createTrade(Context ctx, String goodsId, String skuId, String orgId) {
        JSONObject out = new JSONObject();
        try {
            String promotions = "[{\"assetId\":\"0\",\"oldPromotionId\":\"3482\",\"orgId\":\"" + orgId
                    + "\",\"promotionId\":\"0\",\"promotionType\":\"4\"}]";
            String items = "[{\"amount\":\"1\",\"goodsId\":\"" + goodsId + "\",\"num\":\"1\",\"skuId\":\""
                    + skuId + "\",\"soldType\":\"1\"}]";
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("promotions", promotions);
            f.put("items", items);
            JSONObject r = call(ctx, "/trade/create", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ok ? "下单成功" : "下单失败"));
            if (ok) {
                JSONObject d = r.optJSONObject("data");
                out.put("orderNo", d == null ? "" : d.optString("orderId", ""));
            } else if (r != null) {
                JSONObject d = r.optJSONObject("data");
                if (d != null) out.put("incompleteOrderId", d.optString("incompleteOrderId", ""));
                out.put("code", r.optInt("code", -1));
            }
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "下单失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 取支付串：payType 13=支付宝，32=微信，2=钱包 */
    static JSONObject prePay(Context ctx, String orderNo, int payType) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("orderNo", orderNo);
            f.put("payType", String.valueOf(payType));
            JSONObject r = call(ctx, "/pay/unify/prePay", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            JSONObject d = r == null ? null : r.optJSONObject("data");
            String param = d == null ? "" : d.optString("prepayParam", "");
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ok ? "ok" : "取支付串失败"));
            out.put("prepayParam", param);
            if (d != null && d.optJSONArray("payTypeList") != null) out.put("payTypeList", d.optJSONArray("payTypeList"));
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "支付失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 钱包余额支付（payType 恒为 2） */
    static JSONObject walletPay(Context ctx, String orderNo) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("orderNo", orderNo);
            f.put("payType", "2");
            JSONObject r = call(ctx, "/pay/unify/pay", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ok ? "支付成功" : "余额支付失败"));
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "余额支付失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 查这笔单付了没：data 为 true/false */
    static JSONObject payStatus(Context ctx, String orderNo, int payType) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("orderNo", orderNo);
            f.put("payType", String.valueOf(payType));
            JSONObject r = call(ctx, "/order/pay_status", f);
            boolean paid = r != null && r.optBoolean("data", false);
            out.put("ok", r != null && r.optInt("code", -1) == 0);
            out.put("paid", paid);
            out.put("msg", r == null ? "没返回" : r.optString("msg", paid ? "已支付" : "未支付"));
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "查询失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 订单列表 */
    static JSONObject orders(Context ctx) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("page", "1");
            f.put("pageSize", "20");
            f.put("orderStatus", "");
            JSONObject r = call(ctx, "/order/list", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ""));
            JSONObject d = r == null ? null : r.optJSONObject("data");
            JSONArray list = d == null ? null : d.optJSONArray("list");
            out.put("list", list == null ? new JSONArray() : list);
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "查询失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }

    /** 撤销未启动订单 */
    static JSONObject cancel(Context ctx, String orderId) {
        JSONObject out = new JSONObject();
        try {
            Map<String, String> f = new LinkedHashMap<String, String>();
            f.put("orderId", orderId);
            JSONObject r = call(ctx, "/order/cancel", f);
            boolean ok = r != null && r.optInt("code", -1) == 0;
            out.put("ok", ok);
            out.put("msg", r == null ? "没返回" : r.optString("msg", ok ? "已撤销" : "撤销失败"));
        } catch (Throwable t) {
            try { out.put("ok", false); out.put("msg", "撤销失败：" + t); } catch (Throwable ignored) { }
        }
        return out;
    }
    /** 从扫码链接/机器码里抠出 NQT（也接受 SN） */
    static String normalizeCode(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        int i = s.indexOf("NQT=");
        if (i >= 0) {
            String t = s.substring(i + 4);
            int amp = t.indexOf('&');
            if (amp >= 0) t = t.substring(0, amp);
            return t;
        }
        i = s.indexOf("SN=");
        if (i >= 0) {
            String t = s.substring(i + 3);
            int amp = t.indexOf('&');
            if (amp >= 0) t = t.substring(0, amp);
            return t;
        }
        return s;
    }

    /** 查设备：扫码 → 详情 → 套餐，合成一个给 H5 用 */
    static JSONObject query(Context ctx, String raw) {
        JSONObject out = new JSONObject();
        try {
            String code = normalizeCode(raw);
            if (code.isEmpty()) {
                out.put("ok", false);
                out.put("msg", "先扫码或粘贴机器码");
                return out;
            }

            Map<String, String> f1 = new LinkedHashMap<String, String>();
            f1.put("NQT", code);
            JSONObject scan = call(ctx, "/goods/scan/v2", f1);
            if (scan == null) {
                out.put("ok", false);
                out.put("msg", "扫码接口没返回");
                return out;
            }
            if (scan.optInt("code", -1) != 0) {
                RunLog.w("pg query fail code=" + scan.optInt("code", -1) + " msg=" + scan.optString("msg", ""));
                out.put("ok", false);
                out.put("msg", scan.optString("msg", "扫码失败"));
                out.put("code", scan.optInt("code", -1));
                return out;
            }
            JSONObject sd = scan.optJSONObject("data");
            String goodsId = sd == null ? "" : sd.optString("id", "");
            if (goodsId.isEmpty()) {
                out.put("ok", false);
                out.put("msg", "这台机器没绑定商家（code 4000 那类）");
                return out;
            }

            Map<String, String> f2 = new LinkedHashMap<String, String>();
            f2.put("goodsId", goodsId);
            JSONObject det = call(ctx, "/goods/normal/details", f2);
            JSONObject dd = det == null ? null : det.optJSONObject("data");

            Map<String, String> f3 = new LinkedHashMap<String, String>();
            f3.put("goodsId", goodsId);
            JSONObject sku = call(ctx, "/goods/normal/skus", f3);
            JSONArray skus = sku == null ? null : sku.optJSONArray("data");

            String errCode = dd == null ? "" : String.valueOf(dd.opt("deviceErrorCode") == null
                    ? "" : dd.opt("deviceErrorCode"));
            int remain = dd == null ? 0 : Math.max(0, dd.optInt("remainTime", 0));
            String kind;
            if (errCode.isEmpty() && remain == 0) kind = "idle";
            else if ("2".equals(errCode) || remain > 0) kind = "running";
            else if ("7".equals(errCode)) kind = "reserved";
            else if ("4111".equals(errCode)) kind = "disabled";
            else if ("4204".equals(errCode) || "99".equals(errCode)) kind = "offline";
            else if ("-100".equals(errCode) || "4000".equals(errCode)
                    || "4107".equals(errCode) || "5023".equals(errCode)) kind = "fault";
            else kind = "unknown";

            out.put("ok", true);
            out.put("goodsId", goodsId);
            out.put("name", dd == null ? "" : dd.optString("name", ""));
            out.put("orgName", dd == null ? "" : dd.optString("orgName", ""));
            out.put("category", sd == null ? "" : sd.optString("categoryName", "洗衣机"));
            out.put("status", kind);
            out.put("remain", remain);
            out.put("errCode", errCode);
            out.put("errMsg", dd == null ? "" : dd.optString("deviceErrorMsg", ""));
            out.put("tel", dd == null ? "" : dd.optString("serviceTelephone", ""));
            out.put("skus", skus == null ? new JSONArray() : skus);
        } catch (Throwable t) {
            try {
                out.put("ok", false);
                out.put("msg", "查询失败：" + t);
            } catch (Throwable ignored) { }
        }
        return out;
    }
}
