package com.cogstocosmos.fixes;

import com.cogstocosmos.fixes.unify.UnifyConfig;
import com.cogstocosmos.fixes.unify.UnifyEvents;
import com.cogstocosmos.fixes.unify.UnifyLootModifier;
import com.cogstocosmos.fixes.unify.UnifyWorldgen;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

/**
 * Fixes and glue for the Create: Cogs to Cosmos modpack.
 *
 * <p>Features:
 * <ul>
 *   <li>Unification: one preferred item / fluid for every group of equivalent ones
 *       (see {@link com.cogstocosmos.fixes.unify.Unification}), including world generation
 *       (see {@link com.cogstocosmos.fixes.unify.UnifyWorldgen}).</li>
 * </ul>
 */
@Mod(CogsToCosmosFixes.MOD_ID)
public final class CogsToCosmosFixes {
    public static final String MOD_ID = "cogstocosmosfixes";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MOD_ID);

    static {
        LOOT_MODIFIERS.register("unify", () -> UnifyLootModifier.CODEC);
    }

    public CogsToCosmosFixes(IEventBus modBus) {
        LOOT_MODIFIERS.register(modBus);
        UnifyConfig.get(); // create the default config file early so it is easy to find
        UnifyEvents.register(NeoForge.EVENT_BUS);
        UnifyWorldgen.register(modBus, NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
