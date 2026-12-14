package lazuli.loader.adapter.bridge125.api.forge;

/**
 * Forge 1.2.5's {@code EnumHelper}, under another name ({@code Api125}). Its {@code addArmorMaterial} answers 1.2.5's
 * armor material, a class translated out of the player's 1.2.5 JAR that the bridge's API cannot name, so a mod's
 * call goes to {@code api/era/ArmorTiers} instead (the loader's {@code VanillaMembers}); other members are refused.
 */
public final class Enums {
    private Enums() {
    }
}
