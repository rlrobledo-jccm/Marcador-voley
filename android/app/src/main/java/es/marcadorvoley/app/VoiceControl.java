package es.marcadorvoley.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Órdenes por voz sin conexión (Vosk). Escucha por el micro del auricular Bluetooth mientras la web
 * graba el vídeo con el micro del móvil, y contesta por el auricular con la voz del sistema.
 *
 * Qué micro recibe cada grabación lo decide Android y puede variar de un móvil a otro. Por eso no se
 * da por hecho: se mira el micro real y, si la voz no viene del auricular, ese audio se tira. Si no,
 * al cortarse el Bluetooth se escucharía al público por el micro del móvil.
 */
@SuppressWarnings("deprecation")
final class VoiceControl {

    interface Listener { void onVoice(JSONObject message); }

    private static final String MODEL = "model-es";
    private static final int CHUNK = 1600;            // 0,1 s
    private static final long ROUTE_WAIT_MS = 6000;   // lo que puede tardar en abrirse el micro del auricular
    private static final long TAIL_MS = 400;          // tras hablar la app, margen para no oírse a sí misma

    private final Activity ctx;
    private final Listener out;
    private final AudioManager am;
    private final Handler main = new Handler(Looper.getMainLooper());

    private Worker worker;
    private String mode = "off";
    private String lastState = "";
    private String lastRoute = "";

    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private volatile boolean headsetLive = false;
    private volatile long muteUntil = 0;
    private volatile int voiceSession = 0;
    private volatile String saying = "";
    private int sayCount = 0;

