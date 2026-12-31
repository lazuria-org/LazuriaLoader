package lazuria.tools.bukkit.probe;

/** Headless Beta client smoke test in a new private game directory. */
public final class AccountClient extends net.minecraft.client.Minecraft {
    private int waiting, frames;
    private Object room;

    private AccountClient(java.awt.Canvas canvas) { super(null, canvas, null, 854, 480, false); }

    @Override public void tick() {
        super.tick();
        if (world == null || player == null) {
            if (++waiting == 40) openScreen(new net.minecraft.client.gui.screen.ConnectScreen(
                    this, System.getProperty("test.server", "127.0.0.1"), Integer.getInteger("test.port", 29421)));
            if (waiting > 400) throw new AssertionError("No waiting room");
            return;
        }
        if (++frames == 35) {
            if (Math.abs(player.x - 8.5) > 1 || Math.abs(player.z - 8.5) > 1) throw new AssertionError("Unexpected room");
            room = world;
            String temporary = java.util.UUID.randomUUID().toString();
            player.sendChat("/register " + temporary + " " + temporary);
        } else if (frames > 65 && room != world && Math.abs(player.x - 8.5) + Math.abs(player.z - 8.5) > 2) {
            player.sendChat("/role");
            System.out.println("PASS Beta client entered the real world");
            System.out.flush();
            Runtime.getRuntime().halt(0);
        } else if (frames > 350) throw new AssertionError("No admission");
    }

    @Override public void handleCrash(net.minecraft.util.crash.CrashReport report) {
        report.exception.printStackTrace();
        Runtime.getRuntime().halt(3);
    }

    public static void main(String[] args) {
        java.awt.Canvas surface = new java.awt.Canvas();
        surface.setSize(854, 480);
        AccountClient mc = new AccountClient(surface);
        mc.session = new net.minecraft.client.Session(System.getProperty("test.player", "FreshGuest"), "-");
        new Thread(mc, "Minecraft main thread").start();
    }
}
