package lazuria.tests.accept.guest.together;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.stream.Collectors;
import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.tests.accept.guest.scenario.NamedGame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.packet.PlayerMovementActionPacket;

/**
 * A guest's client played by the host's case ({@link Mate}): each of its ticks waits for the host's word, and between
 * ticks it does what the host asks, with its own interaction manager, menus and screens, as its player's hand would.
 */
public final class JoinedSide {
    private static final PrintStream OUT = System.out;
    private final Minecraft mc;
    private final Runnable gameTick;
    private final NamedGame game;
    private final DataInputStream in;
    private final DataOutputStream out;
    private CountedQueues counted;
    private boolean over;
    private Views views;
    private final HeldButton button = new HeldButton();

    public JoinedSide(Minecraft mc, Runnable gameTick) throws IOException {
        this.mc = mc;
        this.gameTick = gameTick;
        game = new NamedGame(mc);
        game.speed(Float.parseFloat(System.getProperty("scenario.speed", "1")));
        Socket socket = connect(Integer.getInteger("accept.together"));
        socket.setTcpNoDelay(true);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(new java.io.BufferedOutputStream(socket.getOutputStream()));
        out.writeUTF(System.getProperty("accept.player"));
        out.flush();
    }

    /** The host may start after its guests: they knock until it opens. */
    private static Socket connect(int port) throws IOException {
        for (int i = 0;; i++) {
            try {
                return new Socket(InetAddress.getLoopbackAddress(), port);
            } catch (IOException closed) {
                if (i == 1200) {
                    throw closed;
                }
                java.util.concurrent.locks.LockSupport.parkNanos(500_000_000L);
            }
        }
    }

    /** Does what the host asks until it asks for a tick, which this one is. */
    public void tick() {
        try {
            while (true) {
                long expected = in.readLong();
                String line = in.readUTF();
                String answer;
                try {
                    handle(expected);
                    answer = run(line.split(" "));
                } catch (RuntimeException | LinkageError error) { // the case's step fails, as it would in single player
                    error.printStackTrace(OUT);
                    answer = "!" + error;
                }
                out.writeLong(counted == null ? -1 : counted.sent());
                out.writeUTF(answer);
                out.flush();
                if (line.equals("tick")) {
                    return;
                } else if (line.equals("quit")) {
                    OUT.println("GUEST done");
                    OUT.flush();
                    Runtime.getRuntime().halt(0);
                }
            }
        } catch (IOException error) {
            OUT.println("GUEST case failed: the host is gone: " + error);
            OUT.flush();
            Runtime.getRuntime().halt(7);
        }
    }

    /** The game ended with the error a play asked for ({@code fail}): it answers on, without a game. */
    public void failed(Throwable error) {
        while (error.getMessage() != null && error.getMessage().equals(FailedPlay.MESSAGE)) {
            over = true;
            tick();
        }
    }

    /** The packets the host sent before it asked, handled as the game's tick handles them. */
    private void handle(long expected) {
        if (counted == null || expected < 0 || mc.getNetworkHandler() == null) {
            return;
        }
        counted.await(expected);
        while (counted.unhandled() && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().tick();
        }
    }

