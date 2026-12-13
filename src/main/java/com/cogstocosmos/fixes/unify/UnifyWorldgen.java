package com.cogstocosmos.fixes.unify;

import com.cogstocosmos.fixes.CogsToCosmosFixes;
import java.util.List;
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
 * {@link #oilLakesUnified}). A pack is added at the top of the pack order, so its files win over
 * the mods' own.
 */
public final class UnifyWorldgen {
    private static final String PNC_OIL = "pneumaticcraft:oil";
    private static final String TFMG_OIL = "tfmg:crude_oil";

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
                        CogsToCosmosFixes.LOGGER.info("Unification: {} places {}", id, BuiltInRegistries.BLOCK.getKey(state.getBlock()));
                    }
                });
    }

    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        if (oilLakesUnified(UnifyConfig.get())) {
            event.addPackFinders(CogsToCosmosFixes.id("packs/unify_oil_lakes"), PackType.SERVER_DATA,
                    Component.literal("Cogs to Cosmos Fixes: unified oil lakes"), PackSource.BUILT_IN, true, Pack.Position.TOP);
            CogsToCosmosFixes.LOGGER.info("Unification: PneumaticCraft oil lakes will generate {}", TFMG_OIL);
        }
    }

    /**
     * True when the config makes {@code tfmg:crude_oil} replace {@code pneumaticcraft:oil}: both
     * mods are loaded, unification is on, neither fluid is ignored, the two share an explicit
     * group or PneumaticCraft oil is grouped by the {@code c:crude_oil} tag, and TFMG wins
     * (listed as preferred, or ahead of PneumaticCraft in {@code modPriorities}).
     */
    static boolean oilLakesUnified(UnifyConfig config) {
        if (!config.enabled) return false;
        ModList mods = ModList.get();
        if (!mods.isLoaded("pneumaticcraft") || !mods.isLoaded("tfmg")) return false;

        UnifyConfig.Section fluids = config.fluids;
        if (fluids.ignored.contains(PNC_OIL) || fluids.ignored.contains(TFMG_OIL)) return false;

        boolean grouped = fluids.groups.stream()
                .anyMatch(g -> g != null && g.contains(PNC_OIL) && g.contains(TFMG_OIL));
        boolean tagged = (fluids.tags.contains("c:crude_oil") || fluids.tags.contains("#c:crude_oil"))
                && !fluids.ignoredTags.contains("c:crude_oil");
        if (!grouped && !tagged) return false;

        if (fluids.preferred.contains(TFMG_OIL)) return true;
        if (fluids.preferred.contains(PNC_OIL)) return false;
        return rank(config.modPriorities, "tfmg") < rank(config.modPriorities, "pneumaticcraft");
    }

    private static int rank(List<String> priorities, String modId) {
        int i = priorities.indexOf(modId);
        return i >= 0 ? i : Integer.MAX_VALUE;
    }
}
