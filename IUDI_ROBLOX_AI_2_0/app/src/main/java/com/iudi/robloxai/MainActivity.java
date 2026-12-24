package com.iudi.robloxai;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class MainActivity extends Activity {
    private WebView web;
    private android.content.SharedPreferences prefs;
    private static final int OVERLAY_REQ = 501;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("iudi", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101014);
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(12, 8, 12, 8);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button settings = new Button(this); settings.setText("Servidor IA");
        Button floating = new Button(this); floating.setText("Ativar painel flutuante");
        bar.addView(settings, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(floating, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        web = new WebView(this);
        web.setBackgroundColor(0xFF101014);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true); ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public String getApiBase() { return prefs.getString("api_base", ""); }
        }, "AndroidBridge");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/index.html");
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        settings.setOnClickListener(v -> serverDialog());
        floating.setOnClickListener(v -> enableFloating());
    }

    private void serverDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("https://seu-servidor.com (sem / no final)");
        input.setText(prefs.getString("api_base", ""));
        new AlertDialog.Builder(this).setTitle("Endereço do servidor da IA")
          .setMessage("O ZIP original não inclui um servidor nem chave de IA. Hospede server.js com uma chave protegida e cole aqui o endereço HTTPS.")
          .setView(input)
          .setNegativeButton("Cancelar", null)
          .setNeutralButton("Limpar", (d,w) -> { prefs.edit().remove("api_base").apply(); web.reload(); })
          .setPositiveButton("Salvar", (d,w) -> {
              String url = input.getText().toString().trim().replaceAll("/+$", "");
              prefs.edit().putString("api_base", url).apply();
              web.reload();
          }).show();
    }

    private void enableFloating() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
            startActivityForResult(i, OVERLAY_REQ);
            Toast.makeText(this, "Ative 'Permitir sobreposição' para o IUDI.", Toast.LENGTH_LONG).show();
            return;
        }
        startService(new Intent(this, FloatingService.class));
        Toast.makeText(this, "Painel flutuante ativado.", Toast.LENGTH_SHORT).show();
    }
    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == OVERLAY_REQ && (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this))) {
            startService(new Intent(this, FloatingService.class));
        }
    }
    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
