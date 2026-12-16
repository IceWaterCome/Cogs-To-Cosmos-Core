package com.cogstocosmos.core.unify;

import com.cogstocosmos.core.CogsToCosmosCore;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

/**
 * Server-side unification state, rebuilt on every datapack load.
 *
 * <p>Flow on each (re)load:
 * <ol>
 *   <li>{@link #onTagsBuilt}: when the item / fluid tags are built, compute the {@link UnifyMap}
 *       from them and add each preferred entry to the tags of the entries it replaces.</li>
 *   <li>{@link RecipeJsonRewriter}: recipe JSON is rewritten to the preferred ids before parsing.</li>
 *   <li>At runtime, {@link #convert} swaps replaced items in drops and inventories.</li>
 * </ol>
 */
public final class Unification {
    private static final String ITEM_TAGS = Registries.tagsDirPath(Registries.ITEM);
    private static final String FLUID_TAGS = Registries.tagsDirPath(Registries.FLUID);

    private static volatile UnifyMap items = UnifyMap.EMPTY;
    private static volatile UnifyMap fluids = UnifyMap.EMPTY;
    private static volatile Map<Item, Item> itemObjects = Map.of();

    private Unification() {
    }

    public static UnifyMap items() {
        return items;
    }

    public static UnifyMap fluids() {
        return fluids;
    }

    /**
     * Called from the tag loader for every registry's tags (on worker threads, items and fluids
     * in parallel). {@code tags} is mutable: id -> holders.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onTagsBuilt(String directory, Map<ResourceLocation, ? extends Collection<?>> tags) {
        boolean isItems = ITEM_TAGS.equals(directory);
        boolean isFluids = FLUID_TAGS.equals(directory);
        if (!isItems && !isFluids) return;

        UnifyConfig config = UnifyConfig.get();
        if (!config.enabled) {
            if (isItems) setItems(UnifyMap.EMPTY);
            else fluids = UnifyMap.EMPTY;
            return;
        }

        // id views of the tags, and a holder for every id seen
        Map<ResourceLocation, List<ResourceLocation>> ids = new HashMap<>();
        Map<ResourceLocation, Object> holders = new HashMap<>();
        tags.forEach((tag, members) -> {
            List<ResourceLocation> list = new ArrayList<>(members.size());
            for (Object member : members) {
                if (member instanceof Holder<?> holder) {
                    holder.unwrapKey().ifPresent(key -> {
                        list.add(key.location());
                        holders.putIfAbsent(key.location(), holder);
                    });
                }
            }
            ids.put(tag, list);
        });

        UnifyMap map = isItems
                ? UnifyMap.build(ids, config.items, config.modPriorities, Unification::isRegisteredItem)
                : UnifyMap.build(ids, config.fluids, config.modPriorities, Unification::isSourceFluid);
        log(isItems ? "item" : "fluid", map);

        if (config.propagateTags && !map.isEmpty()) {
            int added = 0;
            Map raw = tags;
            for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : ids.entrySet()) {
                Set<ResourceLocation> missing = e.getValue().stream()
                        .map(map::replacement)
                        .filter(p -> p != null && !e.getValue().contains(p))
                        .collect(Collectors.toCollection(LinkedHashSet::new));
                if (missing.isEmpty()) continue;
                List<Object> updated = new ArrayList<>((Collection<?>) raw.get(e.getKey()));
                for (ResourceLocation preferred : missing) {
                    Object holder = holders.get(preferred);
                    if (holder != null) {
                        updated.add(holder);
                        added++;
                    }
                }
                raw.put(e.getKey(), updated);
            }
            CogsToCosmosCore.LOGGER.info("Unification: added {} preferred {} entries to tags", added, isItems ? "item" : "fluid");
        }

        if (isItems) setItems(map);
        else fluids = map;
    }

    private static void setItems(UnifyMap map) {
        Map<Item, Item> objects = new HashMap<>();
        map.replacements().forEach((from, to) -> {
            Item a = BuiltInRegistries.ITEM.get(from);
            Item b = BuiltInRegistries.ITEM.get(to);
            if (a != Items.AIR && b != Items.AIR && a != b) objects.put(a, b);
        });
        itemObjects = Map.copyOf(objects);
        items = map;
    }

    /** Item groups only hold registered items, so an explicit group may name a mod that is not installed. */
    public static boolean isRegisteredItem(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id);
    }

    /** Fluid groups only hold source fluids; flowing variants are never preferred or replaced. */
    public static boolean isSourceFluid(ResourceLocation id) {
        Fluid fluid = BuiltInRegistries.FLUID.get(id);
        return fluid != null && fluid.isSource(fluid.defaultFluidState());
    }

    /** {@code stack} with its item swapped for the preferred one, or {@code stack} itself. */
    public static ItemStack convert(ItemStack stack) {
        if (stack.isEmpty()) return stack;
        Item target = itemObjects.get(stack.getItem());
        return target != null ? stack.transmuteCopy(target) : stack;
    }

    public static boolean isReplaced(Item item) {
        return itemObjects.containsKey(item);
    }

    private static void log(String kind, UnifyMap map) {
        CogsToCosmosCore.LOGGER.info("Unification: {} {} groups, {} replaced", map.groups().size(), kind, map.replacements().size());
        map.groups().forEach((preferred, members) ->
                CogsToCosmosCore.LOGGER.info("  {} <- {}", preferred, members.subList(1, members.size())));
    }

    /** Builds a map from tags the client already has (synced from the server), for JEI. */
    public static UnifyMap buildFromRegistry(Registry<?> registry, UnifyConfig.Section section,
                                             List<String> modPriorities, Predicate<ResourceLocation> eligible) {
        Map<ResourceLocation, List<ResourceLocation>> ids = new HashMap<>();
        registry.getTags().forEach(pair -> {
            List<ResourceLocation> list = new ArrayList<>();
            pair.getSecond().forEach(holder -> holder.unwrapKey().ifPresent(key -> list.add(key.location())));
            ids.put(pair.getFirst().location(), list);
        });
        return UnifyMap.build(ids, section, modPriorities, eligible);
    }
}
