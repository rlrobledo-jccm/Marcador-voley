package es.marcadorvoley.app;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Qué palabras se escuchan y cuándo se dan por buenas. Sin nada de Android, para poder probarlo
 * con audio en GitHub (tools/voz).
 *
 * Un punto de más es peor que una orden perdida: solo vale una palabra clave dicha sola, con
 * confianza alta. «El equipo local saca» no cuenta.
 */
public final class VoiceWords {
    private VoiceWords() { }

    public static final float RATE = 16000f;
    static final double MIN_CONF = 0.9;

    private static final String[] KEYS = {"local", "visitante", "deshacer", "graba", "pausa"};

    /**
     * Palabras corrientes que se parecen a las claves o se gritan en un partido. Están para que el
     * reconocedor tenga dónde encajarlas y no las fuerce a ser una orden.
     */
    private static final String[] DECOYS = {
            "vocal", "total", "focal", "loca", "loco", "lo", "la", "cal", "tal", "igual", "final",
            "visita", "visitar", "visto", "importante", "bastante", "adelante", "delante", "instante",
            "hacer", "ayer", "deshecho", "placer", "saber", "nacer",
            "grava", "grabar", "grabado", "gracias", "brava", "bravo", "haba", "acaba", "traba",
            "causa", "pasa", "pausas", "paso", "casa", "pauta", "aplausos",
            "vamos", "venga", "bien", "muy", "punto", "saque", "bola", "balón", "fuera", "dentro", "red",
            "ahí", "arriba", "campeón", "eso", "es", "el", "equipo", "de", "no", "sí", "un", "una", "que",
            "y", "a", "en", "set", "ya", "toma", "mía", "ánimo", "aquí", "ahora", "cambio", "tiempo"};

    public static String grammar() {
        JSONArray a = new JSONArray();
        for (String k : KEYS) a.put(k);
        for (String d : DECOYS) a.put(d);
        a.put("[unk]");
        return a.toString();
    }

    /** Orden reconocida en un resultado final de Vosk, o null si no hay que hacer nada. */
    public static String command(String resultJson) {
        try {
            JSONArray words = new JSONObject(resultJson).optJSONArray("result");
            if (words == null || words.length() != 1) return null;
            JSONObject w = words.getJSONObject(0);
            if (w.optDouble("conf", 0) < MIN_CONF) return null;
            String said = w.optString("word");
            for (String k : KEYS) if (k.equals(said)) return k;
        } catch (Exception ignored) { }
        return null;
    }
}
