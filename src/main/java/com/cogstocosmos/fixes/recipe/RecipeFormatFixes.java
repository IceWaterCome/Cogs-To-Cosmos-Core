package com.cogstocosmos.fixes.recipe;

import com.cogstocosmos.fixes.CogsToCosmosFixes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Repairs recipe JSON that other mods ship in an outdated or wrong format, before it is parsed.
 *
 * <p>Each fix matches the broken shape, never a recipe id: once the mod that ships the recipe
 * fixes it, the fix stops matching and does nothing. Every repair is logged, so a missing log
 * line after a mod update means that fix is no longer needed.
 *
 * <p>Fixes:
 * <ul>
 *   <li>Ingredient written as {@code {"id": "..."}} (the item stack format) instead of
 *       {@code {"item": "..."}}, in vanilla recipe types. Seen in {@code createdeco:placard}.</li>
 * </ul>
 */
public final class RecipeFormatFixes {
    /** Vanilla recipe types and the keys that hold their ingredients. */
    private static final Map<String, List<String>> INGREDIENT_KEYS = Map.of(
            "minecraft:crafting_shaped", List.of("key"),
            "minecraft:crafting_shapeless", List.of("ingredients"),
            "minecraft:smelting", List.of("ingredient"),
            "minecraft:blasting", List.of("ingredient"),
            "minecraft:smoking", List.of("ingredient"),
            "minecraft:campfire_cooking", List.of("ingredient"),
            "minecraft:stonecutting", List.of("ingredient"),
            "minecraft:smithing_transform", List.of("template", "base", "addition"),
            "minecraft:smithing_trim", List.of("template", "base", "addition"));

    private RecipeFormatFixes() {
    }

    /** Repairs {@code recipes} in place. */
    public static void apply(Map<ResourceLocation, JsonElement> recipes) {
        int fixed = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : recipes.entrySet()) {
            if (!(entry.getValue() instanceof JsonObject json)) continue;
            JsonElement type = json.get("type");
            if (type == null || !type.isJsonPrimitive()) continue;
            List<String> keys = INGREDIENT_KEYS.get(type.getAsString());
            if (keys == null) continue;

            int count = 0;
            for (String key : keys) {
                JsonElement value = json.get(key);
                // "key" of a shaped recipe is a map of symbol -> ingredient
                if (key.equals("key") && value instanceof JsonObject map) {
                    for (Map.Entry<String, JsonElement> symbol : map.entrySet()) count += fixIngredient(symbol.getValue());
                } else if (value != null) {
                    count += fixIngredient(value);
                }
            }
            if (count > 0) {
                fixed++;
                CogsToCosmosFixes.LOGGER.info("Recipe fix: {} had {} ingredient(s) with \"id\" instead of \"item\"", entry.getKey(), count);
            }
        }
        if (fixed > 0) CogsToCosmosFixes.LOGGER.info("Recipe fix: repaired {} recipes", fixed);
    }

    /** Fixes one ingredient, which may be an object or an array of alternatives / ingredients. */
    private static int fixIngredient(JsonElement element) {
        if (element instanceof JsonArray array) {
            int count = 0;
            for (JsonElement e : array) count += fixIngredient(e);
            return count;
        }
        if (element instanceof JsonObject obj && obj.has("id") && !obj.has("item") && !obj.has("tag") && !obj.has("type")) {
            obj.add("item", obj.remove("id"));
            return 1;
        }
        return 0;
    }
}
