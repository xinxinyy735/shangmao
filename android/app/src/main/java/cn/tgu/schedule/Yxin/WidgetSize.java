package cn.tgu.schedule.Yxin;

import android.appwidget.AppWidgetManager;
import android.content.Context;

/**
 * 小组件尺寸解析（参考 f3ngka0/youwu 的 WidgetSizing）：
 * 启动器给的是一段区间而不是单一尺寸，横屏取 maxWidth，竖屏取 minWidth；
 * medium（4×2 双栏版）判定：宽度 ≥ 200dp。
 */
final class WidgetSize {

    final int widthDp;
    final int heightDp;
    final boolean medium;

    private WidgetSize(int w, int h, boolean medium) {
        this.widthDp = w;
        this.heightDp = h;
        this.medium = medium;
    }

    static WidgetSize from(Context ctx, android.os.Bundle opt, boolean defaultMedium) {
        int minW = 0, maxW = 0, minH = 0, maxH = 0;
        if (opt != null) {
            minW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            maxW = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
            minH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            maxH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        }
        boolean landscape = false;
        try {
            landscape = ctx.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        } catch (Throwable ignored) { }

        int w = (landscape ? maxW : minW);
        if (w <= 0) w = (landscape ? minW : maxW);
        if (w <= 0) w = defaultMedium ? 250 : 110;

        int h = landscape ? minH : maxH;
        if (h <= 0) h = minH;
        if (h <= 0) h = 110;

        return new WidgetSize(w, h, w >= 200);
    }

    /** 超高分配时夹一下卡片高度，避免被拉成竖条 */
    static Integer cardHeight(int width, int height, boolean medium) {
        if (width <= 0 || height <= 0) return null;
        int preferred = Math.max(medium ? width / 2 : width, 168);
        return height > preferred * 1.35f ? preferred : null;
    }
}
