package lazuria.tests.accept;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a case's trace shows changing ({@code oracle125 --summary TRACE...}): each fact whose value changes over the
 * case, or that first appears after its start, with its first value, its last and the tick it first changed, so a
 * new case is read for whether it does what it says before the bridge plays it.
 */
final class TraceSummary {
    private TraceSummary() {
    }

    static void print(List<Path> traces) throws IOException {
        for (Path trace : traces) {
            System.out.println("== " + trace);
            Map<Integer, Map<String, String>> samples = TraceCompare.read(trace);
            Map<String, String[]> facts = new LinkedHashMap<>(); // first tick, first value, last value, changed at
            for (Map.Entry<Integer, Map<String, String>> sample : samples.entrySet()) {
                for (Map.Entry<String, String> fact : sample.getValue().entrySet()) {
                    String[] f = facts.computeIfAbsent(fact.getKey(), k -> new String[] {
                        String.valueOf(sample.getKey()), fact.getValue(), fact.getValue(), null});
                    if (f[3] == null && !f[1].equals(fact.getValue())) {
                        f[3] = String.valueOf(sample.getKey());
                    }
                    f[2] = fact.getValue();
                }
            }
            int first = samples.isEmpty() ? 0 : samples.keySet().iterator().next();
            facts.forEach((key, f) -> {
                if (f[3] != null || Integer.parseInt(f[0]) > first) {
                    System.out.println(key + ": " + f[1] + " -> " + f[2] + " (from " + f[0] + ", changed at "
                            + (f[3] == null ? "-" : f[3]) + ")");
                }
            });
        }
    }
}
