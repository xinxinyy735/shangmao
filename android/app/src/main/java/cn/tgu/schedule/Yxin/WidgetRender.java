package cn.tgu.schedule.Yxin;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 小组件渲染（参考 f3ngka0/youwu 的 WidgetRenderer）：
 * 六态收敛为四态（上课中 / 即将上课 / 已下课 / 今天无课），
 * 大号倒计时用橙色数字，底部状态卡给确定性进度环（Bitmap 绘制，非动画）。
 */
final class WidgetRender {

    private WidgetRender() { }

    static RemoteViews render(Context ctx, WidgetSize size, JSONObject o, boolean forceBar) {
        // 选版式：1 行高→横条；高>宽 1.15 倍→竖版；宽≥200→双栏；否则单栏
        boolean bar = forceBar || (size.heightDp < 110 && size.widthDp >= 250);
        boolean tall = !bar && size.heightDp > size.widthDp * 1.15f;
        boolean medium = !bar && !tall && size.medium;
        RemoteViews rv = new RemoteViews(ctx.getPackageName(),
                bar ? R.layout.widget_card_bar
                        : (tall ? R.layout.widget_card_tall
                        : (medium ? R.layout.widget_card_medium : R.layout.widget_card_small)));
        String state = o == null ? "none" : o.optString("state", "none");
        JSONArray items = o == null ? null : o.optJSONArray("items");
        int n = items == null ? 0 : items.length();
        boolean none = o == null || n == 0;

        String title = none ? "今天没有课" : o.optString("title", "");
        String room = none ? "" : o.optString("room", "");
        int remain = remainOf(o);
        int prog = o == null ? 0 : o.optInt("prog", 0);
        int week = o == null ? 0 : o.optInt("week", 0);
        String weekText = week > 0 ? ("第 " + week + " 周") : "";

        // 状态 → 徽章文案 / 底色 / 主色
        String label;
        int badge;
        int strong;
        if (!none && "live".equals(state)) {
            label = "正在上课"; badge = R.drawable.w_badge_green; strong = 0xFF22A05A;
        } else if (!none && "soon".equals(state)) {
            label = "下一节课"; badge = R.drawable.w_badge_blue; strong = 0xFF2F6BDD;
        } else if (!none) {
            label = "已下课"; badge = R.drawable.w_badge_gray; strong = 0xFF6B7280;
        } else {
            label = "今天无课"; badge = R.drawable.w_badge_gray; strong = 0xFF6B7280;
        }

        boolean isLive = "live".equals(state), isSoon = "soon".equals(state);

        if (bar) {
            rv.setTextViewText(R.id.wb_label, label);
            rv.setTextColor(R.id.wb_label, strong);
            rv.setInt(R.id.wb_chip, "setBackgroundResource", badge);
            rv.setTextViewText(R.id.wb_name, title);
            rv.setTextViewText(R.id.wb_room, room);
            String rightText;
            if (none) rightText = "今天没课";
            else if (isLive) rightText = "还剩 " + Math.max(0, remain) + " 分钟";
            else if (isSoon) rightText = "距上课 " + Math.max(0, remain) + " 分钟";
            else rightText = "今天的课已上完";
            rv.setTextViewText(R.id.wb_right, rightText);
            rv.setTextColor(R.id.wb_right, none ? 0xFF9AA0A8 : strong);
            rv.setOnClickPendingIntent(R.id.wb_root, WidgetCore.openApp(ctx));
        } else if (tall) {
            rv.setTextViewText(R.id.ts_label, label);
            rv.setTextColor(R.id.ts_label, strong);
            rv.setInt(R.id.ts_chip, "setBackgroundResource", badge);
            rv.setTextViewText(R.id.ts_week, weekText);
            boolean tallLive = isLive, tallSoon = isSoon;
            rv.setTextViewText(R.id.ts_prefix, (tallLive || tallSoon) ? (tallLive ? "还剩" : "距离上课") : "");
            rv.setTextViewText(R.id.ts_big, none ? "没课" : ((tallLive || tallSoon) ? String.valueOf(Math.max(0, remain)) : "已完"));
            rv.setTextColor(R.id.ts_big, none ? 0xFF9AA0A8 : ((tallLive || tallSoon) ? 0xFFF2673A : 0xFF22A05A));
            rv.setTextViewText(R.id.ts_unit, none ? "好好休息" : ((tallLive || tallSoon) ? "分钟" : "今天的课都上完啦"));
            rv.setTextViewText(R.id.ts_name, title);
            rv.setTextViewText(R.id.ts_room, room);
            rv.setTextViewText(R.id.ts_count, n + " 节");
            bindRows3(rv, items, n);
            // 高度不够就把「今日课程」整块收起来，保证状态卡不被挤掉
            boolean roomForList = size.heightDp >= 260;
            rv.setViewVisibility(R.id.ts_list_header, roomForList ? View.VISIBLE : View.GONE);
            rv.setTextViewText(R.id.ts_card_label, isLive ? "还剩" : (isSoon ? "距离上课" : "今天的课"));
            rv.setTextViewText(R.id.ts_card_main, none ? "--" : ((isLive || isSoon) ? String.valueOf(Math.max(0, remain)) : "已上完"));
            rv.setTextViewText(R.id.ts_card_post, (isLive || isSoon) ? "分钟" : "");
            rv.setImageViewBitmap(R.id.ts_ring, ringBitmap(isLive ? prog : ((isLive || isSoon || none) ? 0 : 100)));
            rv.setOnClickPendingIntent(R.id.ts_root, WidgetCore.openApp(ctx));
        } else if (medium) {
            rv.setTextColor(R.id.wm_label, strong);
            rv.setInt(R.id.wm_chip, "setBackgroundResource", badge);
            rv.setTextViewText(R.id.wm_week, weekText);
            bindBig(rv, medium, state, none, remain, strong);
            rv.setTextViewText(R.id.wm_name, title);
            rv.setTextViewText(R.id.wm_room, room);
            bindCard(rv, medium, state, none, remain, prog);
            rv.setTextViewText(R.id.wm_count, n + " 节");
            bindRows4(rv, items, n);
            rv.setViewVisibility(R.id.wm_empty, n == 0 ? View.VISIBLE : View.GONE);
            rv.setOnClickPendingIntent(R.id.wm_root, WidgetCore.openApp(ctx));
        } else {
            rv.setTextViewText(R.id.ws_label, label);
            rv.setTextColor(R.id.ws_label, strong);
            rv.setInt(R.id.ws_chip, "setBackgroundResource", badge);
            rv.setTextViewText(R.id.ws_week, weekText);
            bindBig(rv, medium, state, none, remain, strong);
            rv.setTextViewText(R.id.ws_name, title);
            rv.setTextViewText(R.id.ws_room, room);
            bindCard(rv, medium, state, none, remain, prog);
            rv.setOnClickPendingIntent(R.id.ws_root, WidgetCore.openApp(ctx));
        }
        return rv;
    }

