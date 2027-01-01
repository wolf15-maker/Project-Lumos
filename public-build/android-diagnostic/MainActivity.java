package org.projectlumos.diagnostic.rust013;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int GOLD = Color.rgb(231, 191, 106);
    private static final int BG = Color.rgb(13, 23, 36);
    private static final int CARD = Color.rgb(26, 40, 55);
    private static final int MUTED = Color.rgb(172, 188, 203);
    private TextView status, output;
    private Button run, copy;
    private String result = "";
    private static synchronized native String nativeRun();

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
    private TextView line(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private void add(LinearLayout p, android.view.View v, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(top);
        p.addView(v, lp);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(24) + bars.left, dp(24) + bars.top, dp(24) + bars.right, dp(24) + bars.bottom);
            return insets;
        });
        scroll.addView(root);
        add(root, line("PROJECT LUMOS", 15, GOLD, true), 0);
        add(root, line("Diagnóstico Rust013", 29, Color.WHITE, true), 12);
        add(root, line("Teste independente da política nativa. Não executa jogos nem altera o Lumos instalado.", 16, MUTED, false), 8);
        add(root, line("Android " + Build.VERSION.RELEASE + "  •  " + Build.SUPPORTED_ABIS[0], 14, MUTED, false), 14);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(CARD, 16));
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        status = line("Pronto para testar", 19, Color.WHITE, true);
        add(panel, status, 0);
        output = line("O relatório aparecerá aqui.", 14, Color.WHITE, false);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextIsSelectable(true);
        add(panel, output, 14);
        add(root, panel, 22);
        run = new Button(this);
        run.setText("Executar teste Rust013");
        run.setAllCaps(false);
        run.setTextColor(BG);
        run.setBackground(shape(GOLD, 12));
        run.setOnClickListener(v -> execute());
        add(root, run, 16);
        copy = new Button(this);
        copy.setText("Copiar relatório");
        copy.setAllCaps(false);
        copy.setEnabled(false);
        copy.setTextColor(Color.WHITE);
        copy.setBackground(shape(CARD, 12));
        copy.setOnClickListener(v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Lumos Rust013", result));
        });
        add(root, copy, 10);
        setContentView(scroll);
        root.requestApplyInsets();
    }
    private void execute() {
        run.setEnabled(false);
        copy.setEnabled(false);
        status.setText("Executando...");
        status.setTextColor(GOLD);
        output.setText("Validando biblioteca, ABI e decisões com amostras sintéticas.");
        new Thread(() -> {
            String text;
            try {
                System.loadLibrary("lumos007_policy");
                System.loadLibrary("lumos_diag013");
                text = nativeRun();
                if (text == null) text = "FAIL: resposta nativa vazia";
            } catch (Throwable e) {
                text = "FAIL: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            final String report = text;
            Log.i("LumosDiag013", report);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                result = report;
                boolean ok = report.startsWith("LUMOS013_ANDROID_DIAG_PASS");
                status.setText(ok ? "Teste aprovado" : "Falha no diagnóstico");
                status.setTextColor(ok ? Color.rgb(130, 224, 174) : Color.rgb(255, 155, 147));
                output.setText(report);
                run.setEnabled(true);
                copy.setEnabled(true);
            });
        }, "lumos013-diag").start();
    }
}
