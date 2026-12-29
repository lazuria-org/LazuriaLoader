package lazuria.tests.accept.guest;

import java.io.PrintStream;

/**
 * A lazuria-loader client with no window that joins a host ({@code accept.server}, {@code accept.port}) as
 * {@code accept.player} once the file {@code accept.connect} exists (when set), or plays the single-player world
 * {@code accept.world} (seed {@code accept.seed}) when that is set, walks to {@code accept.stand},
 * stays {@code accept.ticks} ticks in the world, writes its view of the trace box to {@code accept.blocks}, then
 * quits. Its actions and trace come from the loader's proof hooks ({@code lazuria.host.script},
 * {@code host.trace}). Written in Feather names and remapped to the client's official names.
 */
public final class AcceptGuest extends net.minecraft.client.Minecraft {
    private static final PrintStream OUT = System.out;
    private final int ticks = Integer.getInteger("accept.ticks", 600);
    private int inWorld;
    private int waiting;
    private double[] stand = stand();
    /** The block centre the player walks to now, on its way to {@link #stand} or a drop. */
    private double[] waypoint;
    /** How far from its block the way to a place is searched. */
    private static final int REACH = 16;
    private int collect = Integer.getInteger("accept.collect", 0);

    private AcceptGuest(java.awt.Canvas canvas) {
        super(null, canvas, null, 854, 480, false);
    }

    private lazuria.tests.accept.guest.together.JoinedSide together;

