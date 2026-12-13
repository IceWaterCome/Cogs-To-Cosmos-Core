package com.cogstocosmos.fixes.unify;

import com.cogstocosmos.fixes.CogsToCosmosFixes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Rewrites raw recipe JSON so every item and fluid id points at its preferred entry.
 *
 * <p>Works on any recipe format without knowing it: every string value that is a replaced id is
 * swapped. Keys tell items from fluids ({@code "item"}, {@code "fluid"}); for {@code "id"} a
 * sibling {@code "amount"} marks a fluid stack. Tag references ({@code "#..."}, {@code "tag"})
 * and load conditions are left alone.
 */
public final class RecipeJsonRewriter {
    private static final Set<String> SKIPPED_KEYS = Set.of(
            "type", "neoforge:conditions", "conditions", "fabric:load_conditions", "tag", "fluid_tag", "group", "category");

    private final UnifyMap items;
    private final UnifyMap fluids;
    private final Set<ResourceLocation> ignoredRecipes;
    private final Set<String> ignoredNamespaces;
    private final Set<String> ignoredTypes;
    private int changedValues;

    private RecipeJsonRewriter(UnifyConfig config, UnifyMap items, UnifyMap fluids) {
        this.items = items;
        this.fluids = fluids;
        this.ignoredRecipes = UnifyMap.parseAll(config.ignoredRecipes.stream().filter(s -> !s.endsWith(":*")).toList());
        this.ignoredNamespaces = Set.copyOf(config.ignoredRecipes.stream()
                .filter(s -> s.endsWith(":*")).map(s -> s.substring(0, s.length() - 2)).toList());
        this.ignoredTypes = Set.copyOf(config.ignoredRecipeTypes);
    }

    /** Rewrites {@code recipes} in place. Called right before the recipe manager parses them. */
    public static void rewrite(Map<ResourceLocation, JsonElement> recipes) {
        UnifyConfig config = UnifyConfig.get();
        if (!config.enabled || !config.rewriteRecipes) return;
        UnifyMap items = Unification.items();
        UnifyMap fluids = Unification.fluids();
        if (items.isEmpty() && fluids.isEmpty()) return;

        RecipeJsonRewriter rewriter = new RecipeJsonRewriter(config, items, fluids);
        int changedRecipes = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : recipes.entrySet()) {
            if (!(entry.getValue() instanceof JsonObject json) || rewriter.isIgnored(entry.getKey(), json)) continue;
            int before = rewriter.changedValues;
            try {
                rewriter.visitObject(json);
            } catch (RuntimeException e) {
                CogsToCosmosFixes.LOGGER.warn("Unification: could not rewrite recipe {}", entry.getKey(), e);
            }
            if (rewriter.changedValues != before) changedRecipes++;
        }
        CogsToCosmosFixes.LOGGER.info("Unification: rewrote {} ids in {} recipes", rewriter.changedValues, changedRecipes);
    }

    private boolean isIgnored(ResourceLocation id, JsonObject json) {
        if (ignoredRecipes.contains(id) || ignoredNamespaces.contains(id.getNamespace())) return true;
        JsonElement type = json.get("type");
        return type != null && type.isJsonPrimitive() && ignoredTypes.contains(type.getAsString());
    }

    private void visitObject(JsonObject obj) {
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            String key = e.getKey();
            if (SKIPPED_KEYS.contains(key)) continue;
            JsonElement value = e.getValue();
            if (isString(value)) {
                ResourceLocation replacement = lookup(key, obj, value.getAsString());
                if (replacement != null) {
                    e.setValue(new JsonPrimitive(replacement.toString()));
                    changedValues++;
                }
            } else {
                visit(key, value);
            }
        }
    }

    private void visit(String key, JsonElement element) {
        if (element instanceof JsonObject obj) {
            visitObject(obj);
        } else if (element instanceof JsonArray array) {
            for (int i = 0; i < array.size(); i++) {
                JsonElement value = array.get(i);
                if (isString(value)) {
                    ResourceLocation replacement = lookup(key, null, value.getAsString());
                    if (replacement != null) {
                        array.set(i, new JsonPrimitive(replacement.toString()));
                        changedValues++;
                    }
                } else {
                    visit(key, value);
                }
            }
        }
    }

    /** The preferred id for {@code raw} found under {@code key}, or {@code null} to keep it. */
    private ResourceLocation lookup(String key, JsonObject owner, String raw) {
        if (raw.isEmpty() || raw.startsWith("#") || raw.indexOf(':') < 0) return null;
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null) return null;
        ResourceLocation item = items.replacement(id);
        ResourceLocation fluid = fluids.replacement(id);
        if (item == null && fluid == null) return null;
        if (key.toLowerCase(java.util.Locale.ROOT).contains("fluid")) return fluid;
        if (key.equals("item")) return item;
        if (item != null && fluid != null) {
            return owner != null && owner.has("amount") ? fluid : item;
        }
        return item != null ? item : fluid;
    }

    private static boolean isString(JsonElement element) {
        return element instanceof JsonPrimitive p && p.isString();
    }
}