    private String run(String[] f) throws IOException {
        ClientPlayerEntity p = mc.player;
        switch (f[0]) {
            case "tick":
                if (over) {
                    return "over";
                }
                gameTick.run();
                return mc.world != null && mc.player != null ? "in" : "out";
            case "quiet":
            case "still":
                return "";
            case "count":
                counted = new CountedQueues(connection());
                return "";
            case "join":
                mc.openScreen(new net.minecraft.client.gui.screen.ConnectScreen(mc, "127.0.0.1",
                        Integer.getInteger("accept.port", 25565)));
                return "";
            case "cut": // its game dies or its line does: nothing it had open closes, the host only loses it
                mc.screen = null;
                if (mc.player != null) {
                    mc.player.menu = mc.player.playerMenu;
                }
                // as leaving, from here on
            case "leave": // as the game menu's Disconnect
                counted = null;
                if (mc.world == null) {
                    return ""; // the host had let it go
                }
                mc.world.disconnect();
                mc.setWorld(null);
                mc.openScreen(new net.minecraft.client.gui.screen.TitleScreen());
                return "";
            case "fail": // the next frame throws, as a mod's code that draws does
                counted = null;
                return FailedPlay.fail(mc, f[1]);
            case "quit":
                return "";
            case "loaded":
                return String.valueOf(mc.world.getBlock(i(f[1]), i(f[2]), i(f[3])) != 0);
            case "light": // what blocks shine at a place
                return String.valueOf(mc.world.getLight(net.minecraft.world.LightType.BLOCK, i(f[1]), i(f[2]), i(f[3])));
            case "stands": // the block and its block entity, looked up in the chunk: asking the world would make one
                Object held = mc.world.getChunkAt(i(f[1]) >> 4, i(f[3]) >> 4).blockEntities.get(
                        new net.minecraft.util.math.BlockPos(i(f[1]) & 15, i(f[2]), i(f[3]) & 15));
                return mc.world.getBlock(i(f[1]), i(f[2]), i(f[3])) + ":" + mc.world.getBlockMetadata(i(f[1]), i(f[2]),
                        i(f[3])) + " " + (held == null ? "none" : held.getClass().getName());
            case "count-from": // the number this client gives the next entity it makes
                for (java.lang.reflect.Field field : net.minecraft.entity.Entity.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) && field.getType() == int.class) {
                        field.setAccessible(true);
                        try {
                            field.setInt(null, i(f[1]));
                        } catch (IllegalAccessException error) {
                            throw new IllegalStateException(error);
                        }
                    }
                }
                return "";
            case "hover": // the frame drawn with the mouse there, from the screen's middle
                if (mc.screen != null) {
                    mc.screen.render(mc.screen.width / 2 + i(f[1]), mc.screen.height / 2 + i(f[2]), 0.0F);
                }
                return "";
            case "radio":
                for (net.minecraft.block.Block block : net.minecraft.block.Block.BY_ID) {
                    if (block != null && block.getClass().getName().equals("radioBlock.BlockRadio")) {
                        try {
                            return String.valueOf(block.getClass().getField("isMusicPlaying").get(block));
                        } catch (ReflectiveOperationException error) {
                            throw new IllegalStateException(error);
                        }
                    }
                }
                return "none";
            case "numbers":
                return TimersPlay.numbers(mc.screen);
            case "library":
                return Saved.library(mc.screen);
            case "controller": // where this client has the flying ship's controller
                for (Object each : mc.world.entities) {
                    if (each.getClass().getName().equals("Zeppelin.MasterCraftEntity")) {
                        net.minecraft.entity.Entity ship = (net.minecraft.entity.Entity) each;
                        return ship.x + "," + ship.y + "," + ship.z;
                    }
                }
                return "";
            case "ship-key": // as ModLoader tells the mod of a key that goes down
                try {
                    Class<?> mod = Class.forName("mod_Zeppelin");
                    for (Object each : (java.util.List<?>) Class.forName("ModLoader").getMethod("getLoadedMods").invoke(null)) {
                        if (mod.isInstance(each)) {
                            for (java.lang.reflect.Method method : mod.getMethods()) {
                                if (method.getName().equals("KeyboardEvent")) {
                                    method.invoke(each, mod.getField(f[1]).get(null));
                                    return "";
                                }
                            }
                        }
                    }
                    throw new IllegalStateException("Zeppelin is not here");
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            case "ship":
                return ship(mc.world);
            case "beams":
                return Beams.of(mc.world);
            case "draw-beams":
                return Beams.draw(mc.world);
            case "dimension":
                return String.valueOf(p.dimension == mc.world.dimension.id ? p.dimension : "itself " + p.dimension + ", its world "
                        + mc.world.dimension.id);
            case "selves": // how often this world lists a player of this client's own that is no longer it
                return String.valueOf(mc.world.players.stream().filter(each -> each != p
                        && ((net.minecraft.entity.Entity) each).removed).count());
            case "where": // the client's own place, and the screen before it
                return p.x + "," + p.y + "," + p.z + " health " + p.health + " screen " + (mc.screen == null ? "none"
                        : mc.screen.getClass().getName());
            case "particles":
                return Sights.particles(mc, i(f[1]), i(f[2]));
            case "effects": // the particles of mods that fly here, by kind
                return Sights.effects(mc);
            case "drops":
                return Sights.drops(mc.world, 0.5, Script.Y, 0.5);
            case "hold":
                game.hold(stack(f[1]));
                return "";
            case "give":
                game.give(i(f[1]), stack(f[2]));
                return "";
            case "cursor":
                game.cursor(stack(f[1]));
                return "";
            case "use":
                return String.valueOf(game.use(i(f[1]), i(f[2]), i(f[3]), i(f[4])));
            case "useitem":
                game.useItem();
                return "";
            case "declare": // the client tells the host which menu it has open at the end of its tick
                lazuria.multiplayer.game.joined.GuestSync.tick(mc);
                return "";
            case "startmining":
                game.startMining(i(f[1]), i(f[2]), i(f[3]), i(f[4]));
                button.hold(mc.interactionManager);
                return "";
            case "aim":
                game.aim(d(f[1]), d(f[2]), d(f[3]));
                ((LocalClientPlayerEntity) p).sendMovement(); // the host reads the look before the act that needs it
                return "";
            case "select":
                game.select(i(f[1]));
                return "";
            case "stopmining":
                game.stopMining();
                return "";
            case "mouse":
                return String.valueOf(mc.screen != null && taken(HostScreens.PRESSED, mc.screen.width / 2 + i(f[1]),
                        mc.screen.height / 2 + i(f[2]), i(f[3]), () -> game.mouse(i(f[1]), i(f[2]), i(f[3]))));
            case "type":
                return String.valueOf(mc.screen != null && taken(HostScreens.KEY, i(f[2]), i(f[1]), 0,
                        () -> game.typeKey(i(f[1]), (char) i(f[2]))));
            case "key":
                game.key(i(f[1]), f[2].equals("true"));
                return "";
            case "wheel":
                game.wheel(i(f[1]));
                return "";
            case "attack":
                return String.valueOf(game.attack(d(f[1]), d(f[2]), d(f[3])));
            case "mining":
                button.press(mc.interactionManager);
                boolean gone = game.mining(i(f[1]), i(f[2]), i(f[3]), i(f[4]));
                button.hold(mc.interactionManager);
                return String.valueOf(gone);
            case "enchant":
                game.enchant(i(f[1]), i(f[2]), i(f[3]));
                return "";
            case "click":
                game.click(i(f[1]), i(f[2]), f[3].equals("true"));
                return "";
            case "roll": // the list of Crafting Table II, as its screen's bar rolls it
                try {
                    p.menu.getClass().getMethod("updateVisibleSlots", float.class).invoke(p.menu, Float.parseFloat(f[1]));
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
                return "";
            case "close":
                game.closeScreen();
                return "";
            case "buttons":
                return mc.screen == null ? "" : ((java.util.List<?>) mc.screen.buttons).stream()
                        .filter(b -> b instanceof ButtonWidget).map(b -> String.valueOf(
                        ((ButtonWidget) b).id)).collect(Collectors.joining(" "));
            case "pile": // how many lie there, by this client; or, with a number, what its own copy of a machine leaves of them
                for (Object o : mc.world.entities) {
                    if (o instanceof net.minecraft.entity.ItemEntity && ((net.minecraft.entity.Entity) o).networkId == i(f[1])) {
                        net.minecraft.entity.ItemEntity pile = (net.minecraft.entity.ItemEntity) o;
                        if (f.length > 2) {
                            pile.item.size = i(f[2]);
                            pile.removed = pile.item.size == 0;
                        }
                        return String.valueOf(pile.item.size);
                    }
                }
                return "none";
            case "tab": // what the overlay writes in one frame, with the key up or down
                game.key(15, f[1].equals("true"));
                String written = Written.frame(mc);
                game.key(15, false);
                return written;
            case "engine": // a BuildCraft engine and its piston, on this client
                return StrokePlay.engine(mc.world.getBlockEntity(i(f[1]), i(f[2]), i(f[3])));
            case "say": // as typed in the chat, a command too
                ((LocalClientPlayerEntity) p).sendChat(String.join(" ", java.util.Arrays.asList(f).subList(1, f.length)));
                return "";
            case "names": // the 1.2.5 items a Beta mod of this client finds no name for
                return NamesPlay.nameless();
            case "recipes": // what this client's item list shows of the 1.2.5 mods' things
                return RecipeList.measured(mc);
            case "compass": // where this client's compass points
                net.minecraft.util.math.Vec3i spawn = mc.world.getSpawnPoint();
                return spawn.x + "," + spawn.y + "," + spawn.z;
            case "sky": // where this client's sun stands, and how dark it is
                return mc.world.getTimeOfDay(1.0F) + " " + mc.world.calculateAmbientDarkness(1.0F) + " "
                        + mc.stats.hasAchievement((net.minecraft.stat.achievement.AchievementStat) GiftPlay.constant(
                        "AetherAchievements", "defeatGold")) + " " + mc.world.dimension.getClass().getSimpleName();
            case "rides": // what the entity rides, on this client
                net.minecraft.entity.Entity rider = (net.minecraft.entity.Entity) ((java.util.List<?>) mc.world.entities).stream()
                        .filter(e -> ((net.minecraft.entity.Entity) e).networkId == i(f[1])).findFirst().orElse(null);
                return rider == null ? "is not there" : rider.vehicle == null ? "rides nothing" : "rides "
                        + rider.vehicle.networkId;
            case "creature": // what a mod's creature keeps, on this client
                return SettingsPlay.fields(((java.util.List<?>) mc.world.entities).stream().filter(e ->
                        ((net.minecraft.entity.Entity) e).networkId == i(f[1])).findFirst().orElse(null));
            case "fields": // what a mod's block entity keeps, on this client
                return SettingsPlay.fields(mc.world.getBlockEntity(i(f[1]), i(f[2]), i(f[3])));
            case "button":
                return String.valueOf(button(i(f[1])));
            case "interact":
                return String.valueOf(game.interact(d(f[1]), d(f[2]), d(f[3])));
            case "sneak": // the client tells the host as its next tick moves it; here at once, as single player's is
                p.input.sneaking = f[1].equals("true");
                mc.getNetworkHandler().sendPacket(new PlayerMovementActionPacket(p, p.input.sneaking ? 1 : 2));
                return "";
            case "drop":
                p.dropItem();
                return "";
            case "getup": // the button of the screen a sleeper sees
                mc.getNetworkHandler().sendPacket(new PlayerMovementActionPacket(p, 3));
                return "";
            case "respawn":
                p.respawn();
                mc.openScreen(null);
                return "";
            case "menu":
                return p.menu == p.playerMenu ? "none" : p.menu.getClass().getName() + " " + p.menu.slots.size();
            case "sample-screen": // draws what is open, as the client's frame does
                if (mc.screen != null) {
                    mc.screen.render(0, 0, 0.0F);
                }
                return "";
            case "saved":
                return Saved.value(mc.world.getBlockEntity(i(f[1]), i(f[2]), i(f[3])), f[4]);
            case "mines": // mines BLOCK: how much of it a tick of this player's digging takes, with what is in its hand
                return String.valueOf(DigPlay.speed(net.minecraft.block.Block.BY_ID[i(f[1])], mc.world, p));
            case "pictures": // each item of the item list, drawn in a slot, in a hand and on the ground
                return Pictures.all(mc);
            case "drawn":
                return Saved.value(Saved.drawn(mc.screen), f[1]);
            case "screen":
                return game.screen() == null ? "" : game.screen();
            case "chat": // the newest lines on the screen, newest first
                return Saved.chat(mc.gui);
            case "kept": // kept TYPE FIELD...: what a mod's class keeps here, a field of what the one before holds
                return f[1].equals("screen") ? Kept.in(mc.screen, f, 2) : Kept.of(f);
            case "texture": // texture TYPE FIELD: what a mod's moving texture keeps
                return Kept.in(Sights.texture(mc, f[1]), f, 2);
            case "time":
                return String.valueOf(mc.world.getTime());
            case "tags":
                return Tags.of(p);
            case "ground":
                return Tags.ground(mc.world);
            case "gauges":
                return Gauges.of(mc.world.getBlockEntity(i(f[1]), i(f[2]), i(f[3]))).entrySet().stream()
                        .map(gauge -> gauge.getKey() + "=" + gauge.getValue()).collect(Collectors.joining(" "));
            case "looks": // looks FROM-X Y Z TO-X Y Z: whether each machine there works, and its sides' pictures
                return LooksCheck.of(mc.world, new int[] {i(f[1]), i(f[2]), i(f[3])}, new int[] {i(f[4]), i(f[5]),
                        i(f[6])}, true).entrySet().stream().map(look -> look.getKey() + "=" + look.getValue())
                        .collect(Collectors.joining(" "));
            case "entities": // each entity but this player, by class and block
                return ((java.util.List<?>) mc.world.entities).stream().map(e -> (net.minecraft.entity.Entity) e)
                        .filter(e -> e != p).map(e -> (e instanceof net.minecraft.entity.mob.player.PlayerEntity
                                ? "player:" + ((net.minecraft.entity.mob.player.PlayerEntity) e).name
                                : e.getClass().getName()) + "@" + (int) Math.floor(e.x) + "," + (int) Math.floor(e.z))
                        .collect(Collectors.joining(" "));
            case "items": // each item on the ground: its number, place and age, and whether that number and a chunk have it
                return ((java.util.List<?>) mc.world.entities).stream().filter(e -> e instanceof net.minecraft.entity.ItemEntity)
                        .map(e -> (net.minecraft.entity.ItemEntity) e).map(e -> e.networkId + "@" + e.x + "," + e.y + "," + e.z
                                + " age " + e.ticks + (((net.minecraft.client.world.MultiplayerWorld) mc.world)
                                .getEntity(e.networkId) == e ? "" : " NOT ITS NUMBER'S") + (e.removed ? " removed" : ""))
                        .collect(Collectors.joining("; "));
            case "size": // how much the store at a place holds, which many mods ask of an inner machine
                return Saved.size(mc.world.getBlockEntity(i(f[1]), i(f[2]), i(f[3])));
            case "blocks": // blocks FROM-X Y FROM-Z TO: one layer of a square, as this client has it
                StringBuilder layer = new StringBuilder();
                for (int x = i(f[1]); x <= i(f[4]); x++) {
                    for (int z = i(f[3]); z <= i(f[4]); z++) {
                        layer.append(mc.world.getBlock(x, i(f[2]), z)).append(':').append(mc.world.getBlockMetadata(x,
                                i(f[2]), z)).append(' ');
                    }
                }
                return layer.toString();
            case "layer": // layer Y FROM-X FROM-Z TO-X TO-Z: the same of any width
                StringBuilder wide = new StringBuilder();
                for (int x = i(f[2]); x <= i(f[4]); x++) {
                    for (int z = i(f[3]); z <= i(f[5]); z++) {
                        wide.append(mc.world.getBlock(x, i(f[1]), z)).append(':').append(mc.world.getBlockMetadata(x, i(f[1]), z)).append(' ');
                    }
                }
                return wide.toString();
            case "dead": // whether the screen that offers the way back to life is open
                return String.valueOf(mc.screen instanceof net.minecraft.client.gui.screen.DeathScreen);
            case "own": // its own inventory's screen, as the inventory key opens it
                mc.openScreen(new net.minecraft.client.gui.screen.inventory.menu.SurvivalInventoryScreen(p));
                return "";
            case "listed": // how many items How Many Items lists, and how many of them are kept out of the game
                return listed();
            case "lists": // every kind the 1.2.5 mods give, and whether How Many Items shows it, into a file of this client's
                return ItemLists.of(f[1]);
            case "sides": // sides X Y Z: the picture of each side of the block there
                return Bits.sides(mc, i(f[1]), i(f[2]), i(f[3]));
            case "bits": // bits X Y Z: what flies off the block there, and from which files it is drawn
                return Bits.of(mc, i(f[1]), i(f[2]), i(f[3]));
            case "why": // the open screen and what it says: why this client is not in the world
                return said(mc.screen);
            case "slots":
                return game.menu().stream().map(HostedGame::text).collect(Collectors.joining(" "));
            case "inventory":
                return game.inventory().stream().map(HostedGame::text).collect(Collectors.joining(" ")) + " "
                        + HostedGame.text(game.cursorStack());
            case "trace": // trace FILE x y z, the box and whether the player too: what this client shows there
                views = new Views(game, f[1], Arrays.stream(f, 2, 5).mapToInt(Integer::parseInt).toArray(),
                        Arrays.stream(f, 5, 11).mapToInt(Integer::parseInt).toArray(), f[11].equals("true"));
                return "";
            case "sample":
                views.sample(i(f[1]));
                return "";
            case "close-trace":
                views.close();
                return "";
            default:
                throw new IllegalArgumentException(String.join(" ", f));
        }
    }

