package lazuli.loader.oracle125;

import java.io.PrintStream;
import lazuli.loader.accept.guest.scenario.NamedGame;
import lazuli.loader.accept.guest.scenario.Scenario;

/**
 * The original Minecraft 1.2.5 client with ModLoader and Forge jar-modded in, with no window (null GL), playing one
 * oracle case: it makes the single-player world {@code oracle.world} (seed {@code oracle.seed}), waits 40 ticks in
 * it, then plays the case {@code oracle.case} and writes its trace to {@code oracle.trace}, and quits. Written in
 * Feather 1.2.5 names, remapped to the client's official names; the game itself is never changed.
 */
public final class OracleClient extends net.minecraft.client.Minecraft {
    private static final PrintStream OUT = System.out;
    private int waiting;
    private int inWorld;
    private Scenario scenario;

    private OracleClient(java.awt.Canvas canvas) {
        super(null, canvas, null, 854, 480, false);
    }

    @Override
    public void tick() {
        if (scenario != null) {
            scenario.beforeTick();
        }
        super.tick();
        if (world == null || player == null) {
            if (++waiting == 40) {
                String name = System.getProperty("oracle.world", "oracle");
                interactionManager = new net.minecraft.client.SurvivalInteractionManager(this);
                startGame(name, name, new net.minecraft.world.WorldSettings(Long.getLong("oracle.seed", 125L), 0, true,
                        false, net.minecraft.world.gen.WorldGeneratorType.DEFAULT));
                openScreen(null);
            }
            if (waiting > 6000) {
                OUT.println("ORACLE never entered a world");
                halt(6);
            }
            return;
        }
        if (++inWorld == 1) {
            OUT.println("ORACLE joined at " + player.x + " " + player.y + " " + player.z);
        }
        if (inWorld < 40) {
            return;
        }
        try {
            if (scenario == null) {
                scenario = new Scenario(new NamedGame(this), System.getProperty("oracle.case"),
                        System.getProperty("oracle.trace"));
            }
            if (scenario.tick()) {
                OUT.println("ORACLE done " + inWorld);
                halt(0);
            }
        } catch (java.io.IOException | RuntimeException error) {
            OUT.println("ORACLE case failed: " + error);
            error.printStackTrace(OUT);
            halt(7);
        }
    }

    @Override
    public void handleCrash(net.minecraft.util.crash.CrashReport report) {
        OUT.println("ORACLE crashed: " + report.description);
        report.exception.printStackTrace(OUT);
        halt(3);
    }

    private static void halt(int code) {
        OUT.flush();
        Runtime.getRuntime().halt(code);
    }

    public static void main(String[] args) {
        java.awt.Canvas canvas = new java.awt.Canvas();
        canvas.setSize(854, 480);
        OracleClient mc = new OracleClient(canvas);
        mc.session = new net.minecraft.client.Session(System.getProperty("oracle.player", "Solo"), "-");
        Thread thread = new Thread(mc, "Minecraft main thread");
        thread.setUncaughtExceptionHandler((failed, error) -> {
            OUT.println("ORACLE uncaught in " + failed.getName());
            error.printStackTrace(OUT);
            halt(4);
        });
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        halt(5);
    }
}
