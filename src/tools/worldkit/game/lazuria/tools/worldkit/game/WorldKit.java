package lazuria.tools.worldkit.game;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.function.Predicate;
import lazuria.api.Diagnostics;
import lazuria.api.Environment;
import lazuria.api.Severity;
import lazuria.tools.worldkit.WorldKitHooks;
import net.minecraft.client.Minecraft;

/**
 * The world kit's game-linked half. Once a world is open and its player exists: writes the registry
 * export ({@code worldkit.export}), builds the layout ({@code worldkit.city}) unless this world already
 * holds it, lets the world settle {@code worldkit.settle} ticks, saves, and with {@code worldkit.exit=on}
 * ends the process. {@code worldkit.scenery} dresses a world that already holds a layout ({@link Scenery}). {@code worldkit.watch} observes the lots of a built world while it runs,
 * {@code worldkit.keep} keeps its museum's dropped items and penned mobs on show ({@link Keep});
 * {@code worldkit.shots} takes overview pictures in a windowed client ({@link Shots}), {@code worldkit.gallery} one of
 * every item and block ({@link Gallery}).
 */
public final class WorldKit implements WorldKitHooks {
    private Environment env;
    private Diagnostics diagnostics;
    private Attribution attribution;
    private Catalog catalog;
    private boolean exported;
    private boolean built;
    private int settle = -1;
    private int decorate = -1;
    private boolean dressed;
    private int dress = -1;
    private Watch watch;
    private Keep keeper;
    private Shots shots;
    private Gallery gallery;
    private int title;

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
        try {
            if (shoot(mc)) {
                return;
            }
        } catch (Exception error) {
            diagnostics.log(Severity.ERROR, "world kit shots failed: " + error);
            Runtime.getRuntime().halt(6);
        }
        if (mc.world == null || mc.player == null) {
            open(mc);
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

    /** The gallery's world, {@code worldkit.open}, from the title screen: made when the player has none of that name. */
    private void open(Minecraft mc) {
        String world = env.property("worldkit.gallery", "").isEmpty() ? "" : env.property("worldkit.open", "");
        if (!world.isEmpty() && mc.world == null && ++title == 40) {
            mc.interactionManager = new net.minecraft.client.SurvivalInteractionManager(mc);
            mc.startGame(world, world, 0L);
            mc.openScreen(null);
        }
    }

    private void step(Minecraft mc) throws Exception {
        String export = env.property("worldkit.export", "");
        String city = env.property("worldkit.city", "");
        String pictures = env.property("worldkit.gallery", "");
        if (catalog == null && (!export.isEmpty() || !city.isEmpty() || !pictures.isEmpty())) {
            attribution.scanHolders(getClass().getClassLoader());
            catalog = new Catalog(attribution);
            say("catalog: " + catalog.blocks.size() + " block ids, " + catalog.items.size() + " item ids, "
                    + catalog.entities.size() + " entities, " + catalog.blockEntities.size() + " block entities; "
                    + attribution.scannedClasses() + " holder classes scanned");
        }
        if (!exported && !export.isEmpty()) {
            exported = true;
            Export.write(catalog, Paths.get(export));
            int chunks = Integer.parseInt(env.property("worldkit.census", "0"));
            if (chunks > 0) {
                Census.write(mc.world, chunks, Paths.get(export).resolve("world.tsv"));
            }
            say("registry export written to " + export);
            if (city.isEmpty()) {
                settle = 1;
            }
        }
        if (!pictures.isEmpty()) {
            gallery = gallery == null ? new Gallery(catalog, Paths.get(pictures)) : gallery;
            if (gallery.tick(mc)) {
                say("gallery done");
                System.out.flush();
                Runtime.getRuntime().halt(0);
            }
        }
        if (!built && !city.isEmpty()) {
            built = true;
            if (City.prepare(mc, Paths.get(city), this::say)) {
                decorate = Integer.parseInt(env.property("worldkit.decorate", "200"));
            } else {
                settle = 1;
            }
        }
        String scenery = env.property("worldkit.scenery", "");
        if (!dressed && !scenery.isEmpty() && city.isEmpty()) {
            dressed = true;
            dress = Scenery.prepare(mc, Paths.get(scenery), this::say) ? 2 : -1;
            settle = dress > 0 ? settle : 1;
        }
        if (decorate > 0 || settle > 0 || dress > 0) {
            keep(mc);
        }
        if (dress > 0 && --dress == 0) {
            Path out = Paths.get(env.property("worldkit.out", Paths.get(scenery).getParent().resolve("out").toString()));
            Scenery.dress(mc, Paths.get(scenery), out, this::say);
            settle = Integer.parseInt(env.property("worldkit.settle", "200"));
        }
        if (decorate > 0 && --decorate == 0) {
            Path out = Paths.get(env.property("worldkit.out", Paths.get(city).getParent().resolve("out").toString()));
            City.build(mc, catalog, Paths.get(city), out, this::say);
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
        String lots = env.property("worldkit.watch", "");
        if (!lots.isEmpty()) {
            if (watch == null) {
                watch = new Watch(Paths.get(lots), Paths.get(env.property("worldkit.watch-out", lots + ".watch.tsv")),
                        Integer.parseInt(env.property("worldkit.watch-every", "200")));
            }
            watch.tick(mc.world);
        }
        String alive = env.property("worldkit.keep-alive", "");
        if (!alive.isEmpty()) {
            keepAlive(mc.world, alive);
        }
        String kept = env.property("worldkit.keep", "");
        if (!kept.isEmpty()) {
            if (keeper == null) {
                keeper = new Keep(Paths.get(kept), Integer.parseInt(env.property("worldkit.keep-every", "100")));
            }
            keeper.tick(mc.world);
        }
    }

    /**
     * {@code worldkit.keep-alive=NAME,...}: a named player whose health falls under 10 is put back at 20,
     * so a scripted test player hit by a mob plays on instead of ending on the death screen. It runs
     * where the world's authority is (single player, or a host for its guests).
     */
    private static void keepAlive(net.minecraft.world.World world, String names) {
        if (world.isMultiplayer) {
            return; // a guest's world is the host's copy: the host keeps its guests alive
        }
        java.util.List<String> wanted = java.util.Arrays.asList(names.split("\\s*,\\s*"));
        for (Object o : world.players) {
            net.minecraft.entity.mob.player.PlayerEntity p = (net.minecraft.entity.mob.player.PlayerEntity) o;
            if (wanted.contains(p.name) && p.health > 0 && p.health < 10) {
                p.health = 20;
            }
        }
    }

    /** The overview pictures ({@code worldkit.shots}); true while they own the tick. */
    private boolean shoot(Minecraft mc) throws java.io.IOException {
        String file = env.property("worldkit.shots", "");
        if (file.isEmpty()) {
            return false;
        }
        if (shots == null) {
            shots = new Shots(env.property("worldkit.open", ""), Paths.get(file),
                    Integer.parseInt(env.property("worldkit.shot-ticks", "200")));
        }
        if (shots.tick(mc, env.gameDir().toFile())) {
            say("shots done");
            System.out.flush();
            Runtime.getRuntime().halt(0);
        }
        return true;
    }

    /**
     * While the kit owns the world (between loading a layout and saving it) the world's player is
     * held where it stands, unhurt: a player that dies there would be saved dead into the world.
     */
    private static void keep(Minecraft mc) {
        mc.player.velocityX = 0;
        mc.player.velocityY = 0;
        mc.player.velocityZ = 0;
        mc.player.fallDistance = 0;
        mc.player.onFireTimer = 0;
        mc.player.breath = 300;
        if (mc.player.health > 0) {
            mc.player.health = 20;
        }
    }

    private void say(String line) {
        System.out.println("[worldkit] " + line);
        diagnostics.log(Severity.INFO, line);
    }
}