    /** One tick of a play the host's case conducts ({@code accept.together}: the port it listens on). */
    private void together() {
        try {
            if (together == null) {
                together = new lazuria.tests.accept.guest.together.JoinedSide(this, () -> super.tick());
            }
            together.tick();
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    /**
     * A busy machine runs several ticks between two frames, and a mod's hook that runs with each frame (Thaumcraft's own
     * tick) misses what the first of them left. A frame follows each tick here, as on a client that keeps up.
     */
    private void drawAfterThis() {
        for (java.lang.reflect.Field field : net.minecraft.client.Minecraft.class.getDeclaredFields()) {
            if (field.getType() == net.minecraft.client.TickTimer.class) {
                field.setAccessible(true);
                try {
                    ((net.minecraft.client.TickTimer) field.get(this)).ticksThisFrame = 0;
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
    }

    @Override
    public void tick() {
        drawAfterThis();
        if (System.getProperty("accept.together") != null && System.getProperty("accept.world") == null) {
            together();
            return;
        }
        if (scenario != null && world == null) { // a mod left the world on a thrown tick: the case cannot go on
            OUT.println("GUEST case failed: the world closed while the case played");
            OUT.flush();
            Runtime.getRuntime().halt(7);
        }
        if (scenario != null) {
            scenario.beforeTick();
        }
        super.tick();
        String solo = System.getProperty("accept.world");
        if ((world == null || player == null) && solo != null) {
            if (++waiting == 40) {
                interactionManager = new net.minecraft.client.SurvivalInteractionManager(this);
                startGame(solo, solo, Long.getLong("accept.seed", 0L));
                openScreen(null); // as the world list leaves the title screen: a screen left open pauses the world
            }
            return;
        }
        if (world == null || player == null) {
            String connect = System.getProperty("accept.connect");
            if (waiting == 0 && connect != null && !new java.io.File(connect).exists()) {
                return;
            }
            if (++waiting == 40) {
                openScreen(new net.minecraft.client.gui.screen.ConnectScreen(this,
                        System.getProperty("accept.server", "127.0.0.1"), Integer.getInteger("accept.port", 25565)));
            }
            if (waiting > 2400) {
                OUT.println("GUEST never joined");
                OUT.flush();
                Runtime.getRuntime().halt(6);
            }
            return;
        }
        if (++inWorld == 1) {
            OUT.println("GUEST joined as " + player.name + " at " + player.x + " " + player.y + " " + player.z);
        }
        if (!System.getProperty("accept.scenario", "").isEmpty()) {
            scenario();
            return;
        }
        if (System.getProperty("accept.tour") != null && !touring()) {
            return;
        }
        if (inWorld >= 40 && stand != null && tour == null) {
            player.pitch = 90.0F; // looking down: what the host's give command drops lands at its feet
            if (step(stand[0], stand[1])) {
                OUT.println("GUEST stands at " + player.x + " " + player.y + " " + player.z);
                stand = null;
            }
        }
        if (inWorld >= collect && collect > 0) {
            collect();
        }
        if (inWorld == 60 && System.getProperty("accept.place") != null) {
            place(System.getProperty("accept.place"));
        }
        String[] uses = System.getProperty("accept.use", "").split(",");
        int turn = (inWorld - 80) / 20;
        if (inWorld >= 80 && (inWorld - 80) % 20 == 0 && turn < uses.length && !uses[turn].isEmpty()) {
            use(uses[turn]);
        }
        if (mining >= 0) {
            mine();
        }
        if (inWorld >= ticks) {
            saved("placed", 0);
            saved("beside", 1);
            carts();
            mobs();
            dumpBlocks();
            probeBlocks();
            OUT.println("GUEST done " + inWorld);
            if (getNetworkHandler() != null) {
                getNetworkHandler().sendPacketAndDisconnect(new net.minecraft.network.packet.DisconnectPacket("Quitting"));
            }
            OUT.flush();
            pause(500);
            Runtime.getRuntime().halt(0);
        }
    }

    private Tour tour;

    /** One tick of {@code accept.tour}; true once it is over, which ends the client's stay. */
    private boolean touring() {
        try {
            tour = tour == null ? new Tour(System.getProperty("accept.tour")) : tour;
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
        if (inWorld < 60 || !tour.tick(this)) {
            return false;
        }
        inWorld = ticks;
        return true;
    }

    /** The oracle case {@code accept.scenario} this client plays, once it has been in its world 40 ticks. */
    private lazuria.tests.accept.guest.scenario.Scenario scenario;
    private lazuria.tests.accept.guest.scenario.NamedGame named;

    /**
     * One tick of the oracle case {@code accept.scenario}, trace to {@code accept.trace}: the same driver the
     * original 1.2.5 client plays it with ({@code src/playtest/probes/oracle125}); prints {@code GUEST done} and quits at
     * its end.
     */
    private void scenario() {
        if (inWorld < 40) {
            PackPlay.closeNotice(this); // the world runs while the case waits: a mod's first-tick gift comes now
            return;
        }
        try {
            if (scenario == null) {
                named = new lazuria.tests.accept.guest.scenario.NamedGame(this);
                if (System.getProperty("accept.tables") != null) {
                    Tables.write(System.getProperty("accept.tables"));
                }
                Slots.wrong().forEach(pair -> OUT.println("GUEST slot " + pair));
                if (!Boolean.getBoolean("accept.keep")) { // a world opened again: what the player carries is asked
                    PackPlay.emptyInventory(this);
                }
                java.nio.file.Path game = java.nio.file.Paths.get(System.getProperty("accept.trace"))
                        .resolveSibling(".minecraft");
                OwnNumbers.tell(System.getProperty("accept.original"), game);
                scenario = new lazuria.tests.accept.guest.scenario.Scenario(named, PackPlay.translate(
                        System.getProperty("accept.scenario"), System.getProperty("accept.trace"), game),
                        System.getProperty("accept.trace"));
            }
            if (scenario.tick()) {
                PackPlay.traced(System.getProperty("accept.trace"), named::itemName);
                if (Boolean.getBoolean("accept.save")) { // as leaving the world does: it is opened again
                    world.save(true, null);
                }
                OUT.println("GUEST done " + inWorld);
                OUT.flush();
                Runtime.getRuntime().halt(0);
            }
        } catch (java.io.IOException | RuntimeException error) {
            OUT.println("GUEST case failed: " + error);
            error.printStackTrace(OUT);
            OUT.flush();
            Runtime.getRuntime().halt(7);
        }
    }

    /**
     * One walking step of at most 0.25 blocks toward {@code x}, {@code z} on flat ground, as the player's own move
     * (a joining player lands up to 10 blocks off the spawn, and the host refuses a jump); true once there. The
     * way goes from block centre to block centre around what the player would bump into ({@link #next}): the
     * scene's blocks on the pad can stand in a straight line's way, depending on where the player landed.
     */
    private boolean step(double x, double z) {
        if (waypoint == null) {
            waypoint = next(x, z);
        }
        if (walk(waypoint[0], waypoint[1])) {
            if (near(x, z)) {
                waypoint = null;
                return true;
            }
            waypoint = next(x, z);
            walk(waypoint[0], waypoint[1]);
        }
        return false;
    }

    /** One straight step of at most 0.25 blocks toward {@code x}, {@code z}; true once there. */
    private boolean walk(double x, double z) {
        double dx = x - player.x;
        double dz = z - player.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.01) {
            return true;
        }
        double step = Math.min(0.25, distance) / distance;
        player.setPosition(player.x + dx * step, player.y, player.z + dz * step);
        return false;
    }

    private boolean near(double x, double z) {
        return Math.abs(x - player.x) < 0.01 && Math.abs(z - player.z) < 0.01;
    }

    /**
     * Where to walk next on the way to {@code x}, {@code z}: the player's own block centre first, then the next
     * block centre of the shortest way through blocks the player fits in at its height (a search within
     * {@link #REACH} blocks), the place itself from its block, or straight there when no way is found.
     */
    private double[] next(double x, double z) {
        int sx = (int) Math.floor(player.x);
        int sz = (int) Math.floor(player.z);
        int tx = (int) Math.floor(x);
        int tz = (int) Math.floor(z);
        int size = 2 * REACH + 1;
        if (!near(sx + 0.5, sz + 0.5) && !(sx == tx && sz == tz)) {
            return new double[] {sx + 0.5, sz + 0.5};
        }
        if (sx == tx && sz == tz || Math.abs(tx - sx) > REACH || Math.abs(tz - sz) > REACH) {
            return new double[] {x, z};
        }
        int[] from = new int[size * size];
        java.util.Arrays.fill(from, -1);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        int start = REACH * size + REACH;
        int end = (tx - sx + REACH) * size + tz - sz + REACH;
        from[start] = start;
        queue.add(start);
        while (!queue.isEmpty() && from[end] < 0) {
            int cell = queue.poll();
            int cx = cell / size;
            int cz = cell % size;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = cx + d[0];
                int nz = cz + d[1];
                int n = nx * size + nz;
                if (nx >= 0 && nz >= 0 && nx < size && nz < size && from[n] < 0 && fits(sx + nx - REACH, sz + nz - REACH)) {
                    from[n] = cell;
                    queue.add(n);
                }
            }
        }
        if (from[end] < 0) {
            return new double[] {x, z};
        }
        int cell = end;
        while (from[cell] != start) {
            cell = from[cell];
        }
        return cell == end ? new double[] {x, z} : new double[] {sx + cell / size - REACH + 0.5, sz + cell % size - REACH + 0.5};
    }

    /**
     * Whether the player, at its height, fits at the centre of the block column {@code x}, {@code z} with ground
     * under it: a walk over a hole drops the player into it, out of the path's height.
     */
    private boolean fits(int x, int z) {
        net.minecraft.util.math.Box there = player.shape.moved(x + 0.5 - player.x, 0.0, z + 0.5 - player.z);
        return world.getCollisions(player, there).isEmpty()
                && !world.getCollisions(player, there.moved(0.0, -0.5, 0.0)).isEmpty();
    }

    /**
     * From tick {@code accept.collect}: walks to the nearest dropped item within 5 blocks until none is left, as a
     * player walks over its drop: where a broken block's item lands is random, and only a player near it picks it up.
     */
    private void collect() {
        net.minecraft.entity.Entity nearest = null;
        for (Object o : world.entities) {
            net.minecraft.entity.Entity e = (net.minecraft.entity.Entity) o;
            if (e instanceof net.minecraft.entity.ItemEntity && player.squaredDistanceTo(e) < 25.0
                    && (nearest == null || player.squaredDistanceTo(e) < player.squaredDistanceTo(nearest))) {
                nearest = e;
            }
        }
        if (nearest == null) {
            OUT.println("GUEST collected at " + player.x + " " + player.y + " " + player.z);
            collect = 0;
            return;
        }
        step(nearest.x, nearest.z);
    }

    /**
     * Every block of the trace box ({@code lazuria.host.trace-box}) as this client's world shows it, one
     * {@code x y z id meta} line each, to {@code accept.blocks}: where a trace's block hash differs, the acceptance
     * names the cells.
     */
    private void dumpBlocks() {
        String file = System.getProperty("accept.blocks");
        if (file == null) {
            return;
        }
        String[] p = System.getProperty("lazuria.host.trace-box").split(",");
        int[] b = new int[6];
        for (int i = 0; i < 6; i++) {
            b[i] = Integer.parseInt(p[i].trim());
        }
        StringBuilder out = new StringBuilder();
        for (int x = b[0]; x <= b[3]; x++) {
            for (int z = b[2]; z <= b[5]; z++) {
                for (int y = b[1]; y <= b[4]; y++) {
                    out.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(world.getBlock(x, y, z))
                            .append(' ').append(world.getBlockMetadata(x, y, z)).append('\n');
                }
            }
        }
        try {
            java.nio.file.Files.write(java.nio.file.Paths.get(file), out.toString().getBytes("UTF-8"));
        } catch (java.io.IOException error) {
            OUT.println("GUEST could not write " + file + ": " + error);
        }
    }

    /** Where {@code accept.place} puts its block: two blocks east of the player's feet. */
    private int[] placed;

    /**
     * {@code accept.place=<id>:<meta>}: sets that block two blocks east of the player ({@code accept.away} blocks
     * when set, with {@code accept.clear} blocks around it emptied over a stone floor), which turns to look at
     * it, puts five cobblestone in its first slot when it is an inventory, and prints
     * {@code GUEST placed <id> <block entity>}.
     */
    private void place(String what) {
        String[] f = what.split(":");
        placed = new int[] {(int) Math.floor(player.x) + Integer.getInteger("accept.away", 2),
            (int) Math.floor(player.y - player.eyeHeight),
            (int) Math.floor(player.z)};
        player.yaw = -90.0F;
        player.pitch = 20.0F;
        int clear = Integer.getInteger("accept.clear", 0);
        for (int dx = -clear; dx <= clear; dx++) { // room around the place: air over a stone floor
            for (int dz = -clear; dz <= clear; dz++) {
                world.setBlock(placed[0] + dx, placed[1] - 1, placed[2] + dz, 1);
                for (int dy = 0; dy < 5; dy++) {
                    world.setBlock(placed[0] + dx, placed[1] + dy, placed[2] + dz, 0);
                }
            }
        }
        world.setBlockWithMetadata(placed[0], placed[1], placed[2], Integer.parseInt(f[0]), Integer.parseInt(f[1]));
        net.minecraft.block.entity.BlockEntity entity = world.getBlockEntity(placed[0], placed[1], placed[2]);
        if (entity instanceof net.minecraft.inventory.Inventory) {
            ((net.minecraft.inventory.Inventory) entity).setItem(0, new net.minecraft.item.ItemStack(4, 5, 0));
        }
        String beside = System.getProperty("accept.beside");
        if (beside != null) {
            String[] b = beside.split(":");
            world.setBlockWithMetadata(placed[0] + 1, placed[1], placed[2], Integer.parseInt(b[0]), Integer.parseInt(b[1]));
        }
        String fill = System.getProperty("accept.fill");
        if (fill != null && entity instanceof net.minecraft.inventory.Inventory) {
            String[] f2 = fill.split(":");
            ((net.minecraft.inventory.Inventory) entity).setItem(Integer.parseInt(f2[0]),
                    new net.minecraft.item.ItemStack(Integer.parseInt(f2[1]), Integer.parseInt(f2[2]), 0));
        }
        OUT.println("GUEST placed " + world.getBlock(placed[0], placed[1], placed[2]) + " " + describe(entity));
    }

    /**
     * {@code GUEST saved <what> <block id> <name>=<value>...}: the save data of the block entity of the placed block
     * ({@code east} 0) or of the block {@code accept.beside} set east of it (1), when there is one.
     */
    private void saved(String what, int east) {
        net.minecraft.block.entity.BlockEntity entity = placed == null || east > 0
                && System.getProperty("accept.beside") == null ? null
                : world.getBlockEntity(placed[0] + east, placed[1], placed[2]);
        if (entity != null) {
            net.minecraft.nbt.NbtCompound data = new net.minecraft.nbt.NbtCompound();
            entity.writeNbt(data);
            StringBuilder line = new StringBuilder();
            for (Object element : data.getValues()) {
                net.minecraft.nbt.NbtElement value = (net.minecraft.nbt.NbtElement) element;
                line.append(' ').append(value.getName()).append('=').append(value);
            }
            OUT.println("GUEST saved " + what + " " + world.getBlock(placed[0] + east, placed[1], placed[2]) + line);
        }
    }

    /**
     * {@code accept.use=<item translation key>}: right-clicks the placed block's top with that item, as a
     * single-player click does, and prints {@code GUEST used <key> <answer> <block id> <block entity>}. The item may be
     * named by its number ({@code 205}, {@code 205#12} with a damage); {@code <what>@<dx>:<dy>:<dz>} clicks the block
     * that far from the placed one, and {@code push@...} pushes the minecart nearest that place east
     * ({@code GUEST pushed <cart class> <x> <y> <z>}).
     */
    private void use(String token) {
        int at = token.indexOf('@');
        String key = at < 0 ? token : token.substring(0, at);
        int[] target = placed == null ? null : placed.clone();
        if (at >= 0 && target != null) {
            String[] d = token.substring(at + 1).split(":");
            for (int i = 0; i < 3; i++) {
                target[i] += Integer.parseInt(d[i]);
            }
        }
        if (key.startsWith("mine:")) {
            startMining(key.substring(5));
            return;
        } else if (key.equals("push") && target != null) {
            push(target);
            return;
        }
        net.minecraft.item.ItemStack stack = stack(key);
        if (stack == null && !key.equals("hand") || target == null) {
            OUT.println("GUEST used " + key + " missing");
            return;
        }
        player.inventory.items[player.inventory.selectedSlot] = stack;
        boolean answer = interactionManager.useBlock(player, world, stack, target[0], target[1], target[2], 1);
        OUT.println("GUEST used " + key + " " + answer + " " + world.getBlock(target[0], target[1], target[2]) + " "
                + describe(world.getBlockEntity(target[0], target[1], target[2])) + " above="
                + world.getBlock(target[0], target[1] + 1, target[2]) + " " + describe(world.getBlockEntity(target[0],
                target[1] + 1, target[2])) + " screen=" + (screen == null ? "none" : screen.getClass().getName()));
    }

    /** The stack an item key names: a translation key, or a number with an optional {@code #damage}. */
    private static net.minecraft.item.ItemStack stack(String key) {
        if (!key.isEmpty() && Character.isDigit(key.charAt(0))) {
            String[] f = key.split("#");
            int id = Integer.parseInt(f[0]);
            return net.minecraft.item.Item.BY_ID[id] == null ? null
                    : new net.minecraft.item.ItemStack(id, 1, f.length > 1 ? Integer.parseInt(f[1]) : 0);
        }
        for (net.minecraft.item.Item candidate : net.minecraft.item.Item.BY_ID) {
            if (candidate != null && key.equals(candidate.getTranslationKey())) {
                return new net.minecraft.item.ItemStack(candidate);
            }
        }
        return null;
    }

    /** Pushes the minecart nearest a place east, as a player walking into it does over a few ticks. */
    private void push(int[] target) {
        net.minecraft.entity.vehicle.MinecartEntity nearest = null;
        for (Object entity : world.entities) {
            if (entity instanceof net.minecraft.entity.vehicle.MinecartEntity) {
                net.minecraft.entity.vehicle.MinecartEntity cart = (net.minecraft.entity.vehicle.MinecartEntity) entity;
                if (nearest == null || cart.squaredDistanceTo(target[0] + 0.5, target[1] + 0.5, target[2] + 0.5)
                        < nearest.squaredDistanceTo(target[0] + 0.5, target[1] + 0.5, target[2] + 0.5)) {
                    nearest = cart;
                }
            }
        }
        if (nearest == null) {
            OUT.println("GUEST pushed none");
            return;
        }
        nearest.velocityX += 0.3;
        OUT.println("GUEST pushed " + nearest.getClass().getName() + " " + nearest.x + " " + nearest.y + " " + nearest.z);
    }

    /**
     * {@code GUEST mob <class> <x> <y> <z> <health>} for each mod mob of the world (its class in a package of its
     * own), then {@code GUEST drew <class>} once the entity renderer drew it a frame (null GL), or
     * {@code GUEST draw failed <class>: <error>}.
     */
    private void mobs() {
        for (Object entity : new java.util.ArrayList<Object>(world.entities)) {
            String type = entity.getClass().getName();
            if (!(entity instanceof net.minecraft.entity.mob.MobEntity) || type.indexOf('.') < 0
                    || type.startsWith("net.minecraft.")) {
                continue;
            }
            net.minecraft.entity.mob.MobEntity mob = (net.minecraft.entity.mob.MobEntity) entity;
            OUT.println("GUEST mob " + mob.getClass().getName() + " " + mob.x + " " + mob.y + " " + mob.z + " "
                    + mob.health);
            try {
                net.minecraft.client.render.entity.EntityRenderDispatcher.INSTANCE.render(mob, 1.0F);
                OUT.println("GUEST drew " + mob.getClass().getName());
            } catch (RuntimeException | LinkageError error) {
                OUT.println("GUEST draw failed " + mob.getClass().getName() + ": " + error);
                error.printStackTrace(OUT);
            }
        }
    }

    /** {@code GUEST cart <class> <x> <y> <z> <velocity x>} for each minecart of the world. */
    private void carts() {
        for (Object entity : world.entities) {
            if (entity instanceof net.minecraft.entity.vehicle.MinecartEntity) {
                net.minecraft.entity.vehicle.MinecartEntity cart = (net.minecraft.entity.vehicle.MinecartEntity) entity;
                OUT.println("GUEST cart " + cart.getClass().getName() + " " + cart.x + " " + cart.y + " " + cart.z + " "
                        + cart.velocityX);
            }
        }
    }

    /** Ticks spent mining the placed block, or -1 while none is mined; the item key held. */
    private int mining = -1;
    private String miningKey;

    /**
     * {@code accept.use=mine:<item translation key>}: holds that item (or nothing, for {@code hand}) and
     * starts mining the placed block as single player's left button does; each tick then mines on.
     */
    private void startMining(String key) {
        net.minecraft.item.Item item = null;
        for (net.minecraft.item.Item candidate : net.minecraft.item.Item.BY_ID) {
            item = candidate != null && key.equals(candidate.getTranslationKey()) ? candidate : item;
        }
        if (item == null && !key.equals("hand") || placed == null) {
            OUT.println("GUEST mined " + key + " missing");
            return;
        }
        player.inventory.items[player.inventory.selectedSlot] = item == null ? null
                : new net.minecraft.item.ItemStack(item);
        miningKey = key;
        mining = 0;
        aim();
        interactionManager.startMiningBlock(placed[0], placed[1], placed[2], 1);
    }

    /**
     * Turns the player to the middle of the placed block's shape, as a player mining it looks at it: a block
     * of parts (RedPower's) asks which part the player's look meets, and a thin one lies below the look
     * {@link #place} sets.
     */
    private void aim() {
        net.minecraft.block.Block block = net.minecraft.block.Block.BY_ID[world.getBlock(placed[0], placed[1],
                placed[2])];
        double y = placed[1] + 0.5;
        if (block != null) {
            block.updateShape(world, placed[0], placed[1], placed[2]);
            y = placed[1] + (block.minY + block.maxY) / 2;
        }
        double dx = placed[0] + 0.5 - player.x;
        double dy = y - player.y;
        double dz = placed[2] + 0.5 - player.z;
        player.yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        player.pitch = (float) -(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI);
        player.lastYaw = player.yaw;
        player.lastPitch = player.pitch;
    }

    /**
     * One tick of mining; once the block is gone (or after 600 ticks) prints
     * {@code GUEST mined <key> <ticks> <block now> drops=<item ids near it>}.
     */
    private void mine() {
        if (world.getBlock(placed[0], placed[1], placed[2]) != 0 && ++mining < 600) {
            interactionManager.tickBlockMining(placed[0], placed[1], placed[2], 1);
            return;
        }
        StringBuilder drops = new StringBuilder();
        for (Object entity : world.entities) {
            if (entity instanceof net.minecraft.entity.ItemEntity) {
                net.minecraft.entity.ItemEntity item = (net.minecraft.entity.ItemEntity) entity;
                if (Math.abs(item.x - placed[0]) < 3 && Math.abs(item.z - placed[2]) < 3) {
                    drops.append(drops.length() == 0 ? "" : ",").append(item.item.id).append('x').append(item.item.size);
                }
            }
        }
        OUT.println("GUEST mined " + miningKey + " " + mining + " " + world.getBlock(placed[0], placed[1], placed[2])
                + " drops=" + (drops.length() == 0 ? "none" : drops.toString()));
        mining = -1;
    }

    /** A block entity's class and, for an inventory, its first slot as {@code id x count}. */
    private static String describe(net.minecraft.block.entity.BlockEntity entity) {
        if (!(entity instanceof net.minecraft.inventory.Inventory)) {
            return entity == null ? "none" : entity.getClass().getName();
        }
        net.minecraft.item.ItemStack first = ((net.minecraft.inventory.Inventory) entity).getItem(0);
        return entity.getClass().getName() + " slot0=" + (first == null ? "empty" : first.id + "x" + first.size);
    }

    /** {@code GUEST block <id> <class> <translated name>} for each id of {@code accept.probe-blocks}. */
    private static void probeBlocks() {
        String ids = System.getProperty("accept.probe-blocks");
        for (String id : ids == null ? new String[0] : ids.split(",")) {
            net.minecraft.block.Block block = net.minecraft.block.Block.BY_ID[Integer.parseInt(id.trim())];
            OUT.println("GUEST block " + id.trim() + " " + (block == null ? "none" : block.getClass().getName() + " "
                    + net.minecraft.locale.Language.getInstance().translate(block.getTranslationKey() + ".name")));
        }
    }

    private static double[] stand() {
        String value = System.getProperty("accept.stand");
        if (value == null) {
            return null;
        }
        String[] xz = value.split(",");
        return new double[] {Double.parseDouble(xz[0]), Double.parseDouble(xz[1])};
    }

    @Override
    public void handleCrash(net.minecraft.util.crash.CrashReport report) {
        OUT.println("GUEST crashed: " + report.description);
        report.exception.printStackTrace(OUT);
        OUT.flush();
        if (together != null) {
            together.failed(report.exception); // one the play asked for: its game is over, its player's machine is not
        }
        Runtime.getRuntime().halt(3);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) {
        java.awt.Canvas canvas = new java.awt.Canvas();
        canvas.setSize(854, 480);
        AcceptGuest mc = new AcceptGuest(canvas);
        mc.session = new net.minecraft.client.Session(System.getProperty("accept.player", "Guest"), "-");
        Thread thread = new Thread(mc, "Minecraft main thread");
        thread.setUncaughtExceptionHandler((failed, error) -> {
            OUT.println("GUEST uncaught in " + failed.getName());
            error.printStackTrace(OUT);
            OUT.flush();
            Runtime.getRuntime().halt(4);
        });
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        Runtime.getRuntime().halt(5);
    }
}
