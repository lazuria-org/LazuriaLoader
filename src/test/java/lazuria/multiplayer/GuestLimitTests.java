package lazuria.multiplayer;

import lazuria.multiplayer.rules.GuestLines;
import lazuria.multiplayer.rules.LoginWait;
import lazuria.multiplayer.rules.MoveChecks;
import lazuria.multiplayer.rules.PlainText;

/** What a host takes from a guest whose client does not tell the truth, without a game. */
public final class GuestLimitTests {
    private GuestLimitTests() {
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** The game takes whole turns off a look one by one: a look no turn can be taken off held the host's tick for good. */
    public static void testALookIsOneWholeTurnsCanBeTakenOff() {
        check(MoveChecks.looked(-725.5f) == -725.5f && MoveChecks.looked(36000.0f) == 36000.0f,
                "a player that turned round and round keeps its look to the bit");
        for (float wide : new float[] {1.0e30f, -1.0e30f, Float.MAX_VALUE, Float.NaN, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY}) {
            float look = MoveChecks.looked(wide);
            check(Math.abs(look) < 360.0f && look - 360.0f != look, "a look of " + wide + " is taken as " + look);
        }
    }

    public static void testARidersPushIsNoFurtherThanAMove() {
        check(MoveChecks.pushed(0.12) == 0.12 && MoveChecks.pushed(-9.5) == -9.5, "a rider steers as before");
        check(MoveChecks.pushed(1.0e300) == 0.0 && MoveChecks.pushed(Double.NaN) == 0.0
                && MoveChecks.pushed(Double.NEGATIVE_INFINITY) == 0.0, "a push no player has moves no vehicle");
    }

    public static void testChatAndSignsTakeTheFontsLettersAlone() {
        String font = " !?ABCabc\u00c7";
        check(PlainText.inFont("cab \u00c7!", font), "the font's own letters");
        for (String bad : new String[] {"a\u00a7cb", "a\nb", "a\u001b[2J", "a\u009b2J", "a\u4e00"}) {
            check(!PlainText.inFont(bad, font), "not the font's: " + PlainText.logged(bad));
        }
        check(!PlainText.inFont("a\u009b2J", "") && PlainText.inFont("abc", ""), "with no font to ask");
        String[] kept = PlainText.signLines(new String[] {"abc", "\u00a7cab", "", "a\nb"}, font);
        check(java.util.Arrays.equals(kept, new String[] {"abc", "!?", "", "!?"}), "a sign: " + String.join("|", kept));
        LoginWait wait = new LoginWait("/127.0.0.1:50123");
        wait.named("a\n[host] op eve");
        check(wait.id().equals("a?[host] op eve [/127.0.0.1:50123]"), "one line of the log: " + wait.id());
        check(PlainText.logged(new String(new char[60000]).replace('\0', 'x')).length() == 103, "and no page of it");
    }

    public static void testOneGuestsNonsenseLeavesTheOthersMessages() {
        java.util.List<String> lines = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ModFaults faults = new lazuria.multiplayer.modcode.ModFaults(lines::add);
        int[] heard = {0};
        for (int i = 0; i < 50; i++) {
            faults.message("the payload handlers of channel ic2", () -> {
                throw new IllegalStateException("nonsense");
            });
            faults.message("the payload handlers of channel ic2", () -> heard[0]++);
        }
        check(heard[0] == 50, "another's messages on the channel are read: " + heard[0]);
        check(lines.size() == 1, "one cause, one line: " + lines);
    }

    public static void testAGuestWritesNoLogOfItsOwn() {
        GuestLines lines = new GuestLines();
        java.util.List<String> log = new java.util.ArrayList<>();
        for (int tick = 0; tick < 1200; tick++) {
            for (int i = 0; i < 100; i++) {
                String line = lines.next("eve", "eve clicked", tick);
                if (line != null) {
                    log.add(line);
                }
            }
        }
        check(log.size() == 20 && log.get(19).contains("left out"), "twenty lines in a minute: " + log.size());
        check("bob clicked".equals(lines.next("bob", "bob clicked", 1200)), "and again in the next");
    }
}
