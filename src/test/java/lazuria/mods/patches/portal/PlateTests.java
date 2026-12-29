package lazuria.mods.patches.portal;

import lazuria.mods.patches.PersonalFields;
import lazuria.mods.patches.aether.PoisonPatch;
import lazuria.mods.patches.craftingtable.FavouritesPatch;

public final class PlateTests {
    public static void testRespawnDoesNotShareTheOldBodysNotes() {
        // Beta compares players by network id, which survives respawn.
        Object dead = new String("same id");
        Object live = new String("same id");
        PlatePatch.guest(dead);
        PlatePatch.guest(live);
        PoisonPatch.effect(dead).poisonTime = 80;
        PersonalFields.write(true, dead, "launched");
        Object[] initial = {"first"};
        FavouritesPatch.recent(initial, dead)[0] = "last";
        if (PlatePatch.holdKeys(1, live) != 0 || PoisonPatch.effect(live).poisonTime != 0
                || PersonalFields.read(false, live, "launched").equals(true)
                || !FavouritesPatch.recent(initial, live)[0].equals("first")) {
            throw new AssertionError("a new body inherited an old note");
        }
    }

    public static void testGuestPlateCannotLockOrRestoreTheHostsKeys() {
        Object guest = new Object();
        Object host = new Object();
        PlatePatch.guest(guest);
        if (PlatePatch.holdKeys(1, guest) != 0 || PlatePatch.holdKeys(1, host) != 1 || PlatePatch.holdKeys(0, host) != 0) {
            throw new AssertionError("guest changed local bindings");
        }
        String field = "mod_PortalGun.playerAFPed";
        PersonalFields.write(true, guest, field);
        if (!PersonalFields.read(false, guest, field).equals(true) || !PersonalFields.read(false, host, field).equals(false)) {
            throw new AssertionError("one airborne flag for two players");
        }
    }
}
