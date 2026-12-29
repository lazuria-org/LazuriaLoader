package lazuria.mods.patches.portal;

import lazuria.mods.patches.PersonalFields;

public final class PlateTests {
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
