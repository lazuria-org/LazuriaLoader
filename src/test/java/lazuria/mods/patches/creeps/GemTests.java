package lazuria.mods.patches.creeps;

import lazuria.mods.patches.PersonalFields;

public final class GemTests {
    private GemTests() {
    }

    public static void testGemsAndRadiosStartFreshForEachGuest() {
        Object one = new Object();
        Object two = new Object();
        String gem = "CREEPSItemSkyGem";
        String radio = "CREEPSItemGuineaPigRadio";
        PersonalFields.write(10, one, gem);
        PersonalFields.write(true, one, radio);
        if (!GemPatch.personal(gem, "usage") || !GemPatch.personal(radio, "pickup")
                || GemPatch.personal(gem, "pickup") || !PersonalFields.read(100, two, gem).equals(100)
                || !PersonalFields.read(false, two, radio).equals(false) || !PersonalFields.read(100, one, gem).equals(10)) {
            throw new AssertionError("the second guest inherited charge or a radio order");
        }
    }
}
