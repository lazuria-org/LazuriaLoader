package lazuria.mods.patches.teleporter;

public final class TravellerTests {
    private TravellerTests() {
    }

    public static void testARespawnDoesNotInheritPadContacts() {
        Object world = new Object();
        Object old = new String("network id");
        Object next = new String("network id");
        TravellerPatch.touch(world, old).standOnCount = 31;
        if (TravellerPatch.touch(world, next).standOnCount != 0 || TravellerPatch.touch(world, old).standOnCount != 31) {
            throw new AssertionError("pad contacts followed the network id");
        }
    }

    public static void testTwoTravellersWaitAndRearmApart() {
        Object world = new Object();
        Object one = new Object();
        Object two = new Object();
        for (int i = 0; i < 11; i++) {
            TravellerPatch.displayed(world);
        }
        for (int i = 0; i < 32; i++) {
            TravellerPatch.touch(world, one).standOnCount++;
            TravellerPatch.touch(world, two).standOnCount++;
        }
        TravellerPatch.Wait first = TravellerPatch.touch(world, one);
        TravellerPatch.Wait second = TravellerPatch.touch(world, two);
        first.playerMoved = false;
        if (first.standOnCount != 32 || second.standOnCount != 32 || !second.playerMoved) {
            throw new AssertionError("one traveller charged or locked out the other");
        }
        for (int i = 0; i < 11; i++) {
            TravellerPatch.displayed(world);
            TravellerPatch.touch(world, two);
        }
        if (!TravellerPatch.touch(world, one).playerMoved || first.standOnCount != 0 || second.standOnCount != 32) {
            throw new AssertionError("only the traveller who left should reset");
        }
    }
}
