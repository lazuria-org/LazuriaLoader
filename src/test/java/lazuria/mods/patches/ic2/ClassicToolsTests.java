package lazuria.mods.patches.ic2;

import lazuria.mods.patches.PersonalFields;

public final class ClassicToolsTests {
    private ClassicToolsTests() {
    }

    public static void testInterleavedMeterReadingsKeepTheirOwnMachineAndTime() {
        Object machine = new Object();
        Object first = new Object();
        Object next = new Object();
        String meter = "ic2/ItemToolMeter";
        String time = "lastMeasureTime";
        String tile = "lastMeasuredTileEntity";
        PersonalFields.write(machine, first, tile);
        PersonalFields.write(33L, first, time);
        PersonalFields.write(45L, next, time);
        if (!ClassicToolsPatch.personal(meter, tile) || !ClassicToolsPatch.personal(meter, time)
                || !ClassicToolsPatch.personal("ic2/ItemToolMiningLaser", "setting")
                || PersonalFields.read(null, first, tile) != machine || PersonalFields.read(null, next, tile) != null
                || !PersonalFields.read(0L, first, time).equals(33L)) {
            throw new AssertionError("another measurement interrupted the first");
        }
    }
}
