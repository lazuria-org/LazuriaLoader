package lazuli.loader.core;

/** The Java package suffix generated hook code uses for a game version. */
public final class GamePackages {
    private GamePackages() {
    }

    /** {@code b1.7.3} becomes {@code b173}, {@code 1.2.5} becomes {@code v125}. */
    public static String of(String game) {
        String digits = game.replaceAll("[^A-Za-z0-9]", "");
        return Character.isDigit(digits.charAt(0)) ? "v" + digits : digits;
    }
}
