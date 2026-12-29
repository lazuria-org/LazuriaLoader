package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.BlockEntityOverrides;

/**
 * The game class patches of the bridge ({@code docs/reference/bridge-125.md}, "Game classes the bridge
 * patches"): each is a {@code PATCH} transform of Beta's own classes that hands a place where Forge or
 * 1.2.5 changes the game to the relocated API. The adapter registers them only once it claimed a 1.2.5
 * archive, so a game without 1.2.5 mods loads none of them.
 */
public final class GamePatches {
    private GamePatches() {
    }

    /** Registers each patch with the context's transforms, in the order Beta's classes see them. */
    public static void register(AdapterContext context) {
        // a guest builds a mod block entity anew from the host's data (the host adapter's GuestWorld)
        System.setProperty("lazuria.host.rebuild-mod-block-entities", "1.2.5");
        Mappings m = context.mappings();
        StackTags tags = new StackTags(m);
        patch(context, "item-stack-tags", Collections.singleton(tags.target()), tags);
        StackMerges merges = new StackMerges(m);
        patch(context, "item-stack-merges", merges.targets(), merges);
        BlockModels models = new BlockModels(m);
        patch(context, "block-models", Collections.singleton(models.target()), models);
        TextureSites textures = new TextureSites(m);
        patch(context, "forge-texture-files", textures.targets(), textures);
        ParticleSites particles = new ParticleSites(m);
        patch(context, "forge-block-particles", particles.targets(), particles);
        ForgeSites forge = new ForgeSites(m);
        patch(context, "forge-hook-sites", forge.targets(), forge);
        CallSites calls = new CallSites(m);
        patch(context, "forge-call-sites", calls.targets(), calls);
        JarModForge jarMod = new JarModForge(m);
        patch(context, "forge-jar-mod-mining", jarMod.targets(), jarMod);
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
        SpawnSites spawns = new SpawnSites(m);
        patch(context, "era125-spawn-light", spawns.targets(), spawns);
        PlayerSites players = new PlayerSites(m);
        patch(context, "forge-player-sites", players.targets(), players);
        FlightSites flight = new FlightSites(m);
        patch(context, "era125-flight", flight.targets(), flight);
        WalkSites walk = new WalkSites(m);
        patch(context, "era125-walk", walk.targets(), walk);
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
        BlockEntityOverrides entitiesOf = new BlockEntityOverrides(m);
        patch(context, "forge-block-entities", entitiesOf.targets(), entitiesOf);
        DamageSites damage = new DamageSites(m);
        patch(context, "forge-damage-sites", damage.targets(), damage);
        MountSites mounts = new MountSites(m);
        patch(context, "forge-mount-sites", mounts.targets(), mounts);
        MenuSites menus = new MenuSites(m);
        patch(context, "forge-menu-sites", menus.targets(), menus);
        RandomTickSites randomTicks = new RandomTickSites(m);
        patch(context, "era125-random-ticks", randomTicks.targets(), randomTicks);
        if (!System.getProperty("lazuria.launch.names", "").contains("StationAPI")) { // the launch's reason for its names
            System.setProperty(StartSite.PROPERTY, "on");
            StartSite start = new StartSite(m);
            patch(context, "start-before-title", start.targets(), start);
        }
        GoneEntitySite gone = new GoneEntitySite(m);
        patch(context, "gone-block-entities", gone.targets(), gone);
        TickSite tick = new TickSite(m);
        patch(context, "forge-tick-start", tick.targets(), tick);
        BowSite bow = new BowSite(m);
        patch(context, "era125-bow", bow.targets(), (name, bytes) -> {
            byte[] out = bow.transform(name, bytes);
            if (out == null) {
                context.diagnostics().log(lazuria.api.Severity.WARNING, "era125-bow missed " + name + ", left unchanged");
            }
            return out;
        });
        ItemProbeSites probes = new ItemProbeSites(m);
        patch(context, "era125-item-probes", probes.targets(), probes);
    }

    private static void patch(AdapterContext context, String id, Set<String> targets, ClassTransform transform) {
        context.transforms().register(id, ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, targets,
                transform);
    }
}
