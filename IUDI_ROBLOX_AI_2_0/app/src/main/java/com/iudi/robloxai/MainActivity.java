package com.iudi.robloxai;

import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String TAG = "IudiMainActivity";
    private static final String MODEL_URL =
        "https://huggingface.co/bartowski/Qwen2.5-Coder-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-Coder-0.5B-Instruct-Q4_K_M.gguf?download=true";
    private static final String MODEL_FILENAME = "qwen2.5-coder-0.5b-q4_k_m.gguf";
    private static final String MODEL_DOWNLOAD_ID = "offline_model_download_id";
    private static final int OVERLAY_REQ = 501;
    private static final long POLL_INTERVAL_MS = 1000;

    private WebView web;
    private android.content.SharedPreferences prefs;
    private DownloadManager downloadManager;
    private File modelFile;
    private long modelDownloadId = -1;
    private volatile boolean offlineModelReady;
    private volatile boolean offlineModelLoading;
    private volatile String offlineModelStatus = "Modelo offline ainda não baixado.";
    private final ExecutorService modelExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("iudi", MODE_PRIVATE);
        downloadManager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        modelFile = getModelFile();
        modelDownloadId = prefs.getLong(MODEL_DOWNLOAD_ID, -1);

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
            @JavascriptInterface public boolean isOfflineModelReady() { return offlineModelReady; }
            @JavascriptInterface public String getOfflineModelStatus() { return offlineModelStatus; }
            @JavascriptInterface public void downloadOfflineModel() { startModelDownload(); }
            @JavascriptInterface public void generateOffline(String requestId, String messagesJson) {
                generateOfflineResponse(requestId, messagesJson);
            }
        }, "AndroidBridge");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/index.html");
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        settings.setOnClickListener(v -> serverDialog());
        floating.setOnClickListener(v -> enableFloating());

        if (modelDownloadId >= 0) {
            offlineModelStatus = "Download do modelo em andamento.";
            pollModelDownload();
        } else if (modelFile.isFile()) {
            offlineModelStatus = "Modelo baixado; iniciando...";
            modelExecutor.execute(this::loadOfflineModel);
        }
    }

    private File getModelFile() {
        File directory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (directory == null) {
            directory = getFilesDir();
        }
        return new File(directory, MODEL_FILENAME);
    }

    private void startModelDownload() {
        if (offlineModelReady) {
            notifyWeb("onOfflineModelReady", offlineModelStatus);
            return;
        }
        if (offlineModelLoading) {
            notifyWeb("onOfflineModelProgress", 100, offlineModelStatus);
            return;
        }
        if (modelDownloadId >= 0) {
            notifyWeb("onOfflineModelProgress", 0, offlineModelStatus);
            return;
        }
        try {
            if (modelFile.getAbsolutePath().startsWith(getFilesDir().getAbsolutePath())) {
                throw new IOException("O armazenamento externo do dispositivo não está disponível.");
            }
            File directory = modelFile.getParentFile();
            if (!directory.isDirectory() && !directory.mkdirs()) {
                throw new IOException("Não foi possível preparar o armazenamento do modelo.");
            }
            StatFs storage = new StatFs(modelFile.getParentFile().getAbsolutePath());
            long requiredBytes = 450L * 1024 * 1024;
            if (storage.getAvailableBytes() < requiredBytes) {
                throw new IOException("Libere pelo menos 450 MB de armazenamento e tente novamente.");
            }

            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(MODEL_URL));
            request.setTitle("Modelo IA offline do IUDI");
            request.setDescription("Baixando o modelo Qwen Coder (~400 MB).");
            request.setMimeType("application/octet-stream");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, MODEL_FILENAME);
            modelDownloadId = downloadManager.enqueue(request);
            prefs.edit().putLong(MODEL_DOWNLOAD_ID, modelDownloadId).apply();
            offlineModelStatus = "Download do modelo iniciado (~400 MB).";
            notifyWeb("onOfflineModelProgress", 0, offlineModelStatus);
            pollModelDownload();
        } catch (Exception e) {
            Log.e(TAG, "Não foi possível iniciar o download do modelo offline.", e);
            offlineModelStatus = "Falha ao iniciar download: " + errorMessage(e);
            notifyWeb("onOfflineModelError", offlineModelStatus);
        }
    }

    private void pollModelDownload() {
        if (modelDownloadId < 0 || isFinishing()) {
            return;
        }
        Cursor cursor = null;
        try {
            cursor = downloadManager.query(new DownloadManager.Query().setFilterById(modelDownloadId));
            if (cursor == null || !cursor.moveToFirst()) {
                throw new IOException("O download do modelo não foi encontrado.");
            }

            int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                clearModelDownload();
                if (!isValidModelFile()) {
                    modelFile.delete();
                    throw new IOException("O arquivo baixado não é um modelo GGUF válido.");
                }
                offlineModelStatus = "Download concluído; carregando modelo...";
                notifyWeb("onOfflineModelProgress", 100, offlineModelStatus);
                modelExecutor.execute(this::loadOfflineModel);
                return;
            }
            if (status == DownloadManager.STATUS_FAILED) {
                int reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                clearModelDownload();
                modelFile.delete();
                throw new IOException("O Android não conseguiu baixar o modelo (código " + reason + ").");
            }

            long downloaded = cursor.getLong(
                cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            long total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            int progress = total > 0 ? (int) (downloaded * 100 / total) : 0;
            offlineModelStatus = total > 0
                ? "Baixando modelo offline: " + progress + "%."
                : "Baixando modelo offline...";
            notifyWeb("onOfflineModelProgress", progress, offlineModelStatus);
        } catch (Exception e) {
            Log.e(TAG, "Falha no download do modelo offline.", e);
            clearModelDownload();
            offlineModelStatus = errorMessage(e);
            notifyWeb("onOfflineModelError", offlineModelStatus);
            return;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        mainHandler.postDelayed(this::pollModelDownload, POLL_INTERVAL_MS);
    }

    private void clearModelDownload() {
        modelDownloadId = -1;
        prefs.edit().remove(MODEL_DOWNLOAD_ID).apply();
    }

    private boolean isValidModelFile() {
        long size = modelFile.isFile() ? modelFile.length() : 0;
        if (size < 250L * 1024 * 1024 || size > 600L * 1024 * 1024) {
            return false;
        }
        byte[] magic = new byte[4];
        try (FileInputStream input = new FileInputStream(modelFile)) {
            return input.read(magic) == 4
                && magic[0] == 'G' && magic[1] == 'G' && magic[2] == 'U' && magic[3] == 'F';
        } catch (IOException e) {
            Log.e(TAG, "Não foi possível validar o arquivo do modelo.", e);
            return false;
        }
    }

    private void loadOfflineModel() {
        offlineModelLoading = true;
        try {
            if (!isValidModelFile()) {
                modelFile.delete();
                throw new IOException("O arquivo do modelo está inválido; baixe novamente.");
            }
            if (!OfflineModelEngine.loadModel(modelFile.getAbsolutePath())) {
                throw new IOException("O modelo não pôde ser carregado neste dispositivo.");
            }
            offlineModelReady = true;
            offlineModelStatus = "Modelo offline pronto.";
            notifyWeb("onOfflineModelReady", offlineModelStatus);
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "Falha ao carregar o modelo offline.", e);
            offlineModelReady = false;
            offlineModelStatus = "Falha ao carregar modelo: " + errorMessage(e);
            notifyWeb("onOfflineModelError", offlineModelStatus);
        } finally {
            offlineModelLoading = false;
        }
    }

    private void generateOfflineResponse(String requestId, String messagesJson) {
        if (!offlineModelReady) {
            notifyWeb("onOfflineAIError", requestId, "Baixe e carregue o modelo offline antes de enviar.");
            return;
        }
        modelExecutor.execute(() -> {
            try {
                String prompt = createModelPrompt(messagesJson);
                String response = OfflineModelEngine.generate(prompt, 512);
                if (response.startsWith("ERROR:")) {
                    throw new IOException(response.substring("ERROR:".length()));
                }
                notifyWeb("onOfflineAIResponse", requestId, response);
            } catch (Exception | LinkageError e) {
                Log.e(TAG, "Falha ao gerar resposta offline.", e);
                notifyWeb("onOfflineAIError", requestId, errorMessage(e));
            }
        });
    }

    private String createModelPrompt(String messagesJson) throws JSONException {
        StringBuilder prompt = new StringBuilder();
        prompt.append("<|im_start|>system\n")
            .append("Você é o IUDI, um assistente offline especializado em Roblox Studio e Luau. ")
            .append("Responda em português, seja direto e gere código Luau válido quando solicitado. ")
            .append("Explique onde instalar cada script (ServerScriptService, StarterPlayerScripts ou outros). ")
            .append("Use blocos ```lua para código e nunca afirme que executou ou testou o código. ")
            .append("Não ajude a explorar vulnerabilidades nem a trapacear em jogos de terceiros.")
            .append("<|im_end|>\n");

        JSONArray messages = new JSONArray(messagesJson);
        int first = Math.max(0, messages.length() - 6);
        for (int i = first; i < messages.length(); i++) {
            JSONObject message = messages.getJSONObject(i);
            String role = message.optString("role", "");
            if (!"user".equals(role) && !"assistant".equals(role)) {
                continue;
            }
            String content = message.optString("content", "");
            if (content.length() > 900) {
                content = content.substring(content.length() - 900);
            }
            prompt.append("<|im_start|>").append(role).append('\n')
                .append(content).append("<|im_end|>\n");
        }
        prompt.append("<|im_start|>assistant\n");
        return prompt.toString();
    }

    private String errorMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
            ? "Erro inesperado. Verifique o armazenamento e tente novamente."
            : message;
    }

    private void notifyWeb(String callback, Object... args) {
        WebView currentWeb = web;
        if (currentWeb == null) {
            return;
        }
        StringBuilder script = new StringBuilder("window.")
            .append(callback).append(" && window.").append(callback).append('(');
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                script.append(',');
            }
            Object arg = args[i];
            if (arg instanceof Number) {
                script.append(arg);
            } else {
                script.append(JSONObject.quote(String.valueOf(arg)));
            }
        }
        script.append(')');
        currentWeb.post(() -> currentWeb.evaluateJavascript(script.toString(), null));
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

    @Override protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        modelExecutor.shutdown();
        super.onDestroy();
    }
}
