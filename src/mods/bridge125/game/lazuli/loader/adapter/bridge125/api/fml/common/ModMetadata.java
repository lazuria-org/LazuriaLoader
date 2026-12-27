package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Forge ModLoader's descriptive metadata of a mod (its {@code mcmod.info}), which FML shows in its
 * mod list. Beta has no mod list: the fields are kept for the mod that reads or writes them.
 */
public class ModMetadata {
    public String modId;
    public String name;
    public String description = "";
    public String url = "";
    public String updateUrl = "";
    public String logoFile = "";
    public String version = "";
    public List<String> authorList = new ArrayList<>();
    public String credits = "";
    public String parent = "";
    public String[] screenshots = new String[0];
}
