package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;

/**
 * The screens that a Beta mod's creature opens for the guest that uses something on it: to name a horse, to train a guinea
 * pig. What the guest types and presses there must be so in the host's creature, as in its own.
 */
final class CreaturesPlay extends Script {
    private static final String[] CREATURES = {"CREEPSEntityCamel", "CREEPSEntityRocketGiraffe", "CREEPSEntityGuineaPig",
        "CREEPSEntityHotdog", "CREEPSEntitySneakySal", "CREEPSEntitySnowDevil", "EntityBigCat", "EntityDolphin", "EntityHorse",
        "EntityKitty", "EntityShark"};
    /** What such a creature keeps of being somebody's: set, as days of feeding would. */
    private static final List<String> OWNED = Arrays.asList("tamed", "adult", "ishorseadult", "isTamed", "istamed", "used");
    private final Mate a;
    private Entity creature;
    private String screen = "";

    CreaturesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 6.5, 6.5);
        then(this::floor);
        rest(70);
        then(() -> { // many of More Creeps' are monsters, which Beta removes at once on a host with spawn-monsters off
            try {
                Field on = host.settings.getClass().getDeclaredField("spawnMonsters");
                on.setAccessible(true);
                on.setBoolean(host.settings, true);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
        for (String name : CREATURES) {
            then(() -> meet(name));
        }
    }

    private void meet(String name) {
        a.act("close");
        screen = "";
        try {
            creature = (Entity) Class.forName(name).getConstructor(net.minecraft.world.World.class).newInstance(host.world);
        } catch (ReflectiveOperationException error) {
            fail(name + " is not in this pack: " + error);
            return;
        }
        for (Class<?> type = creature.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == boolean.class && OWNED.contains(field.getName())) {
                    try {
                        field.setAccessible(true);
                        field.setBoolean(creature, true);
                    } catch (IllegalAccessException error) {
                        throw new IllegalStateException(error);
                    }
                }
            }
        }
        creature.setPosition(0.5, Y, 0.5);
        host.world.addEntity(creature);
        rest(8);
        List<Integer> things = new ArrayList<>(Arrays.asList(0, 340, 280, 296, 297, 319, 349));
        things.addAll(items(name.startsWith("CREEPS") ? "mod_MoreCreepsAndWeirdos" : "mod_mocreatures"));
        for (int thing : things) {
            then(() -> {
                if (!screen.isEmpty() || !creature.isAlive()) {
                    return;
                }
                creature.setPosition(0.5, Y, 0.5);
                stand(a, 0.5, -1.0);
                game().heal(20);
                a.act("sneak true"); // More Creeps' name theirs to one that sneaks
                game().hold(thing == 0 ? null : new int[] {thing, 0, 1});
                a.act("interact " + creature.x + " " + creature.y + " " + creature.z);
                rest(2);
                then(() -> {
                    screen = a.act("screen");
                    if (screen.isEmpty() && a.hostScreen() != null) {
                        fail(name + " with " + thing + ": the host opened " + a.hostScreen().getClass().getName()
                                + ", the guest nothing");
                        screen = "none";
                    }
                    if (!screen.isEmpty() && !screen.equals("none")) {
                        System.out.println("PLAY note " + name + " with " + thing + " opens " + screen + " buttons " + a.act("buttons")
                                + ", the host has " + (a.hostScreen() == null ? "none" : a.hostScreen().getClass().getName()));
                        // the name grows by a letter, which the button that closes the screen gives the creature
                        input(name + " key Q", "type 16 " + (int) 'Q');
                        java.util.TreeSet<Integer> buttons = new java.util.TreeSet<>();
                        for (String button : a.act("buttons").trim().split(" ")) {
                            if (!button.isEmpty()) {
                                buttons.add(Integer.valueOf(button));
                            }
                        }
                        buttons.forEach(button -> input(name + " button " + button, "button " + button));
                    }
                });
            });
        }
        then(() -> {
            if (screen.isEmpty()) {
                fail(name + " opens no screen" + (creature.isAlive() ? "" : ", it is gone"));
            }
            String called = SettingsPlay.read(SettingsPlay.fields(creature)).get("name");
            if (called != null && !called.equals("null") && !called.contains("Q")) {
                fail(name + " is called " + called + " on the host after its screen, the guest's " + SettingsPlay.read(
                        a.act("creature " + creature.networkId)).get("name"));
            }
            a.act("close");
            a.act("sneak false");
            creature.remove();
        });
        rest(5);
    }

    /** The items a mod's main class keeps. */
    private static List<Integer> items(String mod) {
        List<Integer> out = new ArrayList<>();
        try {
            for (Field field : Class.forName(mod).getDeclaredFields()) {
                if (Item.class.isAssignableFrom(field.getType()) && java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    Item item = (Item) field.get(null);
                    if (item != null) {
                        out.add(item.id);
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        return out;
    }

    private HostedGame game() {
        return new HostedGame(host, a);
    }

    private void input(String what, String act) {
        then(() -> {
            if (!a.act("screen").equals(screen)) {
                return;
            }
            Map<String, String> before = SettingsPlay.read(a.act("creature " + creature.networkId));
            a.act(act);
            Map<String, String> set = new TreeMap<>(SettingsPlay.read(a.act("creature " + creature.networkId)));
            set.entrySet().removeIf(each -> each.getValue().equals(before.get(each.getKey())));
            Map<String, String> there = SettingsPlay.read(SettingsPlay.fields(creature));
            for (Map.Entry<String, String> each : set.entrySet()) {
                String line = what + " sets " + each.getKey() + " " + before.get(each.getKey()) + " to " + each.getValue();
                if (each.getValue().equals(there.get(each.getKey()))) {
                    ok(line);
                } else {
                    fail(line + ", the host has " + there.get(each.getKey()));
                }
            }
            rest(5);
        });
    }
}
