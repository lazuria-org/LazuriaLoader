package lazuria.fabric;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.impl.gui.FabricGuiEntry;

/**
 * Stops a game Fabric Loader started before Lazuria Loader. The plan of the mods is made by the launch entry, before
 * Fabric looks at the {@code mods} folder; without it each mod would start with nothing settled.
 */
final class StartedFirst {
    /** Set by the launch entry once the plan is made. */
    private static final String PLANNED = "lazuria.launch.names";
    /** Lets a test start the game with no plan. */
    private static final String ALLOW = "lazuria.launch.unplanned";
    private static final String TITLE = "Lazuria Loader needs to start first";
    private static final String TEXT = "Lazuria reads your mods and decides how they run together before anything else"
            + " loads. This game started Fabric Loader before Lazuria Loader, so it was stopped. No world was opened: your"
            + " saves are as they were.\n\nMoving or renaming files in the mods folder does not change this. The launcher has"
            + " to start Lazuria itself. Do one of these:\n\n1. Prism Launcher or MultiMC: import the Lazuria Loader"
            + " instance and move your mods to its mods folder.\n2. Official launcher or server: run the Lazuria Loader"
            + " installer and start the version it adds.\n3. An instance you made: add the lazuria-loader-launch JAR to its"
            + " libraries and set its main class to lazuria.launch.Launch.";

    private StartedFirst() {
    }

    /** Ends the process with the reason, in a window when there is a screen, when mods are here and no plan is. */
    static void check(Path mods) {
        if (System.getProperty(PLANNED) != null || Boolean.getBoolean(ALLOW)) {
            return;
        }
        if (!others(mods)) {
            System.err.println("lazuria-loader: " + TITLE + ": Fabric Loader started it. With no mods nothing is lost.");
            return;
        }
        System.err.println("lazuria-loader: " + TITLE + "\n\n" + TEXT);
        System.err.flush();
        if (!shown()) {
            FabricGuiEntry.displayError(TITLE, new IllegalStateException(TEXT), false);
        }
        System.exit(1);
    }

    /**
     * Shows the reason on the loader's screen, with classes read apart from the game's: Mixin holds its lock here, and
     * the window's thread would wait for it to load them.
     */
    private static boolean shown() {
        java.net.URL own = StartedFirst.class.getProtectionDomain().getCodeSource().getLocation();
        try (java.net.URLClassLoader apart = new java.net.URLClassLoader(new java.net.URL[] {own},
                ClassLoader.getSystemClassLoader().getParent())) {
            Thread.currentThread().setContextClassLoader(apart); // the window's thread takes it over; the game ends here
            return (Boolean) apart.loadClass("lazuria.launch.GameScreen").getMethod("notice", String.class, String.class)
                    .invoke(null, TITLE, TEXT);
        } catch (ReflectiveOperationException | IOException | LinkageError broken) {
            System.err.println("lazuria-loader: the screen could not be shown: " + broken);
            return false;
        }
    }

    /** Whether the folder holds an archive that is not the loader's own. */
    private static boolean others(Path mods) {
        if (!Files.isDirectory(mods)) {
            return false;
        }
        try (DirectoryStream<Path> archives = Files.newDirectoryStream(mods, "*.{jar,zip}")) {
            for (Path archive : archives) {
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
                    if (zip.getEntry("META-INF/services/lazuria.api.Adapter") == null) {
                        return true;
                    }
                } catch (java.util.zip.ZipException unreadable) {
                    return true;
                }
            }
            return false;
        } catch (IOException unreadable) {
            return true;
        }
    }
}
