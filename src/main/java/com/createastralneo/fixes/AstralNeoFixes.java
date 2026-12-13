package com.createastralneo.fixes;

import com.createastralneo.fixes.unify.UnifyConfig;
import com.createastralneo.fixes.unify.UnifyEvents;
import com.createastralneo.fixes.unify.UnifyLootModifier;
import com.createastralneo.fixes.unify.UnifyWorldgen;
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
 * Fixes and glue for the Create Astral Neo modpack.
 *
 * <p>Features:
 * <ul>
 *   <li>Unification: one preferred item / fluid for every group of equivalent ones
 *       (see {@link com.createastralneo.fixes.unify.Unification}), including world generation
 *       (see {@link com.createastralneo.fixes.unify.UnifyWorldgen}).</li>
 * </ul>
 */
@Mod(AstralNeoFixes.MOD_ID)
public final class AstralNeoFixes {
    public static final String MOD_ID = "astralneofixes";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MOD_ID);

    static {
        LOOT_MODIFIERS.register("unify", () -> UnifyLootModifier.CODEC);
    }

    public AstralNeoFixes(IEventBus modBus) {
        LOOT_MODIFIERS.register(modBus);
        UnifyConfig.get(); // create the default config file early so it is easy to find
        UnifyEvents.register(NeoForge.EVENT_BUS);
        UnifyWorldgen.register(modBus, NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
