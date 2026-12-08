package com.soundbeat.player;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Build;
import android.util.Log;
import android.util.SizeF;
import android.widget.RemoteViews;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One design, three sizes. On Android 12+ the home screen picks the layout that fits the current widget size
 * (resize it and it switches): compact = cover with a blurred fade + buttons, wide = cover left + text/buttons,
 * large = big cover fading into blur with centred text and buttons.
 */
public class SBWidget extends AppWidgetProvider {
    static final String TAG = "SBWidget";
    public static class S extends SBWidget {}
    public static class M extends SBWidget {}
    public static class L extends SBWidget {}

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    static PendingIntent act(Context c, String a, int code) {
        // Activity (not broadcast): works even after Android killed the app, see WidgetActionActivity.
        Intent i = new Intent(c, WidgetActionActivity.class).setAction("sb.widget." + a).putExtra("a", a);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static Bitmap square(Bitmap b, int size) {
        int s = Math.min(b.getWidth(), b.getHeight());
        Rect src = new Rect((b.getWidth() - s) / 2, (b.getHeight() - s) / 2, (b.getWidth() + s) / 2, (b.getHeight() + s) / 2);
        Bitmap o = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        new Canvas(o).drawBitmap(b, src, new Rect(0, 0, size, size), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        return o;
    }

    static Bitmap round(Bitmap b, float k) {
        Bitmap o = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        float r = Math.min(b.getWidth(), b.getHeight()) * k;
        new Canvas(o).drawRoundRect(new RectF(0, 0, b.getWidth(), b.getHeight()), r, r, p);
        return o;
    }

    static Bitmap placeholder(int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, size, size, 0xFF3A1D6E, 0xFF14101F, Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, size, size, p);
        return b;
    }

    /** Cheap blur: shrink then stretch back with bilinear filtering. */
    static Bitmap blur(Bitmap sq, int size) {
        int n = Math.max(8, size / 20);
        Bitmap s = Bitmap.createScaledBitmap(sq, n, n, true);
        return Bitmap.createScaledBitmap(s, size, size, true).copy(Bitmap.Config.ARGB_8888, true);
    }

    /** Sharp cover on top that melts into a blurred copy of itself, plus a soft dark base for the text. */
    static Bitmap card(Bitmap art, int size) {
        if (art == null) art = placeholder(size);
        Bitmap sq = square(art, size);
        Bitmap out = sq.copy(Bitmap.Config.ARGB_8888, true);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Shader mask = new LinearGradient(0, size * .38f, 0, size * .72f, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);
        p.setShader(new ComposeShader(new BitmapShader(blur(sq, size), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP), mask, PorterDuff.Mode.DST_IN));
        cv.drawRect(0, size * .38f, size, size, p);
        Paint d = new Paint();
        d.setShader(new LinearGradient(0, size * .5f, 0, size, 0x00000000, 0xA8000000, Shader.TileMode.CLAMP));
        cv.drawRect(0, size * .5f, size, size, d);
        return out;
    }

    /** Dark blurred cover used as the background of the wide layout. */
    static Bitmap soft(Bitmap art, int size) {
        Bitmap o = blur(square(art == null ? placeholder(size) : art, size), size);
        new Canvas(o).drawColor(0x99000000);
        return o;
    }

    static RemoteViews build(Context c, int layout, int kind, Bitmap bmp, String t, String a, boolean pl, boolean has, PendingIntent open, boolean withArt) {
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        if (withArt) {
            try {
                if (kind == 1) {
                    v.setImageViewBitmap(R.id.w_art, soft(bmp, 200));
                    v.setImageViewBitmap(R.id.w_cov, round(square(bmp == null ? placeholder(200) : bmp, 220), .16f));
                } else {
                    v.setImageViewBitmap(R.id.w_art, card(bmp, kind == 0 ? 300 : 360));
                }
            } catch (Throwable e) {
                Log.w(TAG, "widget art failed, buttons still work", e);
            }
        }
        v.setImageViewResource(R.id.w_pp, pl ? R.drawable.sb_ic_pause : R.drawable.sb_ic_play);
        if (open != null) v.setOnClickPendingIntent(R.id.w_root, open);
        v.setOnClickPendingIntent(R.id.w_pp, has ? act(c, pl ? "pause" : "play", pl ? 11 : 14) : open);
        v.setOnClickPendingIntent(R.id.w_prev, act(c, "prev", 12));
        v.setOnClickPendingIntent(R.id.w_next, act(c, "next", 13));
        v.setTextViewText(R.id.w_title, has ? t : "Sound Beat");
        if (kind != 0) v.setTextViewText(R.id.w_artist, has ? a : "");
        return v;
    }

    /** Full design first; if anything in the picture code throws, the same layout with only text + working buttons. */
    static RemoteViews safe(Context c, int layout, int kind, Bitmap bmp, String t, String a, boolean pl, boolean has, PendingIntent open) {
        try {
            return build(c, layout, kind, bmp, t, a, pl, has, open, true);
        } catch (Throwable e) {
            Log.w(TAG, "widget build failed, using plain layout", e);
            return build(c, layout, kind, null, t, a, pl, has, open, false);
        }
    }

    public static void refresh(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            SharedPreferences p = c.getSharedPreferences("sb_widget", 0);
            String t = p.getString("t", ""), a = p.getString("a", ""), art = p.getString("art", "");
            boolean pl = p.getBoolean("pl", false), has = !t.isEmpty();
            Bitmap bmp = null;
            try { bmp = art.isEmpty() ? null : BitmapFactory.decodeFile(art); } catch (Throwable ignored) {}
            PendingIntent open = null;
            try {
                Intent li = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
                open = li == null ? null : PendingIntent.getActivity(c, 0, li, PendingIntent.FLAG_IMMUTABLE);
            } catch (Throwable ignored) {}
            Class<?>[] ks = { S.class, M.class, L.class };
            for (Class<?> k : ks) {
                try {
                    int[] ids = m.getAppWidgetIds(new ComponentName(c, k));
                    if (ids.length == 0) continue;
                    RemoteViews small = safe(c, R.layout.sb_widget_s, 0, bmp, t, a, pl, has, open);
                    RemoteViews wide = safe(c, R.layout.sb_widget_m, 1, bmp, t, a, pl, has, open);
                    RemoteViews large = safe(c, R.layout.sb_widget_l, 2, bmp, t, a, pl, has, open);
                    RemoteViews single = k == M.class ? wide : (k == L.class ? large : small);
                    RemoteViews v = single;
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            Map<SizeF, RemoteViews> map = new LinkedHashMap<>();
                            map.put(new SizeF(110f, 110f), small);
                            map.put(new SizeF(250f, 110f), wide);
                            map.put(new SizeF(250f, 200f), large);
                            v = new RemoteViews(map);
                        } catch (Throwable e) { Log.w(TAG, "responsive widget failed, single layout", e); v = single; }
                    }
                    try {
                        m.updateAppWidget(ids, v);
                    } catch (Throwable e) {
                        // e.g. too many bitmap bytes: retry without any picture so the buttons at least work
                        Log.w(TAG, "updateAppWidget failed, retrying without art", e);
                        RemoteViews plain = build(c, k == M.class ? R.layout.sb_widget_m : (k == L.class ? R.layout.sb_widget_l : R.layout.sb_widget_s),
                            k == M.class ? 1 : (k == L.class ? 2 : 0), null, t, a, pl, has, open, false);
                        m.updateAppWidget(ids, plain);
                    }
                } catch (Throwable e) { Log.w(TAG, "widget refresh failed for " + k.getSimpleName(), e); }
            }
        } catch (Throwable e) { Log.w(TAG, "widget refresh failed", e); }
    }
}
