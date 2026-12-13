package com.createastralneo.fixes.mixin;

import com.createastralneo.fixes.recipe.RecipeFormatFixes;
import com.createastralneo.fixes.unify.RecipeJsonRewriter;
import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Edits raw recipe JSON before it is parsed: first repairs broken formats, then rewrites ids to
 * the preferred ones. Priority 900 runs this before KubeJS (priority 1100), so KubeJS sees the
 * result too.
 */
@Mixin(value = RecipeManager.class, priority = 900)
public abstract class RecipeManagerMixin {
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"))
    private void astralneofixes$editRecipes(Map<ResourceLocation, JsonElement> recipes, ResourceManager resources,
                                      ProfilerFiller profiler, CallbackInfo ci) {
        RecipeFormatFixes.apply(recipes);
        RecipeJsonRewriter.rewrite(recipes);
    }
}