    private final AudioManager.AudioRecordingCallback recCb = new AudioManager.AudioRecordingCallback() {
        @Override
        public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) { reportRoute(configs); }
    };

    VoiceControl(Activity ctx, Listener out) {
        this.ctx = ctx;
        this.out = out;
        am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
    }

    /** «bt» (auricular), «phone» (micro del móvil) u «off». Siempre en el hilo principal. */
    void setMode(String wanted) {
        String m = "bt".equals(wanted) || "phone".equals(wanted) ? wanted : "off";
        if (m.equals(mode)) return;
        if (worker != null) { worker.quit(); worker = null; am.unregisterAudioRecordingCallback(recCb); }
        mode = m;
        lastState = lastRoute = "";
        if ("off".equals(m)) return;
        am.registerAudioRecordingCallback(recCb, main);
        if (tts == null) initTts();
        worker = new Worker("bt".equals(m));
        worker.start();
    }

    void destroy() {
        setMode("off");
        if (tts != null) { tts.shutdown(); tts = null; ttsReady = false; }
    }

    // ---------- Respuesta hablada ----------

    private void initTts() {
        tts = new TextToSpeech(ctx, status -> {
            if (status != TextToSpeech.SUCCESS || tts == null) return;
            tts.setLanguage(new Locale("es", "ES"));
            tts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { unmute(id); }
                @Override public void onError(String id) { unmute(id); }
                @Override public void onStop(String id, boolean interrupted) { unmute(id); }
            });
            ttsReady = true;
        });
    }

    /** Solo cuenta el final de la última frase: si una corta a otra, llega también el aviso de la cortada. */
    private void unmute(String id) {
        if (id.equals(saying)) muteUntil = SystemClock.elapsedRealtime() + TAIL_MS;
    }

    /** Habla solo por el auricular: por el altavoz del móvil se colaría en el vídeo. */
    void say(String text) {
        if (!ttsReady || tts == null || !headsetLive) return;
        // Mientras habla no se escucha. El tope evita quedarse sordo si el sistema no avisa del final.
        muteUntil = SystemClock.elapsedRealtime() + 6000;
        saying = "voley" + (++sayCount);
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), saying) != TextToSpeech.SUCCESS) muteUntil = 0;
    }

    // ---------- Avisos a la web ----------

    private void state(Worker w, String s, String msg) {
        main.post(() -> {
            if (w != worker || (s + msg).equals(lastState)) return;
            lastState = s + msg;
            send("t", "state", "s", s, "msg", msg);
            // Por si el aviso de cambio de micro llegó antes de saber cuál de las grabaciones es la de la voz.
            if ("ready".equals(s)) reportRoute(am.getActiveRecordingConfigurations());
        });
    }

    private void send(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception ignored) { }
        out.onVoice(o);
    }

    /** Qué micro usa el vídeo: es la otra grabación en marcha mientras la app está delante. */
    private void reportRoute(List<AudioRecordingConfiguration> configs) {
        int mine = voiceSession;
        if (mine == 0 || worker == null) return;
        String video = "";
        boolean silenced = false;
        for (AudioRecordingConfiguration c : configs) {
            if (c.getClientAudioSessionId() == mine) continue;
            // Puede haber otra app escuchando en silencio («Ok Google»): manda la que sí recibe sonido.
            if (!video.isEmpty() && c.isClientSilenced()) continue;
            AudioDeviceInfo d = c.getAudioDevice();
            video = d == null ? "" : isHeadset(d) ? "bt" : d.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC ? "phone" : "other";
            silenced = c.isClientSilenced();
        }
        if ((video + silenced).equals(lastRoute)) return;
        lastRoute = video + silenced;
        send("t", "route", "video", video, "videoSilenced", silenced);
    }

    // ---------- Auricular ----------

    private static boolean isHeadset(AudioDeviceInfo d) {
        return d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || (Build.VERSION.SDK_INT >= 31 && d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET);
    }

    /** Pide al sistema el canal de voz del auricular. false si no hay ninguno conectado. */
    private boolean openHeadset() {
        if (Build.VERSION.SDK_INT >= 31) {
            for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                if (!isHeadset(d)) continue;
                am.setMode(AudioManager.MODE_IN_COMMUNICATION);
                return am.setCommunicationDevice(d);
            }
            return false;
        }
        if (headsetMic() == null || !am.isBluetoothScoAvailableOffCall()) return false;
        am.setMode(AudioManager.MODE_IN_COMMUNICATION);
        am.startBluetoothSco();
        am.setBluetoothScoOn(true);
        return true;
    }

    private void closeHeadset() {
        headsetLive = false;
        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice();
        else { am.setBluetoothScoOn(false); am.stopBluetoothSco(); }
        am.setMode(AudioManager.MODE_NORMAL);
    }

    private AudioDeviceInfo headsetMic() {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_INPUTS)) if (isHeadset(d)) return d;
        return null;
    }

    // ---------- Modelo de voz ----------

    /** El modelo va dentro del APK, pero Vosk lo necesita como archivos: se copia la primera vez. */
    private File unpackModel() throws IOException {
        File dir = new File(ctx.getNoBackupFilesDir(), MODEL);
        File done = new File(ctx.getNoBackupFilesDir(), MODEL + ".ok");
        if (!done.exists()) {
            copyAsset(MODEL, dir);
            if (!done.createNewFile() && !done.exists()) throw new IOException("modelo");
        }
        return dir;
    }

    private void copyAsset(String path, File to) throws IOException {
        String[] kids = ctx.getAssets().list(path);
        if (kids != null && kids.length > 0) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("sin espacio");
            for (String k : kids) copyAsset(path + "/" + k, new File(to, k));
            return;
        }
        try (InputStream in = ctx.getAssets().open(path); OutputStream os = new FileOutputStream(to)) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) os.write(b, 0, n);
        }
    }

    // ---------- Escucha ----------

    private static final Object ONE_AT_A_TIME = new Object();

    private final class Worker extends Thread {
        private final boolean bt;
        private volatile boolean run = true;

        Worker(boolean bt) { super("voz"); this.bt = bt; }

        void quit() { run = false; interrupt(); }

        private void pause(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }

        @Override
        public void run() {
            // Al cambiar de micro, el hilo anterior termina de soltar el audio antes de empezar este.
            synchronized (ONE_AT_A_TIME) {
                if (!run) return;
                state(this, "loading", "");
                try (Model model = new Model(unpackModel().getPath());
                     Recognizer rec = new Recognizer(model, VoiceWords.RATE, VoiceWords.grammar())) {
                    rec.setWords(true);
                    while (run) {
                        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            state(this, "perm", "");
                        } else if (bt && !openHeadset()) {
                            state(this, "nobt", "");
                        } else {
                            try { listen(rec); }
                            catch (RuntimeException e) { state(this, "lost", ""); } // micro ocupado: se reintenta
                            finally { voiceSession = 0; if (bt) closeHeadset(); }
                        }
                        if (run) pause(2000);
                    }
                } catch (Throwable e) { // también UnsatisfiedLinkError: sin voz, pero la app sigue
                    if (run) state(this, "error", String.valueOf(e.getMessage()));
                }
            }
        }

        /** Escucha hasta que se pida parar o se pierda el micro. */
        @SuppressLint("MissingPermission")
        private void listen(Recognizer rec) {
            int min = AudioRecord.getMinBufferSize((int) VoiceWords.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord ar = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate((int) VoiceWords.RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(min, CHUNK * 2 * 10)).build();
            try {
                if (bt) ar.setPreferredDevice(headsetMic());
                ar.startRecording();
                voiceSession = ar.getAudioSessionId();
                rec.reset();
                VoiceWords words = new VoiceWords();
                short[] buf = new short[CHUNK];
                long badSince = SystemClock.elapsedRealtime();
                boolean wasMuted = false;
                while (run) {
                    int n = ar.read(buf, 0, CHUNK);
                    if (n <= 0) { state(this, "lost", ""); return; }
                    long now = SystemClock.elapsedRealtime();
                    if (bt) {
                        AudioDeviceInfo d = ar.getRoutedDevice();
                        if (d == null || !isHeadset(d)) {
                            if (headsetLive) { headsetLive = false; rec.reset(); state(this, "lost", ""); }
                            if (now - badSince > ROUTE_WAIT_MS) { state(this, "lost", ""); return; }
                            continue;
                        }
                        badSince = now;
                        headsetLive = true;
                    }
                    state(this, "ready", "");
                    if (now < muteUntil) { wasMuted = true; continue; }
                    if (wasMuted) { rec.reset(); wasMuted = false; }
                    words.hear(buf, n);
                    if (!rec.acceptWaveForm(buf, n)) continue;
                    String cmd = words.command(rec.getResult());
                    if (cmd != null) main.post(() -> { if (this == worker) send("t", "cmd", "w", cmd); });
                }
            } finally {
                ar.release();
            }
        }
    }
}
