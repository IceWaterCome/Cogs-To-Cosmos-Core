package com.cogstocosmos.core.unify;

import com.cogstocosmos.core.CogsToCosmosCore;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * World generation side of unification: built-in data packs that make other mods' features
 * place the preferred fluid.
 *
 * <p>World generation loads before tags, so the real {@link UnifyMap} does not exist yet when
 * these packs are picked. Each pack is turned on from the config alone instead (see
 * {@link #oilLakeSource}). A pack is added at the top of the pack order, so its files win over
 * the mods' own.
 */
public final class UnifyWorldgen {
    private static final String PNC = "pneumaticcraft";
    private static final String PNC_OIL = "pneumaticcraft:oil";

    /** A crude oil that can stand in for PneumaticCraft's, with the built-in pack that places it. */
    record OilSource(String modId, String fluid, String pack) {
    }

    private static final List<OilSource> OIL_SOURCES = List.of(
            new OilSource("tfmg", "tfmg:crude_oil", "packs/unify_oil_lakes"),
            new OilSource("createdieselgenerators", "createdieselgenerators:crude_oil", "packs/unify_oil_lakes_cdg"));

    private UnifyWorldgen() {
    }

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener(UnifyWorldgen::onAddPackFinders);
        gameBus.addListener(UnifyWorldgen::onServerStarted);
    }

    /** Logs which fluid the PneumaticCraft oil lake feature really places, from the loaded registry. */
    @SuppressWarnings("deprecation")
    private static void onServerStarted(ServerStartedEvent event) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("pneumaticcraft", "oil_lake");
        event.getServer().registryAccess().registry(Registries.CONFIGURED_FEATURE)
                .map(registry -> registry.get(id))
                .ifPresent(feature -> {
                    if (feature.config() instanceof LakeFeature.Configuration lake) {
                        BlockState state = lake.fluid().getState(RandomSource.create(), BlockPos.ZERO);
                        CogsToCosmosCore.LOGGER.info("Unification: {} places {}", id, BuiltInRegistries.BLOCK.getKey(state.getBlock()));
                    }
                });
    }

    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        ModList mods = ModList.get();
        OilSource oil = oilLakeSource(UnifyConfig.get(), mods::isLoaded);
        if (oil != null) {
            event.addPackFinders(CogsToCosmosCore.id(oil.pack()), PackType.SERVER_DATA,
                    Component.literal("Cogs to Cosmos Core: unified oil lakes"), PackSource.BUILT_IN, true, Pack.Position.TOP);
            CogsToCosmosCore.LOGGER.info("Unification: PneumaticCraft oil lakes will generate {}", oil.fluid());
        }
    }

    /**
     * The crude oil that replaces {@code pneumaticcraft:oil} under this config, or {@code null}
     * when PneumaticCraft's own oil stays: unification is on, PneumaticCraft is loaded, and among
     * the loaded {@link #OIL_SOURCES} that are grouped with PneumaticCraft oil (a shared explicit
     * group, or the {@code c:crude_oil} tag) the winner (listed as preferred, else earliest in
     * {@code modPriorities}) beats PneumaticCraft.
     */
    static OilSource oilLakeSource(UnifyConfig config, Predicate<String> isLoaded) {
        if (!config.enabled || !isLoaded.test(PNC)) return null;

        UnifyConfig.Section fluids = config.fluids;
        if (fluids.ignored.contains(PNC_OIL) || fluids.preferred.contains(PNC_OIL)) return null;
        boolean tagged = (fluids.tags.contains("c:crude_oil") || fluids.tags.contains("#c:crude_oil"))
                && !fluids.ignoredTags.contains("c:crude_oil");

        OilSource best = null;
        for (OilSource oil : OIL_SOURCES) {
            if (!isLoaded.test(oil.modId()) || fluids.ignored.contains(oil.fluid())) continue;
            boolean grouped = fluids.groups.stream()
                    .anyMatch(g -> g != null && g.contains(PNC_OIL) && g.contains(oil.fluid()));
            if (!grouped && !tagged) continue;
            if (best == null || score(config, oil) < score(config, best)) best = oil;
        }
        if (best == null) return null;
        boolean wins = fluids.preferred.contains(best.fluid())
                || rank(config.modPriorities, best.modId()) < rank(config.modPriorities, PNC)
                // neither mod listed: alphabetical by id, as in UnifyMap
                || (rank(config.modPriorities, best.modId()) == rank(config.modPriorities, PNC)
                        && best.fluid().compareTo(PNC_OIL) < 0);
        return wins ? best : null;
    }

    /** Lower is better: preferred ids first, then {@code modPriorities} order. */
    private static long score(UnifyConfig config, OilSource oil) {
        return config.fluids.preferred.contains(oil.fluid()) ? -1 : rank(config.modPriorities, oil.modId());
    }

    private static int rank(List<String> priorities, String modId) {
        int i = priorities.indexOf(modId);
        return i >= 0 ? i : Integer.MAX_VALUE;
    }
}
