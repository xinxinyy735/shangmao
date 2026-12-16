package cn.tgu.schedule.Yxin;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/** 每分钟 tick：重画 2×2 与 4×2，倒计时才真的在走 */
public class WidgetTickReceiver extends android.content.BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            Class<?>[] cls = {WidgetProvider.class, Widget21.class, Widget23.class, Widget41.class, Widget42.class};
            for (Class<?> c : cls) {
                ComponentName cn = new ComponentName(ctx, c);
                for (int id : mgr.getAppWidgetIds(cn)) {
                    boolean defMedium = (c == Widget42.class || c == Widget23.class);
                    mgr.updateAppWidget(id, WidgetCore.build(ctx,
                            WidgetSize.from(ctx, mgr.getAppWidgetOptions(id), defMedium)));
                }
            }
        } catch (Throwable ignored) { }
    }
}