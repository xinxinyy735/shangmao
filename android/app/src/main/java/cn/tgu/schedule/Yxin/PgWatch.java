package cn.tgu.schedule.Yxin;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

/**
 * 洗完提醒：付完款后台每 60 秒查一次设备剩余时间，归零就发系统通知。
 * 只在 App 进程存活期间有效（前台/后台都行），杀掉进程就停。
 */
final class PgWatch {

    private PgWatch() { }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static String watchingId = "";
    private static int ticks;

    static void start(final Context ctx, final String goodsId, final String label) {
        if (goodsId == null || goodsId.isEmpty()) return;
        if (goodsId.equals(watchingId)) return;
        watchingId = goodsId;
        ticks = 0;
        RunLog.i("pg watch start " + goodsId);
        poll(ctx.getApplicationContext(), goodsId, label);
    }

    private static void poll(final Context ctx, final String goodsId, final String label) {
        if (!goodsId.equals(watchingId)) return;
        if (ticks++ > 150) { watchingId = ""; return; }

        new Thread(new Runnable() {
            @Override
            public void run() {
                JSONObject r = PgWash.detailOnly(ctx, goodsId);
                final boolean ok = r.optBoolean("ok", false);
                final String status = r.optString("status", "");
                final int remain = r.optInt("remain", 0);
                RunLog.i("pg watch " + goodsId + " status=" + status + " remain=" + remain);
                if (!ok) {
                    H.postDelayed(new Runnable() {
                        @Override public void run() { poll(ctx, goodsId, label); }
                    }, 60000);
                    return;
                }
                if ("running".equals(status) && remain > 0) {
                    H.postDelayed(new Runnable() {
                        @Override public void run() { poll(ctx, goodsId, label); }
                    }, 60000);
                    return;
                }
                // 从「使用中」变成空闲/其他 → 洗完了
                watchingId = "";
                Notifier.show(ctx, "洗衣完成", (label == null || label.isEmpty() ? "洗衣机" : label)
                        + " 已经洗好了，记得去取衣服");
                try {
                    MainActivity.postJs("window.__pgWashDone&&window.__pgWashDone("
                            + JSONObject.quote(label == null ? "" : label) + ")");
                } catch (Throwable ignored) { }
            }
        }).start();
    }
}
