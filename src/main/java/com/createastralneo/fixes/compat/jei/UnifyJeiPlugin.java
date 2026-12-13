package com.createastralneo.fixes.compat.jei;

import com.createastralneo.fixes.AstralNeoFixes;
import com.createastralneo.fixes.unify.UnifyConfig;
import com.createastralneo.fixes.unify.UnifyMap;
import com.createastralneo.fixes.unify.Unification;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Hides replaced items and fluids in JEI. Only loaded by JEI, so the mod works without it.
 *
 * <p>The client builds its own {@link UnifyMap} from the tags the server sent, so this also
 * works on a dedicated server.
 */
@JeiPlugin
public final class UnifyJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return AstralNeoFixes.id("unify");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        UnifyConfig config = UnifyConfig.get();
        if (!config.enabled || !config.hideInJei) return;

        UnifyMap items = Unification.buildFromRegistry(BuiltInRegistries.ITEM, config.items, config.modPriorities, id -> true);
        UnifyMap fluids = Unification.buildFromRegistry(BuiltInRegistries.FLUID, config.fluids, config.modPriorities,
                Unification::isSourceFluid);

        List<ItemStack> hiddenItems = new ArrayList<>();
        for (ResourceLocation id : items.replacements().keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) hiddenItems.add(new ItemStack(item));
        }
        List<FluidStack> hiddenFluids = new ArrayList<>();
        for (ResourceLocation id : fluids.replacements().keySet()) {
            Fluid fluid = BuiltInRegistries.FLUID.get(id);
            if (fluid != Fluids.EMPTY) hiddenFluids.add(new FluidStack(fluid, 1000));
        }

        if (!hiddenItems.isEmpty()) {
            runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, hiddenItems);
        }
        if (!hiddenFluids.isEmpty()) {
            runtime.getIngredientManager().removeIngredientsAtRuntime(NeoForgeTypes.FLUID_STACK, hiddenFluids);
        }
        AstralNeoFixes.LOGGER.info("Unification: hid {} items and {} fluids in JEI", hiddenItems.size(), hiddenFluids.size());
    }
}