    private static void bindBig(RemoteViews rv, boolean medium, String state, boolean none,
                                int remain, int strong) {
        int prefix = medium ? R.id.wm_prefix : R.id.ws_prefix;
        int big = medium ? R.id.wm_big : R.id.ws_big;
        int unit = medium ? R.id.wm_unit : R.id.ws_unit;

        if (none) {
            rv.setViewVisibility(prefix, View.GONE);
            rv.setTextViewText(big, "没课");
            rv.setTextViewTextSize(big, android.util.TypedValue.COMPLEX_UNIT_SP, medium ? 26 : 30);
            rv.setTextColor(big, 0xFF9AA0A8);
            rv.setTextViewText(unit, "好好休息");
            return;
        }
        if ("live".equals(state) || "soon".equals(state)) {
            int min = Math.max(0, remain);
            rv.setViewVisibility(prefix, View.VISIBLE);
            rv.setTextViewText(prefix, "live".equals(state) ? "还剩" : "距离上课");
            rv.setTextViewText(big, String.valueOf(min));
            // 位数越多字号越小，避免溢出左栏
            float sp;
            if (min >= 100) sp = medium ? 22 : 26;
            else if (min >= 10) sp = medium ? 27 : 32;
            else sp = medium ? 30 : 36;
            rv.setTextViewTextSize(big, android.util.TypedValue.COMPLEX_UNIT_SP, sp);
            rv.setTextColor(big, 0xFFF2673A);
            rv.setTextViewText(unit, "分钟");
        } else {
            rv.setViewVisibility(prefix, View.GONE);
            rv.setTextViewText(big, "已完");
            rv.setTextViewTextSize(big, android.util.TypedValue.COMPLEX_UNIT_SP, medium ? 26 : 30);
            rv.setTextColor(big, 0xFF22A05A);
            rv.setTextViewText(unit, "今天的课都上完啦");
        }
    }

