package com.marcador.baloncesto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Marcador de baloncesto: hasta 6 tiempos, y al finalizar genera un PDF
 * con el marcador al final de cada tiempo.
 */
public class MainActivity extends Activity {

    static final int MAX = 6;
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int BG = 0xFF0F1720, CARD = 0xFF1B2735, ORANGE = 0xFFFF7A1A,
            WHITE = 0xFFFFFFFF, GREY = 0xFF9FB0C3, DARK_BTN = 0xFF2C3E50;

    // Puntos anotados en cada tiempo
    final int[] home = new int[MAX];
    final int[] away = new int[MAX];
    int current = 0;      // tiempo actual (0..5)
    int maxReached = 0;   // ultimo tiempo alcanzado
    final ArrayDeque<int[]> undo = new ArrayDeque<>();

    EditText etHome, etAway;
    TextView tvPeriod, tvHomeScore, tvAwayScore, tvHomePer, tvAwayPer, tvSummary;
    Button btnPrev, btnNext;
    SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        prefs = getSharedPreferences("marcador", MODE_PRIVATE);
        setContentView(buildUi());
        load();
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    // ------------------------------------------------------------ UI

    View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(16));
        sv.addView(root, new ViewGroup.LayoutParams(MATCH, WRAP));

        TextView title = tv("MARCADOR BALONCESTO", 18, ORANGE, true);
        root.addView(title, lp(MATCH, WRAP, 0, 0, 0, 0, dp(10)));

        // Selector de tiempo
        LinearLayout periodRow = new LinearLayout(this);
        periodRow.setOrientation(LinearLayout.HORIZONTAL);
        periodRow.setGravity(Gravity.CENTER_VERTICAL);
        btnPrev = btn("◀", DARK_BTN, v -> {
            if (current > 0) { current--; refresh(); }
        });
        btnNext = btn("▶", DARK_BTN, v -> {
            if (current < MAX - 1) {
                current++;
                if (current > maxReached) maxReached = current;
                refresh();
            }
        });
        tvPeriod = tv("", 22, WHITE, true);
        periodRow.addView(btnPrev, lp(dp(64), dp(48), 0, 0, 0, 0, 0));
        periodRow.addView(tvPeriod, lp(0, WRAP, 1, 0, 0, 0, 0));
        periodRow.addView(btnNext, lp(dp(64), dp(48), 0, 0, 0, 0, 0));
        root.addView(periodRow, lp(MATCH, WRAP, 0, 0, 0, 0, dp(10)));

        // Equipos
        LinearLayout teams = new LinearLayout(this);
        teams.setOrientation(LinearLayout.HORIZONTAL);
        teams.setBaselineAligned(false);
        teams.addView(teamPanel(true), lp(0, WRAP, 1, 0, 0, dp(6), 0));
        teams.addView(teamPanel(false), lp(0, WRAP, 1, dp(6), 0, 0, 0));
        root.addView(teams, lp(MATCH, WRAP, 0, 0, 0, 0, dp(12)));

        // Acciones
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button btnUndo = btn("Deshacer", DARK_BTN, v -> undoLast());
        Button btnNew = btn("Nuevo partido", DARK_BTN, v -> confirmNew());
        actions.addView(btnUndo, lp(0, dp(48), 1, 0, 0, dp(6), 0));
        actions.addView(btnNew, lp(0, dp(48), 1, dp(6), 0, 0, 0));
        root.addView(actions, lp(MATCH, WRAP, 0, 0, 0, 0, dp(10)));

        Button btnFinish = btn("Finalizar y generar PDF", ORANGE, v -> generatePdfAndAsk());
        root.addView(btnFinish, lp(MATCH, dp(56), 0, 0, 0, 0, dp(12)));

        // Resumen por tiempos
        tvSummary = tv("", 15, WHITE, false);
        tvSummary.setTypeface(Typeface.MONOSPACE);
        tvSummary.setGravity(Gravity.START);
        tvSummary.setPadding(dp(14), dp(10), dp(14), dp(10));
        tvSummary.setBackground(rounded(CARD, 12));
        root.addView(tvSummary, lp(MATCH, WRAP, 0, 0, 0, 0, 0));

        return sv;
    }

    LinearLayout teamPanel(final boolean isHome) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setGravity(Gravity.CENTER_HORIZONTAL);
        p.setPadding(dp(8), dp(8), dp(8), dp(10));
        p.setBackground(rounded(CARD, 16));

        EditText et = new EditText(this);
        et.setText(isHome ? "Local" : "Visitante");
        et.setTextColor(WHITE);
        et.setTextSize(18);
        et.setGravity(Gravity.CENTER);
        et.setSingleLine(true);
        et.setSelectAllOnFocus(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        p.addView(et, lp(MATCH, WRAP, 0, 0, 0, 0, 0));

        TextView score = tv("0", 72, ORANGE, true);
        p.addView(score, lp(MATCH, WRAP, 0, 0, 0, 0, 0));

        TextView per = tv("Este tiempo: 0", 14, GREY, false);
        p.addView(per, lp(MATCH, WRAP, 0, 0, 0, 0, dp(8)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int pts = 1; pts <= 3; pts++) {
            final int d = pts;
            Button bt = btn("+" + pts, ORANGE, v -> add(isHome, d));
            bt.setTextSize(20);
            row.addView(bt, lp(0, dp(56), 1, dp(2), 0, dp(2), 0));
        }
        p.addView(row, lp(MATCH, WRAP, 0, 0, 0, 0, dp(6)));

        Button minus = btn("-1", DARK_BTN, v -> add(isHome, -1));
        p.addView(minus, lp(MATCH, dp(44), 0, dp(2), 0, dp(2), 0));

        if (isHome) { etHome = et; tvHomeScore = score; tvHomePer = per; }
        else { etAway = et; tvAwayScore = score; tvAwayPer = per; }
        return p;
    }

    // ------------------------------------------------------------ Logica

    void add(boolean isHome, int delta) {
        int[] arr = isHome ? home : away;
        if (arr[current] + delta < 0) return;
        arr[current] += delta;
        undo.push(new int[]{isHome ? 1 : 0, delta, current});
        refresh();
    }

    void undoLast() {
        if (undo.isEmpty()) {
            Toast.makeText(this, "No hay nada que deshacer", Toast.LENGTH_SHORT).show();
            return;
        }
        int[] a = undo.pop();
        int[] arr = a[0] == 1 ? home : away;
        arr[a[2]] -= a[1];
        refresh();
    }

    void confirmNew() {
        new AlertDialog.Builder(this)
                .setTitle("Nuevo partido")
                .setMessage("Se pondran a cero todos los marcadores. ¿Continuar?")
                .setPositiveButton("Si, empezar", (d, w) -> resetGame())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    void resetGame() {
        for (int i = 0; i < MAX; i++) { home[i] = 0; away[i] = 0; }
        current = 0;
        maxReached = 0;
        undo.clear();
        refresh();
    }

    static int sum(int[] a) {
        int s = 0;
        for (int v : a) s += v;
        return s;
    }

    void refresh() {
        tvPeriod.setText("TIEMPO " + (current + 1) + " de " + MAX);
        tvHomeScore.setText(String.valueOf(sum(home)));
        tvAwayScore.setText(String.valueOf(sum(away)));
        tvHomePer.setText("Este tiempo: " + home[current]);
        tvAwayPer.setText("Este tiempo: " + away[current]);
        btnPrev.setEnabled(current > 0);
        btnPrev.setAlpha(current > 0 ? 1f : 0.35f);
        btnNext.setEnabled(current < MAX - 1);
        btnNext.setAlpha(current < MAX - 1 ? 1f : 0.35f);

        StringBuilder sb = new StringBuilder("Marcador al final de cada tiempo\n");
        int h = 0, a = 0;
        for (int i = 0; i <= maxReached; i++) {
            h += home[i];
            a += away[i];
            sb.append(String.format(Locale.getDefault(), "T%d:  %d - %d%s\n",
                    i + 1, h, a, i == current ? "   ◀ actual" : ""));
        }
        tvSummary.setText(sb.toString().trim());
    }

    // ------------------------------------------------------------ Persistencia

    void save() {
        prefs.edit()
                .putString("home", join(home))
                .putString("away", join(away))
                .putInt("cur", current)
                .putInt("max", maxReached)
                .putString("hn", etHome.getText().toString())
                .putString("an", etAway.getText().toString())
                .apply();
    }

    void load() {
        parse(prefs.getString("home", ""), home);
        parse(prefs.getString("away", ""), away);
        current = Math.max(0, Math.min(MAX - 1, prefs.getInt("cur", 0)));
        maxReached = Math.max(current, Math.min(MAX - 1, prefs.getInt("max", 0)));
        etHome.setText(prefs.getString("hn", "Local"));
        etAway.setText(prefs.getString("an", "Visitante"));
    }

    static String join(int[] a) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(a[i]);
        }
        return sb.toString();
    }

    static void parse(String s, int[] out) {
        String[] p = s.split(",");
        for (int i = 0; i < out.length && i < p.length; i++) {
            try { out[i] = Integer.parseInt(p[i].trim()); }
            catch (NumberFormatException ignored) { out[i] = 0; }
        }
    }

    // ------------------------------------------------------------ PDF

    void generatePdfAndAsk() {
        try {
            final Uri uri = savePdf();
            new AlertDialog.Builder(this)
                    .setTitle("PDF generado")
                    .setMessage("Se ha guardado en la carpeta Descargas.")
                    .setPositiveButton("Compartir", (d, w) -> {
                        Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType("application/pdf");
                        i.putExtra(Intent.EXTRA_STREAM, uri);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(i, "Compartir marcador"));
                    })
                    .setNeutralButton("Abrir", (d, w) -> {
                        Intent i = new Intent(Intent.ACTION_VIEW);
                        i.setDataAndType(uri, "application/pdf");
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(i); }
                        catch (ActivityNotFoundException e) {
                            Toast.makeText(this, "No hay visor de PDF instalado", Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "Error al crear el PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    String nameOf(EditText et, String fallback) {
        String s = et.getText().toString().trim();
        return s.isEmpty() ? fallback : s;
    }

    static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, Math.max(1, max - 1)) + "…";
    }

    Uri savePdf() throws Exception {
        String hn = nameOf(etHome, "Local");
        String an = nameOf(etAway, "Visitante");
        int th = sum(home), ta = sum(away);

        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
        Canvas c = page.getCanvas();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Cabecera
        p.setColor(Color.BLACK);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(22);
        c.drawText("Acta de marcador - Baloncesto", 40, 60, p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(12);
        p.setColor(0xFF555555);
        c.drawText(new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date()), 40, 82, p);

        // Resultado final
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Color.BLACK);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(16);
        c.drawText(cut(hn, 22) + "  vs  " + cut(an, 22), 297, 135, p);
        p.setTextSize(44);
        p.setColor(0xFFE8650A);
        c.drawText(th + " - " + ta, 297, 190, p);
        p.setTextSize(14);
        p.setColor(Color.BLACK);
        String winner = th > ta ? "Ganador: " + hn : (ta > th ? "Ganador: " + an : "Empate");
        c.drawText(winner, 297, 215, p);
        p.setTextAlign(Paint.Align.LEFT);

        // Tabla
        float y = 255;
        Paint fill = new Paint();
        fill.setColor(0xFFE8650A);
        c.drawRect(40, y, 555, y + 30, fill);
        p.setColor(Color.WHITE);
        p.setTextSize(12);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText("Tiempo", 50, y + 20, p);
        c.drawText("Pts " + cut(hn, 10), 130, y + 20, p);
        c.drawText("Pts " + cut(an, 10), 260, y + 20, p);
        c.drawText("Marcador al final", 400, y + 20, p);
        y += 30;

        int ch = 0, ca = 0;
        for (int i = 0; i <= maxReached; i++) {
            ch += home[i];
            ca += away[i];
            if (i % 2 == 1) {
                fill.setColor(0xFFF3F3F3);
                c.drawRect(40, y, 555, y + 30, fill);
            }
            p.setColor(Color.BLACK);
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(13);
            c.drawText("Tiempo " + (i + 1), 50, y + 20, p);
            c.drawText(String.valueOf(home[i]), 130, y + 20, p);
            c.drawText(String.valueOf(away[i]), 260, y + 20, p);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(ch + " - " + ca, 400, y + 20, p);
            y += 30;
        }

        // Fila total
        fill.setColor(Color.BLACK);
        c.drawRect(40, y, 555, y + 1.5f, fill);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText("TOTAL", 50, y + 22, p);
        c.drawText(String.valueOf(th), 130, y + 22, p);
        c.drawText(String.valueOf(ta), 260, y + 22, p);
        c.drawText(th + " - " + ta, 400, y + 22, p);

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(10);
        p.setColor(0xFF888888);
        c.drawText("Generado con Marcador Baloncesto", 40, 810, p);

        doc.finishPage(page);

        String fileName = "marcador_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(new Date()) + ".pdf";
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        v.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) { doc.close(); throw new IllegalStateException("No se pudo crear el archivo"); }
        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
            doc.writeTo(os);
        } finally {
            doc.close();
        }
        return uri;
    }

    // ------------------------------------------------------------ Utilidades UI

    int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    TextView tv(String t, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    Button btn(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(WHITE);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setBackground(rounded(color, 12));
        b.setOnClickListener(l);
        return b;
    }

    LinearLayout.LayoutParams lp(int w, int h, float weight, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(l, t, r, b);
        return p;
    }
}
