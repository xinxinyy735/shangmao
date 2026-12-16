package cn.tgu.schedule.Yxin;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * 自学习验证码识别：不依赖外部模型（ddddocr 的 charsets.json 拉不到）。
 *
 * 思路：
 *   1. 二值化（取深色像素）→ 垂直投影切成 4 段 → 每段缩成 16×16 位图；
 *   2. 识别：与该字符已有模板做逐像素比对，取最相似且超过阈值的；
 *   3. 学习：用户手输并登录成功后，把这张图的 4 段按字符存成模板。
 *
 * 模板存 filesDir/ocr_tpl.json：{"a":["hex-mask", ...], ...}
 */
final class TemplateOcr {

    private static final int W = 16, H = 16;
    private static final int NEED = 4;          // 门户验证码 4 位
    private static JSONObject tpl;              // char -> array of hex masks

    private TemplateOcr() { }

    private static synchronized JSONObject tpl(Context ctx) {
        if (tpl != null) return tpl;
        tpl = new JSONObject();
        try {
            File f = new File(ctx.getFilesDir(), "ocr_tpl.json");
            if (f.exists()) {
                byte[] b = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f);
                int n = in.read(b);
                in.close();
                if (n > 0) tpl = new JSONObject(new String(b, 0, n, "UTF-8"));
            }
        } catch (Throwable ignored) { }
        return tpl;
    }

    private static synchronized void save(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), "ocr_tpl.json");
            FileOutputStream out = new FileOutputStream(f);
            out.write(tpl(ctx).toString().getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) { }
    }

    /** 切成若干段（按列投影的空白分隔），每段输出 16×16 的 0/1 串 */
    static java.util.List<String> segments(byte[] png) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        try {
            Bitmap src = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (src == null) return out;
            int w = src.getWidth(), h = src.getHeight();
            boolean[][] dark = new boolean[w][h];
            int[] col = new int[w];
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    int px = src.getPixel(x, y);
                    int r = (px >> 16) & 0xFF, g = (px >> 8) & 0xFF, b = px & 0xFF;
                    int lum = (r * 38 + g * 75 + b * 15) >> 7;
                    boolean ink = lum < 170 && (b > r);   // 蓝色字：偏蓝且不亮
                    dark[x][y] = ink;
                    if (ink) col[x]++;
                }
            }
            // 找列投影的连续非空区间
            int x = 0;
            while (x < w) {
                while (x < w && col[x] < 2) x++;
                int s = x;
                while (x < w && col[x] >= 2) x++;
                int e = x;
                if (e - s >= 3) out.add(mask(dark, s, e, h));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private static String mask(boolean[][] dark, int x0, int x1, int h) {
        int sw = Math.max(1, x1 - x0);
        StringBuilder sb = new StringBuilder(W * H);
        for (int yy = 0; yy < H; yy++) {
            int sy = yy * h / H;
            for (int xx = 0; xx < W; xx++) {
                int sx = x0 + xx * sw / W;
                boolean ink = false;
                for (int k = -1; k <= 1 && !ink; k++) {
                    int sx2 = sx + k;
                    if (sx2 >= x0 && sx2 < x1) ink = dark[sx2][sy];
                }
                sb.append(ink ? '1' : '0');
            }
        }
        return sb.toString();
    }

    private static int dist(String a, String b) {
        int d = 0;
        for (int i = 0; i < Math.min(a.length(), b.length()); i++) if (a.charAt(i) != b.charAt(i)) d++;
        return d;
    }

    /** 识别；返回 null 或 4 位字符串 */
    static String recognize(Context ctx, byte[] png) {
        java.util.List<String> segs = segments(png);
        if (segs.size() != NEED) {
            RunLog.i("ocr(seg) count=" + segs.size());
            return null;
        }
        JSONObject t = tpl(ctx);
        StringBuilder sb = new StringBuilder();
        int worst = 0;
        for (String s : segs) {
            String bestCh = null;
            int bestD = 9999;
            java.util.Iterator<String> it = t.keys();
            while (it.hasNext()) {
                String ch = it.next();
                JSONArray arr = t.optJSONArray(ch);
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    int d = dist(s, arr.optString(i, ""));
                    if (d < bestD) { bestD = d; bestCh = ch; }
                }
            }
            if (bestCh == null || bestD > W * H / 4) {   // 相似度不够就放弃
                RunLog.i("ocr(seg) unknown bestD=" + bestD);
                return null;
            }
            worst = Math.max(worst, bestD);
            sb.append(bestCh);
        }
        RunLog.i("ocr(tpl) = " + sb + " worst=" + worst);
        return sb.toString();
    }

    /** 学习：把这张图的各段按已知字符存成模板 */
    static void learn(Context ctx, byte[] png, String code) {
        if (code == null) return;
        code = code.trim();
        java.util.List<String> segs = segments(png);
        if (segs.size() != code.length()) return;
        JSONObject t = tpl(ctx);
        for (int i = 0; i < segs.size(); i++) {
            String ch = String.valueOf(code.charAt(i));
            try {
                JSONArray arr = t.optJSONArray(ch);
                if (arr == null) arr = new JSONArray();
                if (arr.length() >= 8) continue;      // 每个字符最多存 8 个
                arr.put(segs.get(i));
                t.put(ch, arr);
            } catch (Throwable ignored) { }
        }
        save(ctx);
        RunLog.i("ocr learn code=" + code + " templates=" + t.length());
    }
}
