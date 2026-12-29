package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * The dedicated host's side of a play with guests: at the end of each host tick it lets each guest's client run one
 * tick of its own, then the play acts ({@link Play}). The two games so run in step, as fast as the machine allows, and
 * a play is the same each time. The host may be a player's own game, open to others (a LAN host). Named to the host by {@code lazuria.host.driver}.
 */
public final class HostSide implements Runnable {
    private static final PrintStream OUT = System.out;
    private final ServerSocket door;
    private final java.util.ArrayDeque<Opening> plays = new java.util.ArrayDeque<>();
    private Play play;
    private int over;

    public HostSide() throws IOException {
        door = new ServerSocket(Integer.getInteger("accept.together"), 8, InetAddress.getLoopbackAddress());
    }

    /** One host tick of a play; true once it is over. */
    interface Play {
        boolean tick() throws IOException;

        /** A host tick after the last play's end: the host stops at the end of one. */
        default void after() {
        }
    }

    /** A play not begun yet: it reads the world as it opens. */
    private interface Opening {
        Play open() throws IOException;
    }

    @Override
    public void run() {
        Host host = Host.running;
        if (host == null) {
            return;
        }
        if (!host.settings.dedicated() && host.mc.screen != null && host.mc.screen.getClass().getName().contains("MainMenu")) {
            host.mc.openScreen(null); // BetaTweaks' menu, which comes late, holds the host's own player still
        }
        try {
            if (play == null) {
                List<Mate> mates = new ArrayList<>();
                for (int i = 0; i < Integer.getInteger("accept.guests", 1); i++) {
                    mates.add(new Mate(host, door.accept()));
                }
                mates.sort(java.util.Comparator.comparing(mate -> mate.name));
                String[] cases = System.getProperty("accept.scenario").split(":");
                String[] traces = System.getProperty("accept.trace").split(":");
                String kind = System.getProperty("accept.play", "cases");
                lazuria.tests.accept.guest.PackPlay.beside(kind.equals("cases") ? null
                        : System.getProperty("accept.original"), System.getProperty("accept.case"), host.settings.gameDir);
                for (int i = 0; kind.equals("cases") && i < cases.length; i++) {
                    String file = cases[i];
                    String trace = traces[i];
                    plays.add(() -> new CasePlay(host, mates.get(0), file, trace));
                }
                if (kind.equals("machines")) {
                    plays.add(() -> new MachinesPlay(host, mates));
                } else if (kind.equals("death")) {
                    plays.add(() -> new DeathPlay(host, mates));
                } else if (kind.equals("free")) {
                    plays.add(() -> new FreePlay(host, mates));
                }
                if (kind.equals("anchor")) {
                    plays.add(() -> new AnchorPlay(host, mates));
                }
                if (kind.equals("bed")) {
                    plays.add(() -> new BedPlay(host, mates));
                }
                if (kind.equals("travel")) {
                    plays.add(() -> new TravelPlay(host, mates));
                }
                if (kind.equals("laid")) {
                    plays.add(() -> new LaidPlay(host, mates));
                }
                if (kind.equals("airship")) {
                    plays.add(() -> new AirshipPlay(host, mates));
                }
                if (kind.equals("dig")) {
                    plays.add(() -> new DigPlay(host, mates));
                }
                if (kind.equals("pictures")) {
                    plays.add(() -> new PicturesPlay(host, mates));
                }
                if (kind.equals("drawn")) {
                    plays.add(() -> new DrawnPlay(host, mates));
                }
                if (kind.equals("timers")) {
                    plays.add(() -> new TimersPlay(host, mates));
                }
                if (kind.equals("offers")) {
                    plays.add(() -> new OffersPlay(host, mates));
                }
                if (kind.equals("enchant")) {
                    plays.add(() -> new EnchantPlay(host, mates));
                }
                if (kind.equals("fallen")) {
                    plays.add(() -> new FallenPlay(host, mates));
                }
                if (kind.equals("collect")) {
                    plays.add(() -> new CollectPlay(host, mates));
                }
                if (kind.equals("taint")) {
                    plays.add(() -> new TaintPlay(host, mates));
                }
                if (kind.equals("lists")) {
                    plays.add(() -> new ListPlay(host, mates));
                }
                if (kind.equals("bits")) {
                    plays.add(() -> new BitsPlay(host, mates));
                }
                if (kind.equals("charm")) {
                    plays.add(() -> new CharmPlay(host, mates));
                }
                if (kind.equals("monolith")) {
                    plays.add(() -> new MonolithPlay(host, mates));
                }
                if (kind.equals("sight")) {
                    plays.add(() -> new SightPlay(host, mates));
                }
                if (kind.equals("trunk")) {
                    plays.add(() -> new TrunkPlay(host, mates));
                }
                if (kind.equals("evening")) {
                    plays.add(() -> new EveningPlay(host, mates));
                }
                if (kind.equals("creatures")) {
                    plays.add(() -> new CreaturesPlay(host, mates));
                }
                if (kind.equals("benches")) {
                    plays.add(() -> new BenchPlay(host, mates));
                }
                if (kind.equals("shared")) {
                    plays.add(() -> new SharedPlay(host, mates));
                }
                if (kind.equals("cargo")) {
                    plays.add(() -> new CargoPlay(host, mates));
                }
                if (kind.equals("leftover")) {
                    plays.add(() -> new LeftoverPlay(host, mates));
                }
                if (kind.equals("bags")) {
                    plays.add(() -> new BagPlay(host, mates));
                }
                if (kind.equals("failed")) {
                    plays.add(() -> new FailedPlay(host, mates));
                }
                if (kind.equals("bars")) {
                    plays.add(() -> new BarsPlay(host, mates));
                }
                if (kind.equals("settings")) {
                    plays.add(() -> new SettingsPlay(host, mates));
                }
                if (kind.equals("tools")) {
                    plays.add(() -> new ToolPlay(host, mates));
                }
                if (kind.equals("letter")) {
                    plays.add(() -> new LetterPlay(host, mates));
                }
                if (kind.equals("broken")) {
                    plays.add(() -> new BreakPlay(host, mates));
                }
                if (kind.equals("trade")) {
                    plays.add(() -> new TradePlay(host, mates));
                }
                if (kind.equals("killed")) {
                    plays.add(() -> new KilledPlay(host, mates));
                }
                if (kind.equals("return")) {
                    plays.add(() -> new ReturnPlay(host, mates));
                }
                if (kind.equals("radio")) {
                    plays.add(() -> new RadioPlay(host, mates));
                }
                if (kind.equals("library")) {
                    plays.add(() -> new LibraryPlay(host, mates));
                }
                if (kind.equals("steer")) {
                    plays.add(() -> new SteerPlay(host, mates));
                }
                if (kind.equals("beams")) {
                    plays.add(() -> new BeamsPlay(host, mates));
                }
                if (kind.equals("elsewhere")) {
                    plays.add(() -> new ElsewherePlay(host, mates));
                }
                if (kind.equals("bank")) {
                    plays.add(() -> new BankPlay(host, mates));
                }
                if (kind.equals("tables")) {
                    plays.add(() -> new TablesPlay(host, mates));
                }
                if (kind.equals("bunny")) {
                    plays.add(() -> new BunnyPlay(host, mates));
                }
                if (kind.equals("sky")) {
                    plays.add(() -> new SkyPlay(host, mates));
                }
                if (kind.equals("reached")) {
                    plays.add(() -> new ReachedPlay(host, mates));
                }
                if (kind.equals("tab")) {
                    plays.add(() -> new TabPlay(host, mates));
                }
                if (kind.equals("stroke")) {
                    plays.add(() -> new StrokePlay(host, mates));
                }
                if (kind.equals("compass")) {
                    plays.add(() -> new CompassPlay(host, mates));
                }
                if (kind.equals("names")) {
                    plays.add(() -> new NamesPlay(host, mates));
                }
                if (kind.equals("recipes")) {
                    plays.add(() -> new RecipesPlay(host, mates));
                }
                if (kind.equals("gifts")) {
                    plays.add(() -> new GiftPlay(host, mates));
                }
                if (kind.equals("journey")) {
                    plays.add(() -> new JourneyPlay(host, mates));
                }
                if (kind.equals("worlds")) {
                    plays.add(() -> new WorldsPlay(host, mates));
                }
                if (kind.equals("arrive")) {
                    plays.add(() -> new ArrivePlay(host, mates));
                }
                if (kind.equals("leave")) {
                    plays.add(() -> new LeavePlay(host, mates));
                }
                if (kind.equals("placed")) {
                    plays.add(() -> new PlacedPlay(host, mates));
                }
                if (kind.equals("screens")) {
                    plays.add(() -> new ScreensPlay(host, mates));
                }
                if (kind.equals("far")) {
                    plays.add(() -> new FarPlay(host, mates));
                } else if (kind.equals("watched")) {
                    plays.add(() -> new WatchedPlay(host, mates));
                } else if (kind.equals("thaumcraft")) {
                    plays.add(() -> new ThaumPlay(host, mates));
                }
                if (kind.equals("stuck")) {
                    plays.add(() -> new StuckPlay(host, mates));
                }
                if (kind.equals("mailtrade")) {
                    plays.add(() -> new MailTradePlay(host, mates));
                }
                if (kind.equals("keys")) {
                    plays.add(() -> new KeysPlay(host, mates));
                }
                play = plays.remove().open();
            }
            if (play.tick()) {
                for (lazuria.multiplayer.game.guest.Guest guest : host.playing()) {
                    OUT.println("PLAY note " + guest.name + " has reached" + Script.achievements(guest));
                }
                OUT.println("TOGETHER over " + ++over);
                if (plays.isEmpty()) {
                    OUT.println("TOGETHER done");
                    host.requestStop();
                    if (!host.settings.dedicated()) { // whose own game goes on
                        OUT.flush();
                        host.saveAll();
                        Runtime.getRuntime().halt(0);
                    }
                    Play last = play;
                    play = () -> {
                        last.after();
                        return false;
                    };
                } else {
                    play = plays.remove().open();
                }
                OUT.flush();
            }
        } catch (IOException | RuntimeException | LinkageError error) {
            OUT.println("TOGETHER failed: " + error);
            error.printStackTrace(OUT);
            OUT.flush();
            Runtime.getRuntime().halt(7);
        }
    }
}