    /** The driver presses a button without the mouse; the host hears of it as of the mouse's click on it. */
    private boolean button(int id) {
        for (Object o : mc.screen == null ? java.util.Collections.emptyList() : mc.screen.buttons) {
            ButtonWidget button = (ButtonWidget) o;
            if (button.id == id) {
                return taken(HostScreens.PRESSED, button.x + 2, button.y + 2, 0, () -> game.button(id));
            }
        }
        return game.button(id);
    }

    /** The act on the open screen, done as the client's own input to it is. */
    private boolean taken(int kind, int a, int b, int c, java.util.function.BooleanSupplier act) {
        boolean[] answer = new boolean[1];
        if (!HostScreens.input(mc.screen, kind, a, b, c, () -> answer[0] = act.getAsBoolean())) {
            answer[0] = act.getAsBoolean();
        }
        return answer[0];
    }

    /** The parts of flying ships here with their places, and how many of them are drawn: have their ship's small world. */
    private static String ship(net.minecraft.world.World world) {
        int parts = 0;
        int drawn = 0;
        StringBuilder at = new StringBuilder();
        for (Object each : world.entities) {
            if (each.getClass().getName().startsWith("Zeppelin.")) {
                parts++;
                net.minecraft.entity.Entity part = (net.minecraft.entity.Entity) each;
                at.append(' ').append(part.networkId).append('@').append(part.x).append(',').append(part.y).append(',').append(part.z);
                try {
                    net.minecraft.client.render.entity.EntityRenderDispatcher.INSTANCE.render(part, 1.0F);
                    drawn += each.getClass().getMethod("getGrid").invoke(each) == null ? 0 : 1;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    return "fails: " + (error.getCause() == null ? error : error.getCause()) + ";";
                }
            }
        }
        return parts + " parts, " + drawn + " drawn;" + at;
    }

