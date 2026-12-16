package cn.tgu.schedule.Yxin;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

/**
 * 小组件公共逻辑（参考 f3ngka0/youwu）：
 *   - 数据来自 H5 推送的 prefs: widget_json
 *   - 两种尺寸：2×2（widget_card_small）/ 4×2（widget_card_medium），由 WidgetSize 判定
 *   - 每分钟 AlarmManager tick 重画，倒计时按时间戳实时算
 */
final class WidgetCore {

    static final String PREFS = "tgu";
    static final String KEY = "widget_json";
    static final String ACTION_REFRESH = "cn.tgu.schedule.Yxin.WIDGET_REFRESH";
    static final String ACTION_TICK = "cn.tgu.schedule.Yxin.WIDGET_TICK";

    private WidgetCore() { }

    static JSONObject load(Context ctx) {
        try {
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
            if (raw != null && !raw.isEmpty()) return new JSONObject(raw);
        } catch (Throwable ignored) { }
        return null;
    }

    static void push(Context ctx, String json) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY, json).apply();
        } catch (Throwable ignored) { }
        refreshAll(ctx);
    }

    static RemoteViews build(Context ctx, WidgetSize size) {
        return WidgetRender.render(ctx, size, load(ctx), false);
    }

    static RemoteViews build(Context ctx, WidgetSize size, boolean forceBar) {
        return WidgetRender.render(ctx, size, load(ctx), forceBar);
    }

    static void refreshAll(Context ctx) {
        Class<?>[] cls = {WidgetProvider.class, Widget21.class, Widget23.class, Widget41.class, Widget42.class};
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        for (Class<?> c : cls) {
            try {
                ComponentName cn = new ComponentName(ctx, c);
                for (int id : mgr.getAppWidgetIds(cn)) {
                    boolean defMedium = (c == Widget42.class || c == Widget23.class);
                    WidgetSize size = WidgetSize.from(ctx, mgr.getAppWidgetOptions(id), defMedium);
                    mgr.updateAppWidget(id, build(ctx, size));
                }
            } catch (Throwable ignored) { }
        }
    }

    static void scheduleTick(Context ctx, boolean on, int requestCode) {
        try {
            android.app.AlarmManager am =
                    (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(ctx, WidgetTickReceiver.class).setAction(ACTION_TICK);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (android.os.Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(ctx, requestCode, i, flags);
            if (on) {
                am.setInexactRepeating(android.app.AlarmManager.RTC,
                        System.currentTimeMillis() + 60000, 60000, pi);
            } else {
                am.cancel(pi);
            }
        } catch (Throwable ignored) { }
    }

    static PendingIntent openApp(Context ctx) {
        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (android.os.Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(ctx, 0, open, flags);
    }

    /* ---------------- 基类 ---------------- */

    static abstract class Base extends AppWidgetProvider {
        abstract boolean medium();

        /** 强制横条（2×1 / 4×1），不受启动器给的框影响 */
        boolean forceBar() { return false; }

        private WidgetSize sizeFor(Context ctx, int id) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            return WidgetSize.from(ctx, mgr.getAppWidgetOptions(id), medium());
        }

        @Override
        public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
            for (int id : ids) mgr.updateAppWidget(id, build(ctx, sizeFor(ctx, id), forceBar()));
        }

        @Override
        public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id,
                                             android.os.Bundle newOptions) {
            mgr.updateAppWidget(id, build(ctx, sizeFor(ctx, id), forceBar()));
        }

        @Override
        public void onReceive(Context ctx, Intent intent) {
            super.onReceive(ctx, intent);
            String a = intent.getAction();
            if (ACTION_REFRESH.equals(a) || ACTION_TICK.equals(a)) {
                AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
                for (int id : mgr.getAppWidgetIds(new ComponentName(ctx, getClass()))) {
                    mgr.updateAppWidget(id, build(ctx, sizeFor(ctx, id), forceBar()));
                }
            }
        }

        @Override
        public void onEnabled(Context ctx) {
            super.onEnabled(ctx);
            scheduleTick(ctx, true, medium() ? 2002 : 2001);
        }

        @Override
        public void onDisabled(Context ctx) {
            super.onDisabled(ctx);
            scheduleTick(ctx, false, medium() ? 2002 : 2001);
        }
    }
}
