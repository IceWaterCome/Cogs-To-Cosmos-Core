package com.createastralneo.fixes.mixin;

import com.createastralneo.fixes.unify.Unification;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagLoader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Computes unification from the freshly built item / fluid tags and patches those tags. */
@Mixin(TagLoader.class)
public abstract class TagLoaderMixin<T> {
    @Shadow
    @Final
    private String directory;

    @Inject(method = "build(Ljava/util/Map;)Ljava/util/Map;", at = @At("RETURN"))
    private void astralneofixes$unify(Map<ResourceLocation, List<TagLoader.EntryWithSource>> entries,
                                      CallbackInfoReturnable<Map<ResourceLocation, Collection<T>>> cir) {
        Unification.onTagsBuilt(directory, cir.getReturnValue());
    }
}
