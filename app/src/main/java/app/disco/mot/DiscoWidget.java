package app.disco.mot;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.RemoteViews;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Random;

/** Le widget : un bout de papier déchiré avec le mot du jour, ou le récap de la semaine le week-end. */
public class DiscoWidget extends AppWidgetProvider {
    static final String REFRESH = "app.disco.mot.REFRESH";
    private static final int INK = 0xFF0C0C0C;
    private static JSONArray words;
    private static Typeface dela;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) draw(ctx, mgr, id);
        scheduleMidnight(ctx);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        draw(ctx, mgr, id);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        String a = intent.getAction();
        if (REFRESH.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            for (int id : mgr.getAppWidgetIds(new ComponentName(ctx, DiscoWidget.class))) draw(ctx, mgr, id);
            scheduleMidnight(ctx);
        }
    }

    /** Réveille le widget juste après minuit pour changer de mot. */
    private static void scheduleMidnight(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000;
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 0,
                new Intent(ctx, DiscoWidget.class).setAction(REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.set(AlarmManager.RTC, next, pi);
    }

    private static void draw(Context ctx, AppWidgetManager mgr, int id) {
        Bundle o = mgr.getAppWidgetOptions(id);
        int wdp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int hdp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (wdp <= 0) wdp = 250;
        if (hdp <= 0) hdp = 110;
        float s = ctx.getResources().getDisplayMetrics().density;
        float w = wdp * s, h = hdp * s;
        if (w * h > 1_000_000f) { float f = (float) Math.sqrt(1_000_000f / (w * h)); s *= f; w *= f; h *= f; }

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        try {
            rv.setImageViewBitmap(R.id.img, render(ctx, Math.round(w), Math.round(h), s));
        } catch (Exception e) {
            // en cas de souci, on laisse le widget vide plutôt que de planter
        }
        PendingIntent open = PendingIntent.getActivity(ctx, 0, new Intent(ctx, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.root, open);
        mgr.updateAppWidget(id, rv);
    }

    private static JSONArray words(Context ctx) throws Exception {
        if (words == null) {
            try (InputStream in = ctx.getAssets().open("words.json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                words = new JSONArray(out.toString(StandardCharsets.UTF_8.name()));
            }
        }
        return words;
    }

    private static Typeface dela(Context ctx) {
        if (dela == null) {
            try { dela = Typeface.createFromAsset(ctx.getAssets(), "dela.ttf"); }
            catch (Exception e) { dela = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); }
        }
        return dela;
    }

    static Bitmap render(Context ctx, int W, int H, float s) throws Exception {
        JSONArray all = words(ctx);
        int L = all.length();
        LocalDate today = LocalDate.now();
        long day = today.toEpochDay();
        long m = day - 4;                       // le 5 janvier 1970 était un lundi
        long wk = Math.floorDiv(m, 7);
        int dow = (int) (m - wk * 7);           // 0 = lundi … 6 = dimanche
        boolean weekend = dow > 4;

        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float pad = 10 * s;
        float left = pad, top = pad + 4 * s, right = W - pad, bottom = H - pad - 4 * s;

        // bout de papier déchiré : bords irréguliers différents chaque jour
        Random rnd = new Random(day * 31 + 7);
        Path paper = new Path();
        int n = 26;
        for (int i = 0; i <= n; i++) {
            float x = left + (right - left) * i / n;
            float y = top + rnd.nextFloat() * 6 * s + (i % 2 == 1 ? 3 * s : 0);
            if (i == 0) paper.moveTo(x, y); else paper.lineTo(x, y);
        }
        for (int i = n; i >= 0; i--) {
            float x = left + (right - left) * i / n;
            float y = bottom - rnd.nextFloat() * 7 * s - (i % 2 == 1 ? 3 * s : 0);
            paper.lineTo(x, y);
        }
        paper.close();

        c.save();
        c.rotate(-1f, W / 2f, H / 2f);
        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG);
        pp.setColor(0xFFFFFFFF);
        pp.setShadowLayer(8 * s, 0, 4 * s, 0x88000000);
        c.drawPath(paper, pp);

        // morceau de scotch
        c.save();
        c.rotate(3f, W / 2f, top);
        Paint tape = new Paint(Paint.ANTI_ALIAS_FLAG);
        tape.setColor(0xD9EDEDED);
        RectF tr = new RectF(W / 2f - 36 * s, top - 8 * s, W / 2f + 36 * s, top + 10 * s);
        c.drawRect(tr, tape);
        tape.setStyle(Paint.Style.STROKE);
        tape.setStrokeWidth(Math.max(1, s * 0.6f));
        tape.setColor(0x22000000);
        c.drawRect(tr, tape);
        c.restore();

        float x0 = left + 18 * s, aw = (right - left) - 36 * s;
        float y = top + 18 * s, yMax = bottom - 14 * s;

        Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
        Typeface body = Typeface.create("sans-serif", Typeface.NORMAL);
        TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(INK);
        label.setTypeface(bold);
        label.setTextSize(11 * s);

        if (!weekend) {
            JSONArray w = all.getJSONArray((int) Math.floorMod(wk * 5 + dow, (long) L));
            String date = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH));
            String head = TextUtils.ellipsize(date + "  ·  " + w.getString(1), label, aw, TextUtils.TruncateAt.END).toString();
            c.drawText(head, x0, y + 11 * s, label);
            y += 11 * s + 10 * s;

            // le mot : lettres massives, contour noir et ombre décalée
            String word = w.getString(0).toUpperCase(Locale.FRENCH);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(dela(ctx));
            float size = Math.min(34 * s, H * 0.26f);
            p.setTextSize(size);
            while (p.measureText(word) > aw - size * 0.12f && size > 12 * s) {
                size -= s;
                p.setTextSize(size);
            }
            float base = y + size * 0.9f;
            outlined(c, word, x0, base, p, size);
            y = base + size * 0.3f + 6 * s;

            // la définition, coupée proprement si la place manque
            TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(INK);
            tp.setTypeface(body);
            tp.setTextSize(13 * s);
            drawBlock(c, w.getString(2), tp, x0, y, aw, yMax);
        } else {
            // même graphisme que le récap de l'appli
            LocalDate mon = today.minusDays(dow);
            DateTimeFormatter fr = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH);
            float availH = yMax - y;

            // pastille noire « 5 », dates et étiquette « récap du week-end »
            float bd = Math.max(22 * s, Math.min(40 * s, availH * 0.16f));
            c.save();
            c.rotate(-8f, x0 + bd / 2f, y + bd / 2f);
            Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
            badge.setColor(INK);
            c.drawCircle(x0 + bd / 2f, y + bd / 2f, bd / 2f, badge);
            badge.setColor(0xFFFFFFFF);
            badge.setTypeface(dela(ctx));
            badge.setTextSize(bd * 0.46f);
            badge.setTextAlign(Paint.Align.CENTER);
            c.drawText("5", x0 + bd / 2f, y + bd / 2f + bd * 0.17f, badge);
            c.restore();

            float tx = x0 + bd + 10 * s, tw = aw - bd - 10 * s;
            label.setTextSize(Math.min(11 * s, bd * 0.32f));
            String range = "du " + mon.format(fr) + " au " + mon.plusDays(4).format(fr);
            c.drawText(TextUtils.ellipsize(range, label, tw, TextUtils.TruncateAt.END).toString(), tx, y + bd * 0.4f, label);
            TextPaint pill = new TextPaint(label);
            pill.setTextSize(Math.min(10 * s, bd * 0.28f));
            String pt = "récap du week-end";
            float pw = pill.measureText(pt), ph = pill.getTextSize() * 1.5f, py = y + bd * 0.52f;
            Paint pb = new Paint(Paint.ANTI_ALIAS_FLAG);
            pb.setStyle(Paint.Style.STROKE);
            pb.setColor(INK);
            pb.setStrokeWidth(1.6f * s);
            c.drawRoundRect(new RectF(tx, py, tx + pw + 12 * s, py + ph), ph / 2f, ph / 2f, pb);
            c.drawText(pt, tx + 6 * s, py + ph * 0.7f, pill);
            y += bd + 8 * s;

            // titre en lettres massives, contour noir et ombre
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(dela(ctx));
            String title = "LES MOTS DE LA SEMAINE";
            float ts = Math.min(24 * s, availH * 0.1f);
            tp.setTextSize(ts);
            while (tp.measureText(title) > aw - ts * 0.12f && ts > 9 * s) { ts -= 0.5f * s; tp.setTextSize(ts); }
            float tb = y + ts * 0.9f;
            outlined(c, title, x0, tb, tp, ts);
            y = tb + ts * 0.3f + 8 * s;

            // les 5 lignes : jour, mot, définition, séparées par un trait noir
            float rowH = (yMax - y) / 5f;
            float size = Math.max(8 * s, Math.min(15 * s, rowH * 0.42f));
            boolean stacked = rowH >= size * 2.5f;
            Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG);
            wp.setTypeface(dela(ctx));
            wp.setColor(INK);
            wp.setTextSize(size);
            TextPaint dp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            dp.setTypeface(body);
            dp.setColor(INK);
            dp.setTextSize(Math.max(8 * s, size * 0.82f));
            TextPaint dayP = new TextPaint(label);
            dayP.setTextSize(Math.max(7.5f * s, size * 0.62f));
            float col = dayP.measureText("MER.") + 10 * s;
            Paint rule = new Paint();
            rule.setColor(INK);
            rule.setStrokeWidth(Math.max(1, 2f * s));
            float cw = aw - col;

            for (int i = 0; i < 5; i++) {
                JSONArray e = all.getJSONArray((int) Math.floorMod(wk * 5 + i, (long) L));
                String word = TextUtils.ellipsize(e.getString(0).toUpperCase(Locale.FRENCH), new TextPaint(wp), cw, TextUtils.TruncateAt.END).toString();
                String dayName = mon.plusDays(i).format(DateTimeFormatter.ofPattern("EEE", Locale.FRENCH)).toUpperCase(Locale.FRENCH);
                float rt = y + i * rowH;
                c.drawLine(x0, rt, x0 + aw, rt, rule);
                if (stacked) {
                    float base = rt + 5 * s + size;
                    c.drawText(dayName, x0, base, dayP);
                    c.drawText(word, x0 + col, base, wp);
                    float dy = base + size * 0.3f;
                    drawBlock(c, e.getString(2), dp, x0 + col, dy, cw, rt + rowH - 2 * s);
                } else {
                    float base = rt + rowH / 2f + size * 0.35f;
                    c.drawText(dayName, x0, base, dayP);
                    float ww = wp.measureText(word);
                    c.drawText(word, x0 + col, base, wp);
                    float rest = cw - ww - 8 * s;
                    if (rest > 20 * s) {
                        String d = TextUtils.ellipsize(e.getString(2), dp, rest, TextUtils.TruncateAt.END).toString();
                        c.drawText(d, x0 + col + ww + 8 * s, base, dp);
                    }
                }
            }
        }
        c.restore();
        return bmp;
    }

    /** Lettres blanches, contour noir et ombre noire décalée, comme dans l'appli. */
    private static void outlined(Canvas c, String t, float x, float base, Paint p, float size) {
        float off = size * 0.09f;
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(size * 0.08f);
        p.setColor(INK);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        c.drawText(t, x + off, base + off, p);
        p.setStyle(Paint.Style.STROKE);
        c.drawText(t, x, base, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawText(t, x, base, p);
    }

    private static void drawBlock(Canvas c, String text, TextPaint tp, float x, float y, float width, float yMax) {
        float lineH = tp.getFontSpacing() * 1.12f;
        int lines = Math.max(1, (int) Math.floor((yMax - y) / lineH));
        StaticLayout lay = StaticLayout.Builder.obtain(text, 0, text.length(), tp, (int) width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0, 1.12f)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        c.save();
        c.translate(x, y);
        lay.draw(c);
        c.restore();
    }
}