    private static String listed() {
        try {
            java.util.List<?> all = (java.util.List<?>) Class.forName("hmi.Utils").getMethod("itemList").invoke(null);
            long out = all.stream().filter(s -> lazuria.core.KeptOut.contains(((net.minecraft.item.ItemStack) s).id)).count();
            return all.size() + " " + out;
        } catch (ClassNotFoundException none) {
            return "0 0";
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The screen's class and each line of text it holds. */
    private static String said(Object screen) {
        StringBuilder out = new StringBuilder(screen == null ? "no screen" : screen.getClass().getName());
        for (java.lang.reflect.Field field : screen == null ? new java.lang.reflect.Field[0]
                : screen.getClass().getDeclaredFields()) {
            if (field.getType() == String.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                try {
                    field.setAccessible(true);
                    out.append(" | ").append(field.get(screen));
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        return out.toString();
    }

    private net.minecraft.network.Connection connection() {
        for (java.lang.reflect.Field field : net.minecraft.client.network.handler.ClientNetworkHandler.class
                .getDeclaredFields()) {
            if (field.getType() == net.minecraft.network.Connection.class) {
                try {
                    field.setAccessible(true);
                    return (net.minecraft.network.Connection) field.get(mc.getNetworkHandler());
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        throw new IllegalStateException("a client with no connection");
    }

    private static double d(String s) {
        return Double.parseDouble(s);
    }

    private static int i(String s) {
        return Integer.parseInt(s);
    }

    /** {@code id:damage*count}, or {@code -} for none. */
    private static int[] stack(String s) {
        if (s.equals("-")) {
            return null;
        }
        String[] f = s.split("[:*]");
        return new int[] {i(f[0]), i(f[1]), i(f[2])};
    }
}
