package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Mappings;

/**
 * The game class patches of the bridge ({@code loader/docs/BRIDGE_125.md}, "Game classes the bridge
 * patches"): each is a {@code PATCH} transform of Beta's own classes that hands a place where Forge or
 * 1.2.5 changes the game to the relocated API. The adapter registers them only once it claimed a 1.2.5
 * archive, so a game without 1.2.5 mods loads none of them.
 */
final class GamePatches {
    private GamePatches() {
    }

    /** Registers each patch with the context's transforms, in the order Beta's classes see them. */
    static void register(AdapterContext context) {
        // a guest builds a mod block entity anew from the host's data (the host adapter's GuestWorld)
        System.setProperty("lazuli.loader.host.rebuild-mod-block-entities", "1.2.5");
        Mappings m = context.mappings();
        StackTags tags = new StackTags(m);
        patch(context, "item-stack-tags", Collections.singleton(tags.target()), tags);
        BlockModels models = new BlockModels(m);
        patch(context, "block-models", Collections.singleton(models.target()), models);
        TextureSites textures = new TextureSites(m);
        patch(context, "forge-texture-files", textures.targets(), textures);
        ForgeSites forge = new ForgeSites(m);
        patch(context, "forge-hook-sites", forge.targets(), forge);
        CallSites calls = new CallSites(m);
        patch(context, "forge-call-sites", calls.targets(), calls);
        ItemModelSites itemModels = new ItemModelSites(m);
        patch(context, "forge-item-renderers", itemModels.targets(), itemModels);
        SolidSites solid = new SolidSites(m);
        patch(context, "forge-solid-sites", solid.targets(), solid);
        ExplosionSites explosions = new ExplosionSites(m);
        patch(context, "forge-explosion-sites", explosions.targets(), explosions);
        RenderSites render = new RenderSites(m);
        patch(context, "forge-render-sites", render.targets(), render);
        LightSites lights = new LightSites(m);
        patch(context, "forge-light-sites", lights.targets(), lights);
        HandlerSites handlers = new HandlerSites(m);
        patch(context, "forge-handler-sites", handlers.targets(), handlers);
        PlacementSites placement = new PlacementSites(m);
        patch(context, "forge-placement-sites", placement.targets(), placement);
        FurnaceSites furnace = new FurnaceSites(m);
        patch(context, "forge-furnace-sites", furnace.targets(), furnace);
        MobSites mobs = new MobSites(m);
        patch(context, "mob-health-sites", mobs.targets(), mobs);
        PlayerSites players = new PlayerSites(m);
        patch(context, "forge-player-sites", players.targets(), players);
        EnchantSites enchants = new EnchantSites(m);
        patch(context, "forge-enchant-sites", enchants.targets(), enchants);
        BonemealSites bonemeal = new BonemealSites(m);
        patch(context, "forge-bonemeal-sites", bonemeal.targets(), bonemeal);
        CartSites carts = new CartSites(m);
        patch(context, "forge-cart-sites", carts.targets(), carts);
        EntitySites entities = new EntitySites(m);
        patch(context, "forge-entity-data", entities.targets(), entities);
        BlockEntitySites blockEntities = new BlockEntitySites(m);
        patch(context, "forge-block-entity-sites", blockEntities.targets(), blockEntities);
        FireSites fire = new FireSites(m);
        patch(context, "forge-fire-sites", fire.targets(), fire);
        MountSites mounts = new MountSites(m);
        patch(context, "forge-mount-sites", mounts.targets(), mounts);
        MenuSites menus = new MenuSites(m);
        patch(context, "forge-menu-sites", menus.targets(), menus);
        RandomTickSites randomTicks = new RandomTickSites(m);
        patch(context, "era125-random-ticks", randomTicks.targets(), randomTicks);
        ItemProbeSites probes = new ItemProbeSites(m);
        patch(context, "era125-item-probes", probes.targets(), probes);
    }

    private static void patch(AdapterContext context, String id, Set<String> targets, ClassTransform transform) {
        context.transforms().register(id, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, targets,
                transform);
    }
}
