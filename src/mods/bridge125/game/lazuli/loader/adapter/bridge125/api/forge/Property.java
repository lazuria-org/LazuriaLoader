package lazuli.loader.adapter.bridge125.api.forge;

/** Forge 1.2.5's configuration property: a name, its text value and an optional comment. */
public class Property {
    public String name;
    public String value;
    public String comment;

    public int getInt() {
        return getInt(-1);
    }

    /** The value as an int, or the fallback when it is not one. */
    public int getInt(int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException notAnInt) {
            return fallback;
        }
    }

    public boolean isIntValue() {
        try {
            Integer.parseInt(value);
            return true;
        } catch (NumberFormatException notAnInt) {
            return false;
        }
    }

    public boolean getBoolean(boolean fallback) {
        return isBooleanValue() ? Boolean.parseBoolean(value) : fallback;
    }

    public boolean isBooleanValue() {
        return "true".equals(value.toLowerCase()) || "false".equals(value.toLowerCase());
    }
}
