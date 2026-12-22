package es.marcadorvoley.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La app es la misma web del marcador (index.html, copiada dentro del APK) metida en un WebView.
 * Lo que añade la parte nativa:
 *  - Los botones de volumen (lo que manda el mando Bluetooth de cámara) se cogen aquí, antes que
 *    el sistema, y se pasan a la web. Chrome no deja hacer esto a una web normal.
 *  - Los vídeos se guardan directamente en la galería, en Películas/Voley/&lt;partido&gt;/.
 *  - Órdenes por voz por el auricular Bluetooth (VoiceControl).
 *  - Pantalla siempre encendida con la cámara abierta, pantalla completa y permisos de cámara/micro.
 */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final String START = "https://" + HOST + "/assets/www/index.html";
    private static final int REQ_PERMS = 1;

    private WebView web;
    private WebViewAssetLoader assets;
    private PermissionRequest pendingWebPerm;
    private VoiceControl voice;
    /** Lo que pide la web; con la app en segundo plano la voz se apaga igualmente. */
    private String voiceMode = "off";
    private boolean started = false;

    /** true cuando la cámara de la app está abierta y el mando no está desactivado. */
    private volatile boolean btActive = false;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        web.setBackgroundColor(0xFF0B1020);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);

        voice = new VoiceControl(this, m ->
                web.evaluateJavascript("window.voleyVoice&&window.voleyVoice(" + m + ")", null));
        web.addJavascriptInterface(new Bridge(), "VoleyApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return assets.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> handleWebPermission(request));
            }
        });

        // El partido se guarda en la propia web (localStorage), así que siempre se carga desde el principio.
        web.loadUrl(START);
        immersive();
    }

    // ---------- Mando Bluetooth: botones de volumen ----------

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean volume = k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN;
        if (btActive && volume) {
            // Se consumen la pulsación y la suelta para que no cambie el volumen ni salga la barra.
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                web.evaluateJavascript("window.voleyBT&&window.voleyBT()", null);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("!!(window.voleyBack&&window.voleyBack())", handled -> {
            if (!"true".equals(handled)) moveTaskToBack(true);
        });
    }

    // ---------- Permisos de cámara y micrófono ----------

    private void handleWebPermission(PermissionRequest request) {
        List<String> need = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) need.add(Manifest.permission.CAMERA);
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) need.add(Manifest.permission.RECORD_AUDIO);
        }
        List<String> missing = new ArrayList<>();
        for (String p : need) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        if (missing.isEmpty()) {
            grantAllowed(request);
            return;
        }
        if (pendingWebPerm != null) pendingWebPerm.deny();
        pendingWebPerm = request;
        requestPermissions(missing.toArray(new String[0]), REQ_PERMS);
    }

    private void grantAllowed(PermissionRequest request) {
        List<String> ok = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)
                    && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) ok.add(r);
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)
                    && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ok.add(r);
        }
        if (ok.isEmpty()) request.deny();
        else request.grant(ok.toArray(new String[0]));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_PERMS && pendingWebPerm != null) {
            grantAllowed(pendingWebPerm);
            pendingWebPerm = null;
        }
    }

    // ---------- Pantalla completa ----------

    @SuppressWarnings("deprecation")
    private void immersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        voice.setMode(voiceMode);
    }

    @Override
    protected void onStop() {
        started = false;
        voice.setMode("off");
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (voice != null) voice.destroy();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    // ---------- Puente con la web (window.VoleyApp) ----------

    private class Bridge {
        private final Map<String, Uri> uris = new HashMap<>();
        private final Map<String, OutputStream> outs = new HashMap<>();
        private final Map<String, String> folders = new HashMap<>();
        private int next = 1;

        /** La web avisa de si la cámara está abierta y si el mando está activado. */
        @JavascriptInterface
        public void setCam(boolean open, boolean bt) {
            btActive = bt;
            runOnUiThread(() -> {
                if (open) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        /** Micro para las órdenes por voz: «bt», «phone» u «off». Responde en window.voleyVoice(). */
        @JavascriptInterface
        public void setVoice(String mode) {
            runOnUiThread(() -> {
                voiceMode = mode;
                if (started) voice.setMode(mode);
            });
        }

        /** Dice un texto por el auricular (si no hay auricular, no suena). */
        @JavascriptInterface
        public void say(String text) {
            runOnUiThread(() -> voice.say(text));
        }

        /** Crea el vídeo en Películas/Voley/&lt;carpeta&gt;/ y devuelve un id, o "" si falla. */
        @JavascriptInterface
        public synchronized String begin(String folder, String name, String mime) {
            try {
                String sub = clean(folder);
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, clean(name));
                v.put(MediaStore.Video.Media.MIME_TYPE, mime == null || mime.isEmpty() ? "video/mp4" : mime);
                v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Voley/" + sub);
                v.put(MediaStore.Video.Media.IS_PENDING, 1);
                ContentResolver cr = getContentResolver();
                Uri uri = cr.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (uri == null) return "";
                OutputStream os = cr.openOutputStream(uri);
                if (os == null) { cr.delete(uri, null, null); return ""; }
                String id = String.valueOf(next++);
                uris.put(id, uri);
                outs.put(id, new BufferedOutputStream(os, 1 << 20));
                folders.put(id, sub);
                return id;
            } catch (Exception e) {
                return "";
            }
        }

        /** Añade un trozo del vídeo (en base64). */
        @JavascriptInterface
        public synchronized boolean write(String id, String b64) {
            OutputStream os = outs.get(id);
            if (os == null) return false;
            try {
                os.write(Base64.decode(b64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        /** Cierra el vídeo, lo hace visible en la galería y devuelve dónde quedó ("" si falla). */
        @JavascriptInterface
        public synchronized String finish(String id) {
            OutputStream os = outs.remove(id);
            Uri uri = uris.remove(id);
            String sub = folders.remove(id);
            if (os == null || uri == null) return "";
            ContentResolver cr = getContentResolver();
            try {
                os.close();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                String shown = null;
                try (Cursor c = cr.query(uri, new String[]{MediaStore.Video.Media.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst()) shown = c.getString(0);
                }
                return "Películas/Voley/" + sub + "/" + (shown != null ? shown : "");
            } catch (Exception e) {
                try { cr.delete(uri, null, null); } catch (Exception ignored) { }
                return "";
            }
        }

        @JavascriptInterface
        public synchronized void abort(String id) {
            OutputStream os = outs.remove(id);
            Uri uri = uris.remove(id);
            folders.remove(id);
            try { if (os != null) os.close(); } catch (Exception ignored) { }
            try { if (uri != null) getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
        }

        private String clean(String s) {
            if (s == null) return "voley";
            String r = s.replaceAll("[\\\\/:*?\"<>|]", "-").trim();
            return r.isEmpty() ? "voley" : r;
        }
    }
}
