package es.marcadorvoley.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;

/**
 * Qué palabras se escuchan y cuándo se dan por buenas. Sin nada de Android, para poder probarlo
 * con audio en GitHub (tools/voz).
 *
 * Un punto de más es peor que una orden perdida: solo vale una palabra clave dicha sola, clara y
 * bastante más fuerte que el ruido de fondo. «El equipo local saca» no cuenta, ni lo que grita la grada.
 */
public final class VoiceWords {

    public static final float RATE = 16000f;

    private static final String[] KEYS = {"local", "visitante", "deshacer", "graba", "pausa"};
    /** Suenan igual o casi, y nadie las diría sueltas en un partido queriendo decir otra cosa. */
    private static final String[][] SAME = {{"grava", "graba"}, {"deshace", "deshacer"}};

    /** Confianza mínima. Repetir GRABA o PAUSA no estropea nada, así que se exige menos. */
    static final double MIN_SCORE = 0.9, MIN_REC = 0.5;
    /** Cuánto más fuerte que el fondo tiene que sonar la orden, en decibelios. */
    static final double MIN_OVER_NOISE = 5;

    /**
     * Palabras que se parecen a las claves o se gritan en un partido. Están para que el reconocedor
     * tenga dónde encajarlas y no las fuerce a ser una orden.
     */
    private static final String[] DECOYS = {
            "vocal", "total", "legal", "normal", "genial", "igual", "final", "loco", "tal",
            "visitantes", "visita", "importante", "bastante", "adelante", "delante", "instante", "elegante",
            "hacer", "ayer", "vencer", "crecer", "saber",
            "grabar", "gracias", "bravo", "pausas", "aplauso",
            "vamos", "venga", "bien", "muy", "punto", "saque", "bola", "fuera", "dentro",
            "el", "los", "la", "equipo", "de", "no", "sí", "un", "una", "que", "va", "van", "a", "en"};

    public static String grammar() {
        JSONArray a = new JSONArray();
        for (String k : KEYS) a.put(k);
        for (String[] s : SAME) a.put(s[0]);
        for (String d : DECOYS) a.put(d);
        a.put("[unk]");
        return a.toString();
    }

    // Volumen de los últimos 12 s en tramos de 0,1 s (dB).
    private static final int HISTORY = 120, RECENT = 25, WORD = 3;
    private final double[] level = new double[HISTORY];
    private int count = 0;

    /** Hay que pasarle todo el audio que se le da al reconocedor, en tramos de 0,1 s. */
    public void hear(short[] pcm, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) sum += (double) pcm[i] * pcm[i];
        level[count++ % HISTORY] = 10 * Math.log10(sum / Math.max(1, n) + 1);
    }

    /** Lo más fuerte de los últimos 2,5 s (donde está la orden) frente a lo normal de antes. */
    public double overNoise() {
        int have = Math.min(count, HISTORY), old = have - RECENT;
        if (old < 10) return 99; // recién empezado: aún no se sabe cuánto ruido hay
        double[] before = new double[old];
        for (int i = 0; i < old; i++) before[i] = level[(count - have + i) % HISTORY];
        Arrays.sort(before);
        double top = 0;
        for (int i = count - RECENT; i + WORD <= count; i++) {
            double s = 0;
            for (int j = 0; j < WORD; j++) s += level[(i + j) % HISTORY];
            top = Math.max(top, s / WORD);
        }
        return top - before[old / 2];
    }

    /** Orden reconocida en un resultado final de Vosk, o null si no hay que hacer nada. */
    public String command(String resultJson) {
        try {
            JSONArray words = new JSONObject(resultJson).optJSONArray("result");
            if (words == null || words.length() != 1) return null;
            JSONObject w = words.getJSONObject(0);
            String said = w.optString("word");
            for (String[] s : SAME) if (s[0].equals(said)) said = s[1];
            boolean rec = said.equals("graba") || said.equals("pausa");
            if (w.optDouble("conf", 0) < (rec ? MIN_REC : MIN_SCORE) || overNoise() < MIN_OVER_NOISE) return null;
            for (String k : KEYS) if (k.equals(said)) return k;
        } catch (Exception ignored) { }
        return null;
    }
}
