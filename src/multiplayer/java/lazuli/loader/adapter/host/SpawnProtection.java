package lazuli.loader.adapter.host;

/**
 * The official server's spawn protection, on a dedicated host. A player who is not an operator
 * neither starts digging nor uses a block (placing included) whose larger of the x and z distances
 * to the world's spawn is at most the radius, and a bucket does not take or pour there. Beta has
 * no {@code server.properties} key for it: the radius is {@code host.spawn_protection} in
 * {@code lazuria.toml}, 16 by default (the official server's fixed radius), 0 for none. A LAN
 * host is a single-player world and never protects its spawn.
 */
public final class SpawnProtection {
    /** The official server's radius. */
    public static final int VANILLA_RADIUS = 16;

    private SpawnProtection() {
    }

    /** The radius a host in this {@code host.mode} applies, from the configured value; 0 for none. */
    public static int radius(String mode, String configured) {
        if (!mode.equals("dedicated")) {
            return 0;
        }
        int radius = Integer.parseInt(configured);
        if (radius < 0) {
            throw new IllegalArgumentException("host.spawn_protection is 0 (none) or a radius in blocks, not " + radius);
        }
        return radius;
    }

    /**
     * Whether a dig start or a block use at x, z is refused. As on the official server, an operator
     * and a world other than the overworld (the Nether) are not protected.
     */
    public static boolean refusesAction(int radius, boolean op, int dimension, int x, int z, int spawnX, int spawnZ) {
        return dimension == 0 && refusesBucket(radius, op, x, z, spawnX, spawnZ);
    }

    /**
     * Whether a bucket's take or pour at x, z is refused. The official server checks it on its world
     * in every dimension, against that world's spawn; an operator is not protected.
     */
    public static boolean refusesBucket(int radius, boolean op, int x, int z, int spawnX, int spawnZ) {
        if (radius <= 0 || op) {
            return false;
        }
        long distance = Math.max(Math.abs((long) x - spawnX), Math.abs((long) z - spawnZ));
        return distance <= radius;
    }
}
