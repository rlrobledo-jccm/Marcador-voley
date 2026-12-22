import es.marcadorvoley.app.VoiceWords;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.vosk.Model;
import org.vosk.Recognizer;

/**
 * Pasa el audio de audio.py por el mismo reconocedor y las mismas reglas que la app (VoiceWords).
 * Falla si hay órdenes inventadas en limpio o si se pierden demasiadas.
 */
public class Prueba {
    public static void main(String[] a) throws Exception {
        Map<String, int[]> sum = new TreeMap<>(); // dichas, acertadas, equivocadas, inventadas
        Map<String, List<Double>> delay = new TreeMap<>();
        File[] wavs = new File(a[1]).listFiles((d, n) -> n.endsWith(".wav"));
        Arrays.sort(wavs);
        try (Model model = new Model(a[0])) {
            Arrays.stream(wavs).parallel().forEach(f -> { try {
                String cond = f.getName().split("__")[0];
                int[] s = new int[4];
                List<Double> late = new ArrayList<>();
                StringBuilder log = new StringBuilder();
                List<String[]> marks = new ArrayList<>();
                for (String l : Files.readAllLines(new File(f.getPath().replace(".wav", ".txt")).toPath()))
                    if (!l.isEmpty()) marks.add(l.split("\t"));
                for (String[] m : marks) if (!m[2].equals("-")) s[0]++;
                try (Recognizer r = new Recognizer(model, VoiceWords.RATE, VoiceWords.grammar());
                     FileInputStream in = new FileInputStream(f)) {
                    r.setWords(true);
                    in.skipNBytes(44);
                    byte[] b = new byte[3200];
                    double t = 0;
                    for (int n; (n = in.readNBytes(b, 0, b.length)) > 0; ) {
                        t += n / 2 / 16000.0;
                        if (!r.acceptWaveForm(b, n)) continue;
                        String json = r.getResult(), cmd = VoiceWords.command(json);
                        String[] hit = null;
                        for (String[] m : marks) if (Double.parseDouble(m[0]) < t) hit = m;
                        boolean expected = hit != null && !hit[2].equals("-");
                        if (cmd == null) {
                            if (expected) log.append("PERDIDA " + f.getName() + " «" + hit[3] + "» " + json.replaceAll("\\s+", " ")).append('\n');
                        } else if (expected && cmd.equals(hit[2])) {
                            s[1]++;
                            late.add(t - Double.parseDouble(hit[1]));
                        } else {
                            s[expected ? 2 : 3]++;
                            log.append("MAL " + f.getName() + " oyó " + cmd + " en «" + (hit == null ? "" : hit[3]) + "» " + json.replaceAll("\\s+", " ")).append('\n');
                        }
                    }
                }
                synchronized (sum) {
                    int[] all = sum.computeIfAbsent(cond, k -> new int[4]);
                    for (int i = 0; i < 4; i++) all[i] += s[i];
                    delay.computeIfAbsent(cond, k -> new ArrayList<>()).addAll(late);
                    System.out.print(log);
                }
            } catch (Exception e) { throw new RuntimeException(e); } });
        }
        System.out.println("\n| Condición | Órdenes dichas | Acertadas | Confundidas | Inventadas | Retraso medio |\n|---|---|---|---|---|---|");
        sum.forEach((k, s) -> System.out.printf("| %s | %d | %d | %d | %d | %.1f s |%n", k, s[0], s[1], s[2], s[3],
                delay.getOrDefault(k, List.of()).stream().mapToDouble(x -> x).average().orElse(0)));
        int[] c = sum.get("limpio-16k");
        if (c[1] < c[0] * 0.8 || c[2] > 0) { System.out.println("Por debajo del mínimo"); System.exit(1); }
    }
}