    private static void bindCard(RemoteViews rv, boolean medium, String state, boolean none,
                                 int remain, int prog) {
        int label = medium ? R.id.wm_card_label : R.id.ws_card_label;
        int main = medium ? R.id.wm_card_main : R.id.ws_card_main;
        int post = medium ? R.id.wm_card_post : R.id.ws_card_post;
        int ring = medium ? R.id.wm_ring : R.id.ws_ring;
        int softBg = medium ? R.id.wm_status : R.id.ws_status;

        int percent;
        if (none) {
            rv.setTextViewText(label, "下一节课");
            rv.setTextViewText(main, "--");
            rv.setTextViewText(post, "");
            percent = 0;
        } else if ("live".equals(state)) {
            rv.setTextViewText(label, "还剩");
            rv.setTextViewText(main, String.valueOf(Math.max(0, remain)));
            rv.setTextViewText(post, "分钟");
            percent = Math.min(100, Math.max(0, prog));
        } else if ("soon".equals(state)) {
            rv.setTextViewText(label, "距离上课");
            rv.setTextViewText(main, String.valueOf(Math.max(0, remain)));
            rv.setTextViewText(post, "分钟");
            percent = 0;
        } else {
            rv.setTextViewText(label, "今天的课");
            rv.setTextViewText(main, "已上完");
            rv.setTextViewText(post, "");
            percent = 100;
        }
        rv.setInt(softBg, "setBackgroundResource", R.drawable.w_soft_blue);
        rv.setImageViewBitmap(ring, ringBitmap(percent));
    }

    private static void bindRows4(RemoteViews rv, JSONArray items, int n) {
        int[] rows = {R.id.wm_row1, R.id.wm_row2, R.id.wm_row3, R.id.wm_row4};
        int[] dots = {R.id.wm_dot1, R.id.wm_dot2, R.id.wm_dot3, R.id.wm_dot4};
        int[] times = {R.id.wm_t1, R.id.wm_t2, R.id.wm_t3, R.id.wm_t4};
        int[] names = {R.id.wm_n1, R.id.wm_n2, R.id.wm_n3, R.id.wm_n4};
        int[] dotRes = {R.drawable.w_dot0, R.drawable.w_dot1, R.drawable.w_dot2, R.drawable.w_dot3};

        for (int i = 0; i < rows.length; i++) {
            if (items != null && i < Math.min(n, rows.length)) {
                JSONObject it = items.optJSONObject(i);
                rv.setViewVisibility(rows[i], View.VISIBLE);
                rv.setInt(dots[i], "setBackgroundResource", dotRes[i % dotRes.length]);
                rv.setTextViewText(times[i], it == null ? "" : it.optString("t", ""));
                rv.setTextViewText(names[i], it == null ? "" : it.optString("n", ""));
            } else {
                rv.setViewVisibility(rows[i], View.GONE);
            }
        }
    }

    private static void bindRows3(RemoteViews rv, JSONArray items, int n) {
        boolean keepRows = true;
        int[] rows = {R.id.ts_row1, R.id.ts_row2, R.id.ts_row3};
        int[] dots = {R.id.ts_dot1, R.id.ts_dot2, R.id.ts_dot3};
        int[] times = {R.id.ts_t1, R.id.ts_t2, R.id.ts_t3};
        int[] names = {R.id.ts_n1, R.id.ts_n2, R.id.ts_n3};
        int[] dotRes = {R.drawable.w_dot0, R.drawable.w_dot1, R.drawable.w_dot2};
        for (int i = 0; i < rows.length; i++) {
            if (items != null && i < Math.min(n, rows.length)) {
                JSONObject it = items.optJSONObject(i);
                rv.setViewVisibility(rows[i], n > 0 && keepRows ? View.VISIBLE : View.GONE);
                rv.setInt(dots[i], "setBackgroundResource", dotRes[i % dotRes.length]);
                rv.setTextViewText(times[i], it == null ? "" : it.optString("t", ""));
                rv.setTextViewText(names[i], it == null ? "" : it.optString("n", ""));
            } else {
                rv.setViewVisibility(rows[i], View.GONE);
            }
        }
    }
    /** 确定性进度环：底环浅灰 + 进度弧（起点 12 点方向，顺时针） */
    static Bitmap ringBitmap(int percent) {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(9f);
        paint.setStrokeCap(Paint.Cap.ROUND);

        RectF box = new RectF(6, 6, size - 6, size - 6);
        paint.setColor(0xFFE3EAF6);
        c.drawArc(box, 0, 360, false, paint);

        paint.setColor(0xFF2F6BDD);
        c.drawArc(box, -90, 360f * Math.min(100, Math.max(0, percent)) / 100f, false, paint);

        // 中心点一个小圆点，视觉上是个「计时器」
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF2F6BDD);
        c.drawCircle(size / 2f, size / 2f, 9f, paint);
        return bmp;
    }

    static int remainOf(JSONObject o) {
        if (o == null) return 0;
        String state = o.optString("state", "none");
        long now = System.currentTimeMillis();
        long endAt = o.optLong("endAt", 0), startAt = o.optLong("startAt", 0);
        if ("live".equals(state) && endAt > 0) return (int) Math.max(0, (endAt - now) / 60000);
        if ("soon".equals(state) && startAt > 0) return (int) Math.max(0, (startAt - now) / 60000);
        return o.optInt("remain", 0);
    }
}
