package lazuria.launch.inputs;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** The jars of Java agents a game was started with ({@code -javaagent:FILE}). */
public final class AgentOptions {
    private static final String OPTION = "-javaagent:";

    private AgentOptions() {
    }

    /** The files that Java's options name; what follows a {@code =} is for the agent. */
    public static List<Path> jars(List<String> options) {
        List<Path> out = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(OPTION)) {
                String file = option.substring(OPTION.length());
                int given = file.indexOf('=');
                out.add(Paths.get(given < 0 ? file : file.substring(0, given)).toAbsolutePath().normalize());
            }
        }
        return out;
    }
}
