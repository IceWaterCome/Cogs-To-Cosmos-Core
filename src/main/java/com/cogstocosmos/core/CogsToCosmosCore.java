package com.cogstocosmos.core;

import com.cogstocosmos.core.unify.UnifyConfig;
import com.cogstocosmos.core.unify.UnifyEvents;
import com.cogstocosmos.core.unify.UnifyLootModifier;
import com.cogstocosmos.core.unify.UnifyWorldgen;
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
 *       (see {@link com.cogstocosmos.core.unify.Unification}), including world generation
 *       (see {@link com.cogstocosmos.core.unify.UnifyWorldgen}).</li>
 * </ul>
 */
@Mod(CogsToCosmosCore.MOD_ID)
public final class CogsToCosmosCore {
    public static final String MOD_ID = "ctccore";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MOD_ID);

    static {
        LOOT_MODIFIERS.register("unify", () -> UnifyLootModifier.CODEC);
    }

    public CogsToCosmosCore(IEventBus modBus) {
        LOOT_MODIFIERS.register(modBus);
        UnifyConfig.get(); // create the default config file early so it is easy to find
        UnifyEvents.register(NeoForge.EVENT_BUS);
        UnifyWorldgen.register(modBus, NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
