package lazuli.loader.tool.worldkit.game;

import java.nio.file.Paths;
import java.util.Map;
import java.util.function.Predicate;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;
import lazuli.loader.tool.worldkit.WorldKitHooks;
import net.minecraft.client.Minecraft;

/**
 * The world kit's game-linked half. Once a world is open and its player exists: writes the registry
 * export ({@code worldkit.export}), lets the world settle {@code worldkit.settle} ticks, saves, and with
 * {@code worldkit.exit=on} ends the process.
 */
public final class WorldKit implements WorldKitHooks {
    private Environment env;
    private Diagnostics diagnostics;
    private Attribution attribution;
    private Catalog catalog;
    private boolean exported;
    private int settle = -1;

    @Override
    public void started(Environment environment, Diagnostics diagnostics, Map<String, String> owners,
            Predicate<String> gameClass, Object minecraft) {
        this.env = environment;
        this.diagnostics = diagnostics;
        this.attribution = new Attribution(owners, gameClass);
    }

    @Override
    public void tick(Object minecraft) {
        Minecraft mc = (Minecraft) minecraft;
        if (env == null) {
            return;
        }
        if (mc.world == null || mc.player == null) {
            return;
        }
        try {
            step(mc);
        } catch (Exception error) {
            diagnostics.log(Severity.ERROR, "world kit failed: " + error);
            error.printStackTrace(System.out);
            Runtime.getRuntime().halt(5);
        }
    }

    private void step(Minecraft mc) throws Exception {
        String export = env.property("worldkit.export", "");
        if (catalog == null && !export.isEmpty()) {
            attribution.scanHolders(getClass().getClassLoader());
            catalog = new Catalog(attribution);
            say("catalog: " + catalog.blocks.size() + " block ids, " + catalog.items.size() + " item ids, "
                    + catalog.entities.size() + " entities, " + catalog.blockEntities.size() + " block entities; "
                    + attribution.scannedClasses() + " holder classes scanned");
        }
        if (!exported && !export.isEmpty()) {
            exported = true;
            Export.write(catalog, Paths.get(export));
            say("registry export written to " + export);
            settle = Integer.parseInt(env.property("worldkit.settle", "200"));
        }
        if (settle > 0 && --settle == 0) {
            say("saving");
            mc.world.save(true, null);
            say("saved");
            if (env.property("worldkit.exit", "off").equals("on")) {
                System.out.flush();
                Runtime.getRuntime().halt(0);
            }
        }
    }

    private void say(String line) {
        System.out.println("[worldkit] " + line);
        diagnostics.log(Severity.INFO, line);
    }
}
